"""Simulated on-call pager (platform-compose#05, NFR-OPS-002). Stdlib only, no outbound call but Alertmanager.

Every outside party is simulated in this edition (INT-005), so this container stands in for a paging provider:
Alertmanager posts notifications to it, it resolves who is on call from rotation.json and records the page;
the on-call engineer acknowledges through it, which silences the incident in Alertmanager and records the
time to acknowledge. Escalation is decided by Prometheus (rule P1Unacknowledged, `for:` = ack target) and
routed by Alertmanager to /webhook/escalation; this pager only records who the escalation tier paged.

HTTP (port 8080):
  POST /webhook/<tier>   Alertmanager webhook (tier = p1 | p2 | p3 | escalation)
  POST /ack              {"incident": "<incident label>", "by": "<who>"}  -> 200 incident, 404 unknown
  GET  /incidents        all incidents (JSON)        GET /pages    every page sent (JSON)
  GET  /metrics          Prometheus text format       GET /healthz
Environment: ALERTMANAGER_URL, ROTATION_FILE, DATA_DIR, P1_ACK_TARGET (e.g. 15m), ACK_SILENCE_HOURS.
"""
import datetime as dt
import json
import os
import re
import sys
import threading
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer


def parse_duration(text):
    """Prometheus-style duration (15m, 1h30m, 90s) to seconds."""
    units = {"s": 1, "m": 60, "h": 3600, "d": 86400}
    parts = re.findall(r"(\d+)([smhd])", text)
    if not parts or "".join(n + u for n, u in parts) != text:
        raise ValueError("bad duration: %r" % text)
    return sum(int(n) * units[u] for n, u in parts)


def parse_time(text):
    return dt.datetime.fromisoformat(text.replace("Z", "+00:00"))


class HttpAlertmanager:
    def __init__(self, base_url):
        self.base_url = base_url.rstrip("/")

    def create_silence(self, body):
        req = urllib.request.Request(self.base_url + "/api/v2/silences", data=json.dumps(body).encode(),
                                     headers={"Content-Type": "application/json"}, method="POST")
        with urllib.request.urlopen(req, timeout=10) as resp:
            return json.loads(resp.read()).get("silenceID")


class Pager:
    TIERS = {"p1": "primary", "p2": "primary", "p3": "ticket-queue", "escalation": "escalation"}

    def __init__(self, rotation, ack_target_seconds, silence_hours, alertmanager, data_dir, clock=None):
        self.rotation = rotation
        self.tz = dt.timezone(dt.timedelta(hours=rotation.get("utc_offset_hours", 3)))
        self.anchor = dt.datetime.fromisoformat(rotation["anchor"]).replace(tzinfo=self.tz)
        self.ack_target = ack_target_seconds
        self.silence_hours = silence_hours
        self.am = alertmanager
        self.data_dir = data_dir
        self.clock = clock or (lambda: dt.datetime.now(self.tz))
        self.lock = threading.Lock()
        self.incidents = {}
        self.pages = []
        self.metrics_counters = {}
        self.acks = {"total": 0, "within": 0, "sum": 0.0}
        self.escalations = 0

    # ── rotation ──
    def on_call(self, tier, when):
        people = self.rotation.get(tier) or []
        if not people:
            return tier
        days = self.rotation.get("rotation_days", 7)
        shifts = int((when - self.anchor).total_seconds() // (days * 86400))
        return people[shifts % len(people)]

    # ── notifications ──
    def receive(self, tier, payload):
        if tier not in self.TIERS:
            raise KeyError(tier)
        now = self.clock()
        with self.lock:
            for alert in payload.get("alerts", []):
                labels = alert.get("labels", {})
                key = labels.get("incident") or "%s/%s" % (labels.get("alertname"), alert.get("fingerprint"))
                inc = self.incidents.get(key)
                if alert.get("status") == "resolved":
                    if inc is not None:
                        inc["resolved_at"] = now.isoformat()
                    continue
                person = self.on_call(self.TIERS[tier], now)
                if inc is None or inc.get("resolved_at"):
                    inc = self.incidents[key] = {
                        "incident": key, "severity": labels.get("severity"), "alertname": labels.get("alertname"),
                        "service": labels.get("service"), "starts_at": alert.get("startsAt"),
                        "summary": alert.get("annotations", {}).get("summary"), "paged": None,
                        "first_paged_at": None, "acked_at": None, "acked_by": None, "tta_seconds": None,
                        "within_target": None, "escalated_at": None, "escalated_to": None, "resolved_at": None}
                if tier == "escalation":
                    if inc["escalated_at"] is None:
                        inc["escalated_at"] = now.isoformat()
                        inc["escalated_to"] = person
                        self.escalations += 1
                elif inc["first_paged_at"] is None:
                    inc["paged"] = person
                    inc["first_paged_at"] = now.isoformat()
                page = {"at": now.isoformat(), "tier": tier, "receiver": payload.get("receiver"), "to": person,
                        "incident": key, "severity": labels.get("severity"), "labels": labels}
                self.pages.append(page)
                k = ("pages", tier, labels.get("severity"))
                self.metrics_counters[k] = self.metrics_counters.get(k, 0) + 1
                self._append("pages.jsonl", page)

    def ack(self, incident, by):
        now = self.clock()
        with self.lock:
            inc = self.incidents[incident]          # KeyError -> 404
            if inc["acked_at"] is not None:
                return dict(inc)
            self.am.create_silence({
                "matchers": [{"name": "incident", "value": incident, "isRegex": False, "isEqual": True}],
                "startsAt": now.isoformat(),
                "endsAt": (now + dt.timedelta(hours=self.silence_hours)).isoformat(),
                "createdBy": by,
                "comment": "acknowledged via on-call pager (NFR-OPS-002)"})
            paged = parse_time(inc["first_paged_at"] or now.isoformat())
            tta = int((now - paged).total_seconds())
            inc.update(acked_at=now.isoformat(), acked_by=by, tta_seconds=tta, within_target=tta <= self.ack_target)
            if inc["severity"] == "P1":
                self.acks["total"] += 1
                self.acks["sum"] += tta
                self.acks["within"] += 1 if inc["within_target"] else 0
            self._append("acks.jsonl", dict(inc))
            return dict(inc)

    def incident(self, key):
        with self.lock:
            return dict(self.incidents[key])

    def metrics_text(self):
        with self.lock:
            lines = ["# TYPE smss_oncall_pages_total counter"]
            for (_, tier, sev), v in sorted(self.metrics_counters.items(), key=str):
                lines.append('smss_oncall_pages_total{tier="%s",severity="%s"} %d' % (tier, sev, v))
            unacked = sum(1 for i in self.incidents.values()
                          if i["severity"] == "P1" and not i["acked_at"] and not i["resolved_at"])
            lines += [
                "# TYPE smss_oncall_p1_acks_total counter", "smss_oncall_p1_acks_total %d" % self.acks["total"],
                "# TYPE smss_oncall_p1_acks_within_target_total counter",
                "smss_oncall_p1_acks_within_target_total %d" % self.acks["within"],
                "# TYPE smss_oncall_p1_ack_seconds summary",
                "smss_oncall_p1_ack_seconds_sum %d" % self.acks["sum"],
                "smss_oncall_p1_ack_seconds_count %d" % self.acks["total"],
                "# TYPE smss_oncall_p1_ack_target_seconds gauge",
                "smss_oncall_p1_ack_target_seconds %d" % self.ack_target,
                "# TYPE smss_oncall_escalations_total counter", "smss_oncall_escalations_total %d" % self.escalations,
                "# TYPE smss_oncall_p1_unacknowledged gauge", "smss_oncall_p1_unacknowledged %d" % unacked]
            return "\n".join(lines) + "\n"

    def _append(self, name, record):
        if not self.data_dir:
            return
        with open(os.path.join(self.data_dir, name), "a") as f:
            f.write(json.dumps(record) + "\n")


def make_handler(pager):
    class Handler(BaseHTTPRequestHandler):
        def _send(self, code, body, ctype="application/json"):
            data = body if isinstance(body, bytes) else (json.dumps(body, indent=1).encode()
                                                          if ctype == "application/json" else body.encode())
            self.send_response(code)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def _body(self):
            n = int(self.headers.get("Content-Length") or 0)
            return json.loads(self.rfile.read(n) or b"{}")

        def do_GET(self):
            if self.path == "/healthz":
                return self._send(200, {"status": "UP"})
            if self.path == "/metrics":
                return self._send(200, pager.metrics_text(), "text/plain; version=0.0.4")
            if self.path == "/incidents":
                with pager.lock:
                    return self._send(200, list(pager.incidents.values()))
            if self.path == "/pages":
                with pager.lock:
                    return self._send(200, list(pager.pages))
            self._send(404, {"error": "not found"})

        def do_POST(self):
            try:
                if self.path.startswith("/webhook/"):
                    pager.receive(self.path[len("/webhook/"):], self._body())
                    return self._send(200, {"status": "recorded"})
                if self.path == "/ack":
                    b = self._body()
                    return self._send(200, pager.ack(b["incident"], b.get("by") or "unknown"))
            except KeyError as e:
                return self._send(404, {"error": "unknown %s" % e})
            except Exception as e:  # noqa: BLE001 - report, keep serving
                return self._send(500, {"error": str(e)})
            self._send(404, {"error": "not found"})

        def log_message(self, fmt, *args):
            sys.stderr.write("pager: " + fmt % args + "\n")

    return Handler


def main():
    with open(os.environ.get("ROTATION_FILE", "/app/rotation.json")) as f:
        rotation = json.load(f)
    data_dir = os.environ.get("DATA_DIR", "/data")
    os.makedirs(data_dir, exist_ok=True)
    pager = Pager(rotation,
                  ack_target_seconds=parse_duration(os.environ.get("P1_ACK_TARGET", "15m")),
                  silence_hours=float(os.environ.get("ACK_SILENCE_HOURS", "4")),
                  alertmanager=HttpAlertmanager(os.environ.get("ALERTMANAGER_URL", "http://alertmanager:9093")),
                  data_dir=data_dir)
    server = ThreadingHTTPServer(("0.0.0.0", int(os.environ.get("PORT", "8080"))), make_handler(pager))
    print("on-call pager listening on %s" % server.server_address[1], flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
