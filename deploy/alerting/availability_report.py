#!/usr/bin/env python3
"""Monthly availability report for the APISIX-fronted web and API entry points (platform-compose#05, NFR-AVL-001).

Reads the recorded probe bands from Prometheus (rules/availability.yml) and prints a Markdown report:
availability per entry point and per endpoint, within 06:00-22:00 EAT and outside, against the targets that
Prometheus publishes from params.env (smss:availability_target:*), plus probe coverage of each band.

  python3 deploy/alerting/availability_report.py --month 2026-11                 # http://127.0.0.1:9090
  python3 deploy/alerting/availability_report.py --month 2026-11 --prometheus http://127.0.0.1:9090 > report.md
Run on the 1st of each month for the previous month (CI schedule or cron). Prometheus keeps 35 days
(docker-compose.yml), so the previous month is always complete. Stdlib only.
"""
import argparse
import datetime as dt
import json
import os
import sys
import urllib.parse
import urllib.request

EAT = dt.timezone(dt.timedelta(hours=3))
UTC = dt.timezone.utc
BANDS = (("in_hours", "{s:02d}:00–{e:02d}:00 EAT"), ("out_of_hours", "outside {s:02d}:00–{e:02d}:00 EAT"))


def month_window(month, now=None):
    """[start, end) of a calendar month in EAT, as UTC datetimes; the current month ends now."""
    year, mon = (int(x) for x in month.split("-"))
    start = dt.datetime(year, mon, 1, tzinfo=EAT)
    end = dt.datetime(year + (mon == 12), mon % 12 + 1, 1, tzinfo=EAT)
    now = now or dt.datetime.now(UTC)
    return start.astimezone(UTC), min(end, now).astimezone(UTC)


def band_seconds(start, end, start_h, end_h):
    """Seconds of [start, end) inside and outside the daily EAT band [start_h, end_h)."""
    inside = 0
    day = start.astimezone(EAT).replace(hour=0, minute=0, second=0, microsecond=0)
    while day < end:
        lo = max(start, day.replace(hour=start_h))
        hi = min(end, day.replace(hour=end_h) if end_h < 24 else day + dt.timedelta(days=1))
        inside += max(0, int((hi - lo).total_seconds()))
        day += dt.timedelta(days=1)
    return inside, int((end - start).total_seconds()) - inside


def prometheus_query(base_url):
    def query(expr):
        url = base_url.rstrip("/") + "/api/v1/query?" + urllib.parse.urlencode({"query": expr})
        with urllib.request.urlopen(url, timeout=60) as resp:
            body = json.loads(resp.read())
        if body.get("status") != "success":
            raise RuntimeError("query failed: %s: %s" % (expr, body))
        return [(r["metric"], r["value"][1]) for r in body["data"]["result"]]
    return query


def pct(x, digits=3):
    return ("%." + str(digits) + "f %%") % (float(x) * 100)


def build_report(month, query, now=None, start_h=6, end_h=22, step_seconds=30):
    start, end = month_window(month, now)
    dur = int((end - start).total_seconds())
    at = "%d" % int(end.timestamp())
    seconds = dict(zip(("in_hours", "out_of_hours"), band_seconds(start, end, start_h, end_h)))
    lines = ["# Availability report %s (NFR-AVL-001)" % month, "",
             "Window: %s to %s EAT (%s). Source: blackbox probes through APISIX, job `smss-availability`."
             % (start.astimezone(EAT).strftime("%Y-%m-%d %H:%M"), end.astimezone(EAT).strftime("%Y-%m-%d %H:%M"),
                "complete month" if end.astimezone(EAT).day == 1 and end.astimezone(EAT).hour == 0 else "month to date"),
             ""]
    targets = {}
    for band, _ in BANDS:
        r = query("smss:availability_target:%s @ %s" % (band, at))
        targets[band] = float(r[0][1]) if r else None
    totals, per_endpoint = [], []
    for band, label in BANDS:
        label = label.format(s=start_h, e=end_h)
        series = "smss:availability:%s[%ds] @ %s" % (band, dur, at)
        for m, v in query("sum by (entrypoint) (sum_over_time(%s)) / sum by (entrypoint) (count_over_time(%s))"
                          % (series, series)):
            totals.append((m.get("entrypoint", "?"), label, float(v), targets[band]))
        counts = {m.get("endpoint"): float(v) for m, v in query("count_over_time(%s)" % series)}
        expected = seconds[band] / step_seconds if seconds[band] else 0
        for m, v in query("avg_over_time(%s)" % series):
            ep = m.get("endpoint", "?")
            cov = counts.get(ep, 0) / expected if expected else 0
            per_endpoint.append((ep, label, float(v), targets[band], min(cov, 1.0)))
    if not totals and not per_endpoint:
        lines.append("No probe data in this window (is the `obs` profile running and Prometheus retaining 35 days?).")
        return "\n".join(lines) + "\n"

    def verdict(value, target):
        return "n/a" if target is None else ("met" if value >= target else "MISSED")

    lines += ["## Per entry point", "", "| Entry point | Band | Availability | Target | Result |", "|---|---|---|---|---|"]
    for ep, label, v, t in sorted(totals, key=lambda r: (r[0], r[1] != BANDS[0][1].format(s=start_h, e=end_h))):
        lines.append("| %s (all endpoints) | %s | %s | %s | %s |"
                     % (ep, label, pct(v), pct(t, 2) if t is not None else "n/a", verdict(v, t)))
    lines += ["", "## Per endpoint", "", "| Endpoint | Band | Availability | Target | Result | Probe coverage |",
              "|---|---|---|---|---|---|"]
    for ep, label, v, t, cov in sorted(per_endpoint, key=lambda r: (r[0], r[1] != BANDS[0][1].format(s=start_h, e=end_h))):
        lines.append("| %s | %s | %s | %s | %s | %.1f %% |"
                     % (ep, label, pct(v), pct(t, 2) if t is not None else "n/a", verdict(v, t), cov * 100))
    lines += ["", "Availability = share of successful probes in the band. Coverage below 100 % means probe samples are "
              "missing (Prometheus or the probe was down) and those periods are not counted either way."]
    return "\n".join(lines) + "\n"


def main():
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--prometheus", default=os.environ.get("PROMETHEUS_URL", "http://127.0.0.1:9090"))
    last = (dt.datetime.now(EAT).replace(day=1) - dt.timedelta(days=1)).strftime("%Y-%m")
    ap.add_argument("--month", default=last, help="YYYY-MM, default: previous month")
    ap.add_argument("--start-hour", type=int, default=int(os.environ.get("SMSS_AVAILABILITY_HOURS_START_EAT", 6)))
    ap.add_argument("--end-hour", type=int, default=int(os.environ.get("SMSS_AVAILABILITY_HOURS_END_EAT", 22)))
    ap.add_argument("--step", type=int, default=30, help="probe scrape interval in seconds")
    a = ap.parse_args()
    sys.stdout.write(build_report(a.month, prometheus_query(a.prometheus), start_h=a.start_hour, end_h=a.end_hour,
                                  step_seconds=a.step))


if __name__ == "__main__":
    main()
