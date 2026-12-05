#!/usr/bin/env python3
"""Per-MFI status page, incident notices and planned-maintenance announcements
(platform-compose#07, NFR-OPS-003, NFR-AVL-002). Stdlib only; talks to Prometheus and Keycloak's JWKS on the
internal Compose network and to nothing else (INT-005).

What an MFI sees (GET .../status, .../page): the health of every SMSS component, derived from the monitoring
stack (Prometheus `up{job="smss-metrics"}`, readiness probes `probe_success{job="smss-readiness"}`, `up{job="apisix"}`),
the open and recent incident notices and the upcoming or running maintenance. A notice is either platform-wide
or addressed to listed MFIs; an MFI user (token claim `mfi_id`) sees only platform-wide notices and its own, and
never the other MFIs a notice names. SSE operations (roles in STATUSPAGE_OPERATOR_ROLES) create, update and close
incidents, each with a timeline and evidence references for the MFI's BoT-reportable incident procedure, and
announce maintenance, which is refused unless it is at least the notice period ahead and lies wholly inside one
occurrence of the permitted daily window (both configurable, NFR-AVL-002; see params.env for the open question).

HTTP (port 8080; APISIX routes /api/status/* here over TLS). Every /api/status call needs a Keycloak bearer JWT
(RS256, verified here against the realm JWKS, audience `smss`); state-changing POSTs need an Idempotency-Key.
Errors are RFC 9457 application/problem+json with a stable `code`.
  GET  /api/status/v1/status[?mfi_id=]          status JSON (mfi_id: operators only, to see one MFI's view)
  GET  /api/status/v1/page[?mfi_id=]            the same as a self-contained HTML page (no external asset)
  GET  /api/status/v1/incidents/{id}            one incident with timeline and evidence (if visible)
  POST /api/status/v1/incidents                 {title, severity, scope, components?, message, started_at?,
                                                 bot_reportable?, alert_incident?, evidence?: [{ref, description?}]}
  POST /api/status/v1/incidents/{id}/updates    {status, message, evidence?}
  POST /api/status/v1/incidents/{id}/close      {message, root_cause?, ended_at?, evidence?}
  POST /api/status/v1/maintenance               {title, starts_at, ends_at, scope, components?, description?}
  POST /api/status/v1/maintenance/{id}/updates  {starts_at?, ends_at?, title?, description?, message?}
  POST /api/status/v1/maintenance/{id}/cancel   {message}
  GET  /healthz                                 container health check
scope = {"platform": true} | {"mfi_ids": ["<mfi>", ...]}. Times are ISO-8601 with an offset.
"""
import base64
import copy
import datetime as dt
import hashlib
import hmac
import html
import json
import os
import re
import sys
import threading
import urllib.parse
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlsplit

EAT = dt.timezone(dt.timedelta(hours=3))   # Tanzania, UTC+3, no daylight saving


class Problem(Exception):
    """An RFC 9457 problem with a stable code."""

    def __init__(self, status, code, detail):
        super().__init__(detail)
        self.status, self.code, self.detail = status, code, detail

    def body(self, instance=None):
        return {"type": "urn:smss:problem:statuspage:" + self.code.lower().replace("_", "-"),
                "title": self.code.replace("_", " ").capitalize(), "status": self.status,
                "code": self.code, "detail": self.detail, "instance": instance}


class Principal:
    def __init__(self, subject, mfi_id, roles):
        self.subject, self.mfi_id, self.roles = subject, mfi_id, set(roles or ())


def parse_ts(value, field):
    if not isinstance(value, str):
        raise Problem(400, "INVALID_TIMESTAMP", "%s must be an ISO-8601 time with an offset" % field)
    try:
        t = dt.datetime.fromisoformat(value.replace("Z", "+00:00"))
    except ValueError:
        raise Problem(400, "INVALID_TIMESTAMP", "%s is not an ISO-8601 time: %r" % (field, value)) from None
    if t.tzinfo is None:
        raise Problem(400, "INVALID_TIMESTAMP", "%s needs an offset (e.g. +03:00)" % field)
    return t.astimezone(EAT)


def parse_hhmm(text):
    m = re.fullmatch(r"([01]\d|2[0-3]):([0-5]\d)", text or "")
    if not m:
        raise ValueError("bad HH:MM time: %r" % text)
    return int(m.group(1)) * 60 + int(m.group(2))


class MaintenancePolicy:
    """NFR-AVL-002: notice period and the permitted daily window, in EAT. The window may wrap midnight
    (22:00-05:00) or not (05:00-22:00). Unset window = no reading chosen yet: every announcement is refused."""

    def __init__(self, window_start, window_end, notice_days):
        self.window_start, self.window_end = window_start or None, window_end or None
        if bool(self.window_start) != bool(self.window_end):
            raise ValueError("set both maintenance window start and end, or neither")
        if self.window_start:
            self.start_min, end_min = parse_hhmm(self.window_start), parse_hhmm(self.window_end)
            if self.start_min == end_min:
                raise ValueError("maintenance window start and end must differ")
            self.length_min = (end_min - self.start_min) % 1440
        self.notice = dt.timedelta(days=float(notice_days))
        if self.notice < dt.timedelta(0):
            raise ValueError("notice period must not be negative")

    @classmethod
    def from_env(cls, env):
        return cls(env.get("SMSS_MAINTENANCE_WINDOW_START_EAT", "").strip(),
                   env.get("SMSS_MAINTENANCE_WINDOW_END_EAT", "").strip(),
                   env.get("SMSS_MAINTENANCE_NOTICE_DAYS", "5").strip() or "5")

    def describe(self):
        return {"window_start_eat": self.window_start, "window_end_eat": self.window_end,
                "notice_days": self.notice.total_seconds() / 86400}

    def check(self, starts_at, ends_at, now):
        if ends_at <= starts_at:
            raise Problem(422, "MAINTENANCE_INVALID_PERIOD", "ends_at must be after starts_at")
        if not self.window_start:
            raise Problem(422, "MAINTENANCE_WINDOW_NOT_CONFIGURED",
                          "no permitted maintenance window is configured (NFR-AVL-002 open question); "
                          "set SMSS_MAINTENANCE_WINDOW_START_EAT and SMSS_MAINTENANCE_WINDOW_END_EAT")
        if starts_at - now < self.notice:
            raise Problem(422, "MAINTENANCE_NOTICE_TOO_SHORT",
                          "maintenance must be announced at least %s days ahead; it starts in %s"
                          % (self.describe()["notice_days"], starts_at - now))
        local = starts_at.astimezone(EAT)
        midnight = local.replace(hour=0, minute=0, second=0, microsecond=0)
        for back in (1, 0):
            occ_start = midnight - dt.timedelta(days=back) + dt.timedelta(minutes=self.start_min)
            occ_end = occ_start + dt.timedelta(minutes=self.length_min)
            if occ_start <= starts_at and ends_at <= occ_end:
                return
        raise Problem(422, "MAINTENANCE_OUTSIDE_PERMITTED_WINDOW",
                      "maintenance must lie wholly inside one permitted window %s-%s EAT"
                      % (self.window_start, self.window_end))


def scope_of(body):
    scope = body.get("scope")
    if not isinstance(scope, dict):
        raise Problem(400, "INVALID_SCOPE", 'scope must be {"platform": true} or {"mfi_ids": [...]}')
    if scope.get("platform") is True and not scope.get("mfi_ids"):
        return {"platform": True}
    ids = scope.get("mfi_ids")
    if (not scope.get("platform") and isinstance(ids, list) and ids
            and all(isinstance(x, str) and x.strip() for x in ids)):
        return {"platform": False, "mfi_ids": sorted(set(x.strip() for x in ids))}
    raise Problem(400, "INVALID_SCOPE", 'scope must be {"platform": true} or {"mfi_ids": [...]}')


def required_text(body, field):
    value = body.get(field)
    if not isinstance(value, str) or not value.strip():
        raise Problem(400, "MISSING_FIELD", "%s is required" % field)
    return value.strip()


def evidence_of(body, now, by):
    items = body.get("evidence") or []
    if not isinstance(items, list):
        raise Problem(400, "INVALID_EVIDENCE", "evidence must be a list of {ref, description}")
    out = []
    for item in items:
        if not isinstance(item, dict) or not isinstance(item.get("ref"), str) or not item["ref"].strip():
            raise Problem(400, "INVALID_EVIDENCE", "each evidence item needs a non-empty ref")
        out.append({"ref": item["ref"].strip(), "description": item.get("description"),
                    "added_at": now.isoformat(), "added_by": by})
    return out


SEVERITIES = ("P1", "P2", "P3")
OPEN_STATUSES = ("investigating", "identified", "monitoring")
STATUS_RANK = {"operational": 0, "maintenance": 1, "unknown": 2, "degraded": 3, "down": 4}


class StatusPage:
    def __init__(self, policy, health, services, clock=None, data_dir=None, recent_days=14,
                 operator_roles=("sse-platform-operator", "sse-support-engineer"),
                 idempotency_ttl_hours=24, idempotency_max_keys=10000):
        self.policy = policy
        # Stored Idempotency-Key answers are replayed for this long, then forgotten; at most this many are kept
        # (oldest dropped first), so state.json cannot grow without bound.
        self.idempotency_ttl = dt.timedelta(hours=idempotency_ttl_hours)
        self.idempotency_max = int(idempotency_max_keys)
        self.operator_roles = set(operator_roles)
        self.health = health                 # () -> {component: {"up": 0|1|None, "ready": 0|1|None}} or None
        self.services = list(services)
        self.clock = clock or (lambda: dt.datetime.now(EAT))
        self.data_dir = data_dir
        self.recent = dt.timedelta(days=recent_days)
        self.lock = threading.RLock()
        self.state = {"incidents": {}, "maintenance": {}, "seq": {"INC": 0, "MNT": 0}, "idempotency": {}}
        path = self._path("state.json")
        if path and os.path.exists(path):
            with open(path) as f:
                self.state.update(json.load(f))
        for entry in self.state["idempotency"].values():      # entries stored before expiry existed
            entry.setdefault("at", self.clock().isoformat())

    # ── persistence ──
    def _path(self, name):
        return os.path.join(self.data_dir, name) if self.data_dir else None

    def _save(self, event):
        if not self.data_dir:
            return
        tmp = self._path("state.json.tmp")
        with open(tmp, "w") as f:
            json.dump(self.state, f)
        os.replace(tmp, self._path("state.json"))
        with open(self._path("events.jsonl"), "a") as f:      # append-only operations log
            f.write(json.dumps(event) + "\n")

    def _next_id(self, kind):
        self.state["seq"][kind] += 1
        return "%s-%04d" % (kind, self.state["seq"][kind])

    def _expire_idempotency(self, now):
        keys = self.state["idempotency"]
        cutoff = now - self.idempotency_ttl
        for k in [k for k, v in keys.items() if dt.datetime.fromisoformat(v["at"]) < cutoff]:
            del keys[k]
        if len(keys) >= self.idempotency_max:                  # dicts keep insertion order: oldest first
            for k in list(keys)[:len(keys) - self.idempotency_max + 1]:
                del keys[k]

    def idempotent(self, key, request, run):
        """Replays the stored (status, body) for a repeated key; a key reused with another request is refused.
        Keys are remembered for idempotency_ttl_hours (bounded by idempotency_max_keys)."""
        digest = hashlib.sha256(json.dumps(request, sort_keys=True).encode()).hexdigest()
        with self.lock:
            now = self.clock()
            self._expire_idempotency(now)
            seen = self.state["idempotency"].get(key)
            if seen:
                if seen["request"] != digest:
                    raise Problem(422, "IDEMPOTENCY_KEY_REUSED", "Idempotency-Key was used for another request")
                return seen["status"], seen["body"]
            status, body = run()
            self.state["idempotency"][key] = {"request": digest, "status": status, "body": body,
                                              "at": now.isoformat()}
            self._save({"at": now.isoformat(), "idempotency_key": key})
            return status, body

    # ── who may do what ──
    def is_operator(self, principal):
        return bool(principal.roles & self.operator_roles)

    def _require_operator(self, principal):
        if not self.is_operator(principal):
            raise Problem(403, "NOT_SSE_OPERATIONS", "only SSE operations may change incidents and maintenance")

    def _viewer_mfi(self, principal, mfi_id=None):
        """The MFI whose view is served: an MFI user always gets its own; an operator any one, or all (None)."""
        if principal.mfi_id:
            if mfi_id and mfi_id != principal.mfi_id:
                raise Problem(403, "FORBIDDEN_TENANT", "an MFI sees only its own status page")
            return principal.mfi_id
        if self.is_operator(principal):
            return mfi_id or None
        raise Problem(403, "NO_TENANT", "the token carries no mfi_id and no SSE operations role")

    @staticmethod
    def _visible(record, mfi):
        return mfi is None or record["scope"].get("platform") or mfi in record["scope"].get("mfi_ids", [])

    @staticmethod
    def _for_viewer(record, mfi):
        """A copy safe for the viewer: an MFI never learns which other MFIs a notice names."""
        r = copy.deepcopy(record)
        if mfi is not None and not r["scope"].get("platform"):
            r["scope"] = {"platform": False, "mfi_ids": [mfi]}
        return r

    # ── incidents (NFR-OPS-003) ──
    def create_incident(self, body, by):
        self._require_operator(by)
        now = self.clock()
        title, message = required_text(body, "title"), required_text(body, "message")
        if body.get("severity") not in SEVERITIES:
            raise Problem(400, "INVALID_SEVERITY", "severity must be one of %s" % ", ".join(SEVERITIES))
        scope = scope_of(body)
        started = parse_ts(body["started_at"], "started_at") if body.get("started_at") else now
        evidence = evidence_of(body, now, by.subject)
        with self.lock:
            inc = {"id": self._next_id("INC"), "title": title, "severity": body["severity"], "scope": scope,
                   "components": list(body.get("components") or []), "status": "investigating",
                   "bot_reportable": bool(body.get("bot_reportable")), "alert_incident": body.get("alert_incident"),
                   "started_at": started.isoformat(), "detected_at": now.isoformat(), "created_by": by.subject,
                   "ended_at": None, "closed_at": None, "closed_by": None, "duration_seconds": None,
                   "root_cause": None, "evidence": evidence,
                   "timeline": [{"at": now.isoformat(), "by": by.subject, "status": "investigating",
                                 "message": message, "evidence_refs": [e["ref"] for e in evidence]}]}
            self.state["incidents"][inc["id"]] = inc
            self._save({"at": now.isoformat(), "by": by.subject, "op": "incident.created", "id": inc["id"]})
            return copy.deepcopy(inc)

    def _open_incident(self, iid):
        inc = self.state["incidents"].get(iid)
        if inc is None:
            raise Problem(404, "INCIDENT_NOT_FOUND", "no incident %s" % iid)
        if inc["status"] == "resolved":
            raise Problem(409, "INCIDENT_CLOSED", "incident %s is closed" % iid)
        return inc

    def update_incident(self, iid, body, by):
        self._require_operator(by)
        now = self.clock()
        if body.get("status") not in OPEN_STATUSES:
            raise Problem(400, "INVALID_STATUS", "status must be one of %s (close with /close)"
                          % ", ".join(OPEN_STATUSES))
        message = required_text(body, "message")
        evidence = evidence_of(body, now, by.subject)
        with self.lock:
            inc = self._open_incident(iid)
            inc["status"] = body["status"]
            inc["evidence"] += evidence
            inc["timeline"].append({"at": now.isoformat(), "by": by.subject, "status": body["status"],
                                    "message": message, "evidence_refs": [e["ref"] for e in evidence]})
            self._save({"at": now.isoformat(), "by": by.subject, "op": "incident.updated", "id": iid})
            return copy.deepcopy(inc)

    def close_incident(self, iid, body, by):
        self._require_operator(by)
        now = self.clock()
        message = required_text(body, "message")
        ended = parse_ts(body["ended_at"], "ended_at") if body.get("ended_at") else now
        evidence = evidence_of(body, now, by.subject)
        with self.lock:
            inc = self._open_incident(iid)
            if ended < parse_ts(inc["started_at"], "started_at"):
                raise Problem(422, "INVALID_PERIOD", "ended_at is before started_at")
            inc.update(status="resolved", ended_at=ended.isoformat(), closed_at=now.isoformat(), closed_by=by.subject,
                       duration_seconds=int((ended - parse_ts(inc["started_at"], "started_at")).total_seconds()),
                       root_cause=body.get("root_cause"))
            inc["evidence"] += evidence
            inc["timeline"].append({"at": now.isoformat(), "by": by.subject, "status": "resolved",
                                    "message": message, "evidence_refs": [e["ref"] for e in evidence]})
            self._save({"at": now.isoformat(), "by": by.subject, "op": "incident.closed", "id": iid})
            return copy.deepcopy(inc)

    def incident(self, iid, principal):
        mfi = self._viewer_mfi(principal)
        with self.lock:
            inc = self.state["incidents"].get(iid)
            if inc is None or not self._visible(inc, mfi):     # not visible = does not exist for this viewer
                raise Problem(404, "INCIDENT_NOT_FOUND", "no incident %s" % iid)
            return self._for_viewer(inc, mfi)

    # ── the status page ──
    def components(self):
        health = self.health()
        names = self.services + ["apisix"]
        out = []
        for name in names:
            h = (health or {}).get(name) or {}
            if h.get("up") == 0:
                status = "down"
            elif h.get("up") == 1 and h.get("ready") == 0:
                status = "degraded"
            elif h.get("up") == 1:
                status = "operational"
            else:
                status = "unknown"
            out.append({"id": name, "status": status})
        return out, health is not None

    def view(self, principal, mfi_id=None):
        mfi = self._viewer_mfi(principal, mfi_id)
        now = self.clock()
        components, monitored = self.components()
        with self.lock:
            incidents = [self._for_viewer(i, mfi) for i in self.state["incidents"].values() if self._visible(i, mfi)]
            maintenance = []
            for m in self.state["maintenance"].values():
                if m["status"] == "cancelled" or not self._visible(m, mfi):
                    continue
                starts, ends = parse_ts(m["starts_at"], "starts_at"), parse_ts(m["ends_at"], "ends_at")
                if ends <= now:
                    continue
                m = self._for_viewer(m, mfi)
                m["state"] = "in_progress" if starts <= now else "upcoming"
                maintenance.append(m)
        maintenance.sort(key=lambda m: m["starts_at"])
        for c in components:
            if c["status"] in ("operational", "unknown") and any(
                    m["state"] == "in_progress" and (not m["components"] or c["id"] in m["components"])
                    for m in maintenance):
                c["status"] = "maintenance"
            c["open_incidents"] = [i["id"] for i in incidents
                                   if i["status"] != "resolved" and c["id"] in i["components"]]
        open_ = sorted((i for i in incidents if i["status"] != "resolved"), key=lambda i: i["started_at"], reverse=True)
        recent = sorted((i for i in incidents if i["status"] == "resolved"
                         and now - parse_ts(i["closed_at"], "closed_at") <= self.recent),
                        key=lambda i: i["closed_at"], reverse=True)
        return {"mfi_id": mfi, "generated_at": now.isoformat(),
                "monitoring": "available" if monitored else "unavailable",
                "overall": max((c["status"] for c in components), key=STATUS_RANK.get, default="unknown"),
                "components": components, "incidents": {"open": open_, "recent": recent},
                "maintenance": maintenance, "maintenance_policy": self.policy.describe()}

    # ── maintenance (NFR-AVL-002) ──
    def announce_maintenance(self, body, by):
        self._require_operator(by)
        now = self.clock()
        title = required_text(body, "title")
        starts, ends = parse_ts(body.get("starts_at"), "starts_at"), parse_ts(body.get("ends_at"), "ends_at")
        scope = scope_of(body)
        self.policy.check(starts, ends, now)
        with self.lock:
            m = {"id": self._next_id("MNT"), "title": title, "description": body.get("description"),
                 "starts_at": starts.isoformat(), "ends_at": ends.isoformat(), "scope": scope,
                 "components": list(body.get("components") or []), "status": "scheduled",
                 "announced_at": now.isoformat(), "announced_by": by.subject,
                 "policy": self.policy.describe(),
                 "timeline": [{"at": now.isoformat(), "by": by.subject, "status": "announced",
                               "message": body.get("description") or title}]}
            self.state["maintenance"][m["id"]] = m
            self._save({"at": now.isoformat(), "by": by.subject, "op": "maintenance.announced", "id": m["id"]})
            return copy.deepcopy(m)

    def _maintenance(self, mid):
        m = self.state["maintenance"].get(mid)
        if m is None:
            raise Problem(404, "MAINTENANCE_NOT_FOUND", "no maintenance %s" % mid)
        return m

    def update_maintenance(self, mid, body, by):
        self._require_operator(by)
        now = self.clock()
        with self.lock:
            m = self._maintenance(mid)
            if m["status"] == "cancelled" or parse_ts(m["ends_at"], "ends_at") <= now:
                raise Problem(409, "MAINTENANCE_NOT_CHANGEABLE", "maintenance %s is cancelled or over" % mid)
            starts = parse_ts(body.get("starts_at", m["starts_at"]), "starts_at")
            ends = parse_ts(body.get("ends_at", m["ends_at"]), "ends_at")
            moved = starts.isoformat() != m["starts_at"] or ends.isoformat() != m["ends_at"]
            if moved:   # a new time is a new announcement: same notice period and window rules
                self.policy.check(starts, ends, now)
            for field in ("title", "description"):
                if isinstance(body.get(field), str) and body[field].strip():
                    m[field] = body[field].strip()
            m["starts_at"], m["ends_at"] = starts.isoformat(), ends.isoformat()
            m["timeline"].append({"at": now.isoformat(), "by": by.subject,
                                  "status": "rescheduled" if moved else "updated",
                                  "message": body.get("message") or ("%s to %s" % (m["starts_at"], m["ends_at"]))})
            self._save({"at": now.isoformat(), "by": by.subject, "op": "maintenance.updated", "id": mid})
            return copy.deepcopy(m)

    def cancel_maintenance(self, mid, body, by):
        self._require_operator(by)
        now = self.clock()
        with self.lock:
            m = self._maintenance(mid)
            if m["status"] == "cancelled":
                raise Problem(409, "MAINTENANCE_NOT_CHANGEABLE", "maintenance %s is already cancelled" % mid)
            m["status"] = "cancelled"
            m["timeline"].append({"at": now.isoformat(), "by": by.subject, "status": "cancelled",
                                  "message": required_text(body, "message")})
            self._save({"at": now.isoformat(), "by": by.subject, "op": "maintenance.cancelled", "id": mid})
            return copy.deepcopy(m)


# ── monitoring stack ──
HEALTH_QUERIES = {"up": 'up{job="smss-metrics"}',
                  "ready": 'probe_success{job="smss-readiness",probe="readiness"}',
                  "gateway": 'up{job="apisix"}'}


def prometheus_query(base_url):
    import urllib.parse
    import urllib.request

    def query(expr):
        url = base_url.rstrip("/") + "/api/v1/query?" + urllib.parse.urlencode({"query": expr})
        with urllib.request.urlopen(url, timeout=5) as resp:
            body = json.loads(resp.read())
        if body.get("status") != "success":
            raise RuntimeError("query failed: %s" % expr)
        return [(r["metric"], r["value"][1]) for r in body["data"]["result"]]
    return query


def prometheus_health(query):
    """() -> {component: {"up", "ready"}} from Prometheus, or None when Prometheus cannot be read."""
    def name(metric):
        return metric.get("service") or (metric.get("instance") or "").split(":")[0]

    def health():
        try:
            out = {}
            for metric, value in query(HEALTH_QUERIES["up"]):
                out.setdefault(name(metric), {"up": None, "ready": None})["up"] = int(float(value))
            for metric, value in query(HEALTH_QUERIES["ready"]):
                out.setdefault(name(metric), {"up": None, "ready": None})["ready"] = int(float(value))
            for _, value in query(HEALTH_QUERIES["gateway"]):
                out["apisix"] = {"up": int(float(value)), "ready": None}
            return out
        except Exception as e:  # noqa: BLE001 - monitoring down: the page shows "unknown", it does not fail
            sys.stderr.write("statuspage: prometheus unavailable: %s\n" % e)
            return None
    return health


# ── Keycloak bearer tokens (RS256, verified here: the page is reachable on the internal network too) ──
SHA256_DIGEST_INFO = bytes.fromhex("3031300d060960864801650304020105000420")


def b64decode(text):
    return base64.urlsafe_b64decode(text + "=" * (-len(text) % 4))


class JwtVerifier:
    def __init__(self, fetch_jwks, issuer, audience, clock=None, leeway_seconds=0):
        # Fail closed: without an expected issuer and audience any realm's token would pass these checks.
        if not issuer or not audience:
            raise ValueError("JWT_ISSUER and JWT_AUDIENCE must be set (got issuer=%r, audience=%r)" % (issuer, audience))
        self.fetch_jwks, self.issuer, self.audience = fetch_jwks, issuer, audience
        self.clock = clock or (lambda: dt.datetime.now(EAT))
        self.leeway = leeway_seconds
        self.keys = {}
        self.lock = threading.Lock()

    def _key(self, kid):
        with self.lock:
            if kid not in self.keys:            # unknown kid: refetch (Keycloak key rotation)
                try:
                    jwks = self.fetch_jwks()
                except Exception as e:  # noqa: BLE001
                    raise Problem(503, "KEYS_UNAVAILABLE", "cannot read the realm keys: %s" % e) from None
                self.keys = {k.get("kid"): (int.from_bytes(b64decode(k["n"]), "big"),
                                            int.from_bytes(b64decode(k["e"]), "big"))
                             for k in jwks.get("keys", []) if k.get("kty") == "RSA" and k.get("use", "sig") == "sig"}
            return self.keys.get(kid)

    def verify(self, token):
        try:
            head_b64, body_b64, sig_b64 = token.split(".")
            header, claims = json.loads(b64decode(head_b64)), json.loads(b64decode(body_b64))
            sig = b64decode(sig_b64)
        except Exception:  # noqa: BLE001
            raise Problem(401, "INVALID_TOKEN", "malformed bearer token") from None
        if not isinstance(header, dict) or not isinstance(claims, dict) or header.get("alg") != "RS256":
            raise Problem(401, "INVALID_TOKEN", "only RS256 tokens are accepted")
        key = self._key(header.get("kid"))
        if key is None:
            raise Problem(401, "INVALID_TOKEN", "unknown signing key")
        n, e = key
        k = (n.bit_length() + 7) // 8
        digest = SHA256_DIGEST_INFO + hashlib.sha256((head_b64 + "." + body_b64).encode()).digest()
        expected = b"\x00\x01" + b"\xff" * (k - len(digest) - 3) + b"\x00" + digest
        signed = int.from_bytes(sig, "big")
        if len(sig) != k or signed >= n or not hmac.compare_digest(pow(signed, e, n).to_bytes(k, "big"), expected):
            raise Problem(401, "INVALID_TOKEN", "bad token signature")
        now = self.clock().timestamp()
        if not isinstance(claims.get("exp"), (int, float)) or claims["exp"] + self.leeway <= now:
            raise Problem(401, "INVALID_TOKEN", "token expired")
        if isinstance(claims.get("nbf"), (int, float)) and claims["nbf"] - self.leeway > now:
            raise Problem(401, "INVALID_TOKEN", "token not yet valid")
        aud = claims.get("aud")
        if self.audience not in (aud if isinstance(aud, list) else [aud]):
            raise Problem(401, "INVALID_TOKEN", "token is not for audience %s" % self.audience)
        if claims.get("iss") != self.issuer:
            raise Problem(401, "INVALID_TOKEN", "token from another issuer")
        roles = claims.get("roles") or (claims.get("realm_access") or {}).get("roles") or []
        mfi = claims.get("mfi_id")
        return Principal(claims.get("sub"), mfi if isinstance(mfi, str) and mfi else None,
                         [r for r in roles if isinstance(r, str)])


# ── HTML (self-contained: inline style, no script, no external asset — INT-005) ──
def render_html(view):
    h = html.escape
    colours = {"operational": "#1a7f37", "maintenance": "#0969da", "unknown": "#6e7781",
               "degraded": "#9a6700", "down": "#cf222e"}

    def badge(status):
        return '<b style="color:%s">%s</b>' % (colours.get(status, "#000"), h(status))

    def incident(i):
        steps = "".join("<li>%s %s: %s</li>" % (h(t["at"]), h(t["status"]), h(t["message"])) for t in i["timeline"])
        return "<li><b>%s %s</b> %s (%s) since %s<ul>%s</ul></li>" % (
            h(i["id"]), h(i["title"]), h(i["severity"]), h(i["status"]), h(i["started_at"]), steps)

    rows = "".join("<tr><td>%s</td><td>%s</td></tr>" % (h(c["id"]), badge(c["status"])) for c in view["components"])
    maint = "".join("<li>%s %s: %s to %s (%s)</li>" % (h(m["id"]), h(m["title"]), h(m["starts_at"]), h(m["ends_at"]),
                                                     h(m["state"])) for m in view["maintenance"]) or "<li>none</li>"
    return ("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>SMSS status</title>"
            "<style>body{font-family:sans-serif;margin:2em}td{padding:.2em 1em}</style></head><body>"
            "<h1>SMSS status%s</h1><p>Overall: %s. Monitoring %s. Generated %s.</p>"
            "<h2>Components</h2><table>%s</table>"
            "<h2>Open incidents</h2><ul>%s</ul><h2>Recent incidents</h2><ul>%s</ul>"
            "<h2>Planned maintenance</h2><ul>%s</ul></body></html>") % (
        h(" for " + view["mfi_id"]) if view["mfi_id"] else "", badge(view["overall"]), h(view["monitoring"]),
        h(view["generated_at"]), rows,
        "".join(incident(i) for i in view["incidents"]["open"]) or "<li>none</li>",
        "".join(incident(i) for i in view["incidents"]["recent"]) or "<li>none</li>", maint)


# ── HTTP ──
PREFIX = "/api/status/v1"
ROUTES = [  # (pattern, StatusPage method, success status)
    (r"/incidents", "create_incident", 201),
    (r"/incidents/(?P<id>INC-\d+)/updates", "update_incident", 200),
    (r"/incidents/(?P<id>INC-\d+)/close", "close_incident", 200),
    (r"/maintenance", "announce_maintenance", 201),
    (r"/maintenance/(?P<id>MNT-\d+)/updates", "update_maintenance", 200),
    (r"/maintenance/(?P<id>MNT-\d+)/cancel", "cancel_maintenance", 200),
]


def make_handler(page, verifier, max_body=65536):
    class Handler(BaseHTTPRequestHandler):
        def _send(self, code, body, ctype="application/json"):
            data = body.encode() if isinstance(body, str) else json.dumps(body, indent=1).encode()
            self.send_response(code)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(len(data)))
            self.send_header("Cache-Control", "no-store")
            self.end_headers()
            self.wfile.write(data)

        def _problem(self, p):
            self._send(p.status, p.body(urlsplit(self.path).path), "application/problem+json")

        def _principal(self):
            auth = self.headers.get("Authorization") or ""
            if not auth.startswith("Bearer "):
                raise Problem(401, "UNAUTHENTICATED", "a Keycloak bearer token is required")
            return verifier.verify(auth[len("Bearer "):].strip())

        def _body(self):
            if self.headers.get("Transfer-Encoding"):
                raise Problem(411, "LENGTH_REQUIRED", "send a Content-Length body, not chunked")
            try:
                n = int(self.headers.get("Content-Length") or 0)
            except ValueError:
                raise Problem(400, "BAD_CONTENT_LENGTH", "Content-Length is not a number") from None
            if n < 0:
                raise Problem(400, "BAD_CONTENT_LENGTH", "Content-Length is negative")
            if n > max_body:
                raise Problem(413, "BODY_TOO_LARGE", "request body over %d bytes" % max_body)
            try:
                body = json.loads(self.rfile.read(n) or b"{}")
            except ValueError:
                raise Problem(400, "INVALID_JSON", "request body is not JSON") from None
            if not isinstance(body, dict):
                raise Problem(400, "INVALID_JSON", "request body must be a JSON object")
            return body

        def do_GET(self):
            url = urlsplit(self.path)
            if url.path == "/healthz":
                return self._send(200, {"status": "UP"})
            try:
                principal = self._principal()
                mfi = (parse_qs(url.query).get("mfi_id") or [None])[0]
                if url.path == PREFIX + "/status":
                    return self._send(200, page.view(principal, mfi))
                if url.path == PREFIX + "/page":
                    return self._send(200, render_html(page.view(principal, mfi)), "text/html; charset=utf-8")
                m = re.fullmatch(re.escape(PREFIX) + r"/incidents/(INC-\d+)", url.path)
                if m:
                    return self._send(200, page.incident(m.group(1), principal))
                raise Problem(404, "NOT_FOUND", "no such resource")
            except Problem as p:
                return self._problem(p)
            except Exception as e:  # noqa: BLE001 - report, keep serving
                sys.stderr.write("statuspage: %r\n" % e)
                return self._problem(Problem(500, "INTERNAL_ERROR", "unexpected error"))

        def do_POST(self):
            try:
                principal = self._principal()
                path = urlsplit(self.path).path
                for pattern, name, ok in ROUTES:
                    m = re.fullmatch(re.escape(PREFIX) + pattern, path)
                    if m:
                        break
                else:
                    raise Problem(404, "NOT_FOUND", "no such resource")
                key = (self.headers.get("Idempotency-Key") or "").strip()
                if not key:
                    raise Problem(400, "IDEMPOTENCY_KEY_REQUIRED", "state-changing requests need an Idempotency-Key")
                body = self._body()
                args = ([m.group("id")] if "id" in m.groupdict() else []) + [body, principal]
                status, result = page.idempotent("%s|%s|%s" % (principal.subject, path, key), body,
                                                 lambda: (ok, getattr(page, name)(*args)))
                return self._send(status, result)
            except Problem as p:
                return self._problem(p)
            except Exception as e:  # noqa: BLE001 - report, keep serving
                sys.stderr.write("statuspage: %r\n" % e)
                return self._problem(Problem(500, "INTERNAL_ERROR", "unexpected error"))

        def log_message(self, fmt, *args):
            sys.stderr.write("statuspage: " + fmt % args + "\n")

    return Handler


def read_services(path):
    with open(path) as f:
        return [line.strip() for line in f if line.strip() and not line.startswith("#")]


def main():
    env = os.environ
    data_dir = env.get("DATA_DIR", "/data")
    os.makedirs(data_dir, exist_ok=True)
    jwks_url = env.get("JWKS_URL", "http://keycloak:8080/realms/smss/protocol/openid-connect/certs")

    def fetch_jwks():
        with urllib.request.urlopen(jwks_url, timeout=5) as resp:
            return json.loads(resp.read())

    page = StatusPage(policy=MaintenancePolicy.from_env(env),
                      health=prometheus_health(prometheus_query(env.get("PROMETHEUS_URL", "http://prometheus:9090"))),
                      services=read_services(env.get("SERVICES_FILE", "/smss/services.list")),
                      data_dir=data_dir, recent_days=float(env.get("STATUSPAGE_RECENT_DAYS", "14")),
                      idempotency_ttl_hours=float(env.get("STATUSPAGE_IDEMPOTENCY_TTL_HOURS", "24")),
                      idempotency_max_keys=int(env.get("STATUSPAGE_IDEMPOTENCY_MAX_KEYS", "10000")),
                      operator_roles=[r.strip() for r in env.get("STATUSPAGE_OPERATOR_ROLES",
                                      "sse-platform-operator,sse-support-engineer").split(",") if r.strip()])
    try:   # refuses to start without an issuer / audience (fail closed)
        verifier = JwtVerifier(fetch_jwks, issuer=env.get("JWT_ISSUER", ""), audience=env.get("JWT_AUDIENCE", ""),
                               leeway_seconds=int(env.get("JWT_LEEWAY_SECONDS", "30")))
    except ValueError as e:
        sys.exit("statuspage: %s" % e)
    server = ThreadingHTTPServer(("0.0.0.0", int(env.get("PORT", "8080"))), make_handler(page, verifier))
    print("statuspage listening on %s; maintenance policy %s" % (server.server_address[1], page.policy.describe()),
          flush=True)
    server.serve_forever()


if __name__ == "__main__":
    main()
