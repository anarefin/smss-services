"""Tests for the per-MFI status page (platform-compose#07, NFR-OPS-003, NFR-AVL-002). Stdlib only.
Run: python3 -m unittest discover -s deploy/statuspage -p 'test_*.py'
"""
import datetime as dt
import json
import unittest

import statuspage as sp

EAT = dt.timezone(dt.timedelta(hours=3))
NOW = dt.datetime(2026, 12, 1, 10, 0, tzinfo=EAT)


def at(day, hh, mm=0):
    return dt.datetime(2026, 12, day, hh, mm, tzinfo=EAT).isoformat()


class FixedClock:
    def __init__(self, now):
        self.now = now

    def __call__(self):
        return self.now


def page(window=("22:00", "05:00"), notice_days=5, health=None, services=("finance", "aml")):
    policy = sp.MaintenancePolicy(window[0], window[1], notice_days) if window else sp.MaintenancePolicy(None, None, notice_days)
    return sp.StatusPage(policy=policy, health=health or (lambda: {}), services=list(services),
                         clock=FixedClock(NOW), data_dir=None)


OPERATOR = sp.Principal("ops-1", None, {"sse-platform-operator"})


class MaintenanceTest(unittest.TestCase):
    def announce(self, p, start, end, scope=None):
        return p.announce_maintenance({"title": "DB upgrade", "starts_at": start, "ends_at": end,
                                       "scope": scope or {"platform": True}}, OPERATOR)

    def test_NFR_AVL_002_announcement_less_than_notice_period_ahead_is_refused(self):
        p = page()
        with self.assertRaises(sp.Problem) as e:
            self.announce(p, at(5, 23), at(6, 2))          # 4 days 13 h ahead
        self.assertEqual("MAINTENANCE_NOTICE_TOO_SHORT", e.exception.code)
        self.assertEqual("DB upgrade", self.announce(p, at(6, 23), at(7, 2))["title"])   # 5 days 13 h ahead

    def test_NFR_AVL_002_announcement_outside_permitted_window_is_refused(self):
        p = page(window=("22:00", "05:00"))
        for start, end in ((at(10, 21), at(10, 23)), (at(10, 23), at(11, 6)), (at(10, 12), at(10, 13)),
                           (at(10, 22), at(12, 2))):
            with self.assertRaises(sp.Problem) as e:
                self.announce(p, start, end)
            self.assertEqual("MAINTENANCE_OUTSIDE_PERMITTED_WINDOW", e.exception.code, (start, end))
        self.assertTrue(self.announce(p, at(10, 22), at(11, 5)))       # the whole night window
        self.assertTrue(self.announce(p, at(11, 1), at(11, 4)))        # after midnight

    def test_NFR_AVL_002_window_and_notice_period_are_configurable(self):
        day = page(window=("05:00", "22:00"), notice_days=7)          # the other reading of the open question
        with self.assertRaises(sp.Problem):
            self.announce(day, at(10, 23), at(11, 2))
        with self.assertRaises(sp.Problem) as e:
            self.announce(day, at(7, 10), at(7, 12))                    # 6 days ahead < 7
        self.assertEqual("MAINTENANCE_NOTICE_TOO_SHORT", e.exception.code)
        self.assertTrue(self.announce(day, at(10, 10), at(10, 12)))
        p = sp.StatusPage(policy=sp.MaintenancePolicy.from_env({"SMSS_MAINTENANCE_WINDOW_START_EAT": "01:00",
                                                                "SMSS_MAINTENANCE_WINDOW_END_EAT": "03:30",
                                                                "SMSS_MAINTENANCE_NOTICE_DAYS": "2"}),
                          health=lambda: {}, services=[], clock=FixedClock(NOW), data_dir=None)
        self.assertTrue(self.announce(p, at(4, 1), at(4, 3, 30)))
        with self.assertRaises(sp.Problem):
            self.announce(p, at(4, 1), at(4, 3, 31))

    def test_NFR_AVL_002_no_window_configured_refuses_every_announcement(self):
        p = page(window=None)
        with self.assertRaises(sp.Problem) as e:
            self.announce(p, at(10, 23), at(11, 2))
        self.assertEqual("MAINTENANCE_WINDOW_NOT_CONFIGURED", e.exception.code)

    def test_NFR_AVL_002_rescheduling_is_checked_again_and_cancel_is_recorded(self):
        p = page()
        m = self.announce(p, at(10, 23), at(11, 2))
        with self.assertRaises(sp.Problem):
            p.update_maintenance(m["id"], {"starts_at": at(10, 12), "ends_at": at(10, 13)}, OPERATOR)
        m = p.update_maintenance(m["id"], {"starts_at": at(12, 23), "ends_at": at(13, 1), "message": "moved"}, OPERATOR)
        self.assertEqual(at(12, 23), m["starts_at"])
        m = p.cancel_maintenance(m["id"], {"message": "not needed"}, OPERATOR)
        self.assertEqual("cancelled", m["status"])
        self.assertEqual(["announced", "rescheduled", "cancelled"], [e["status"] for e in m["timeline"]])


MFI_A = sp.Principal("user-a", "mfi-a", {"branch-manager"})
MFI_B = sp.Principal("user-b", "mfi-b", {"mfi-admin"})


def incident(p, title, scope, **extra):
    body = {"title": title, "severity": "P1", "scope": scope, "message": "investigating"}
    body.update(extra)
    return p.create_incident(body, OPERATOR)


class IncidentTest(unittest.TestCase):
    def test_NFR_OPS_003_sse_operations_create_update_and_close_with_timeline_and_evidence(self):
        p = page()
        inc = incident(p, "Payments delayed", {"mfi_ids": ["mfi-a"]}, bot_reportable=True,
                       components=["payment-tracker"], alert_incident="ServiceDown/payment-tracker",
                       evidence=[{"ref": "grafana:/d/smss-kpi?from=1764572400000", "description": "error spike"}])
        self.assertEqual("investigating", inc["status"])
        NOW_PLUS = NOW + dt.timedelta(minutes=20)
        p.clock = FixedClock(NOW_PLUS)
        inc = p.update_incident(inc["id"], {"status": "identified", "message": "provider timeout",
                                            "evidence": [{"ref": "trace:4bf92f3577b34da6a3ce929d0e0e4736"}]}, OPERATOR)
        p.clock = FixedClock(NOW + dt.timedelta(hours=1))
        inc = p.close_incident(inc["id"], {"message": "fixed", "root_cause": "connection pool exhausted",
                                           "evidence": [{"ref": "oncall-pager:ServiceDown/payment-tracker"}]}, OPERATOR)
        self.assertEqual("resolved", inc["status"])
        self.assertEqual(["investigating", "identified", "resolved"], [e["status"] for e in inc["timeline"]])
        self.assertEqual(["ops-1"] * 3, [e["by"] for e in inc["timeline"]])
        self.assertEqual(["grafana:/d/smss-kpi?from=1764572400000", "trace:4bf92f3577b34da6a3ce929d0e0e4736",
                          "oncall-pager:ServiceDown/payment-tracker"], [e["ref"] for e in inc["evidence"]])
        # the BoT incident-procedure record: who, what, when, impact window, cause
        self.assertTrue(inc["bot_reportable"])
        self.assertEqual(NOW.isoformat(), inc["started_at"])
        self.assertEqual((NOW + dt.timedelta(hours=1)).isoformat(), inc["ended_at"])
        self.assertEqual(3600, inc["duration_seconds"])
        self.assertEqual("connection pool exhausted", inc["root_cause"])
        with self.assertRaises(sp.Problem) as e:
            p.update_incident(inc["id"], {"status": "monitoring", "message": "again"}, OPERATOR)
        self.assertEqual("INCIDENT_CLOSED", e.exception.code)

    def test_NFR_OPS_003_only_sse_operations_may_change_notices(self):
        p = page()
        with self.assertRaises(sp.Problem) as e:
            p.create_incident({"title": "x", "severity": "P1", "scope": {"platform": True}, "message": "m"}, MFI_A)
        self.assertEqual(403, e.exception.status)
        with self.assertRaises(sp.Problem):
            p.announce_maintenance({"title": "x", "starts_at": at(10, 23), "ends_at": at(11, 1),
                                    "scope": {"platform": True}}, MFI_A)

    def test_NFR_OPS_003_invalid_status_severity_or_evidence_is_refused(self):
        p = page()
        for body in ({"title": "x", "severity": "P9", "scope": {"platform": True}, "message": "m"},
                     {"title": "x", "severity": "P1", "scope": {}, "message": "m"},
                     {"title": "x", "severity": "P1", "scope": {"platform": True}, "message": "m", "evidence": [{}]}):
            with self.assertRaises(sp.Problem):
                p.create_incident(body, OPERATOR)
        inc = incident(p, "x", {"platform": True})
        with self.assertRaises(sp.Problem):
            p.update_incident(inc["id"], {"status": "resolved", "message": "use close"}, OPERATOR)


class ViewTest(unittest.TestCase):
    HEALTH = {"finance": {"up": 1, "ready": 1}, "aml": {"up": 1, "ready": 0}, "apisix": {"up": 1, "ready": None}}

    def test_NFR_OPS_003_status_page_shows_component_health_from_monitoring(self):
        view = page(health=lambda: self.HEALTH).view(MFI_A)
        self.assertEqual({"finance": "operational", "aml": "degraded", "apisix": "operational"},
                         {c["id"]: c["status"] for c in view["components"]})
        self.assertEqual("degraded", view["overall"])
        down = page(health=lambda: {"finance": {"up": 0, "ready": 0}}).view(MFI_A)
        self.assertEqual({"finance": "down", "aml": "unknown", "apisix": "unknown"},
                         {c["id"]: c["status"] for c in down["components"]})
        blind = page(health=lambda: None).view(MFI_A)
        self.assertEqual("unavailable", blind["monitoring"])
        self.assertEqual({"unknown"}, {c["status"] for c in blind["components"]})

    def test_NFR_OPS_003_mfi_sees_only_its_own_and_platform_wide_notices(self):
        p = page(health=lambda: self.HEALTH)
        own = incident(p, "A only", {"mfi_ids": ["mfi-a", "mfi-c"]})
        other = incident(p, "B only", {"mfi_ids": ["mfi-b"]})
        platform = incident(p, "Everyone", {"platform": True})
        p.announce_maintenance({"title": "B upgrade", "starts_at": at(10, 23), "ends_at": at(11, 1),
                                "scope": {"mfi_ids": ["mfi-b"]}}, OPERATOR)
        p.announce_maintenance({"title": "Platform upgrade", "starts_at": at(10, 23), "ends_at": at(11, 1),
                                "scope": {"platform": True}}, OPERATOR)
        a = p.view(MFI_A)
        self.assertEqual({own["id"], platform["id"]}, {i["id"] for i in a["incidents"]["open"]})
        self.assertEqual(["Platform upgrade"], [m["title"] for m in a["maintenance"]])
        self.assertNotIn("mfi-c", json.dumps(a))                       # other MFIs a notice names stay hidden
        self.assertNotIn("mfi-b", json.dumps(a))
        self.assertEqual({other["id"], platform["id"]}, {i["id"] for i in p.view(MFI_B)["incidents"]["open"]})
        with self.assertRaises(sp.Problem) as e:
            p.incident(other["id"], MFI_A)
        self.assertEqual(404, e.exception.status)
        with self.assertRaises(sp.Problem) as e:
            p.view(MFI_A, mfi_id="mfi-b")                              # an MFI cannot ask for another's view
        self.assertEqual(403, e.exception.status)
        self.assertEqual(3, len(p.view(OPERATOR)["incidents"]["open"]))
        self.assertEqual({other["id"], platform["id"]},
                         {i["id"] for i in p.view(OPERATOR, mfi_id="mfi-b")["incidents"]["open"]})
        with self.assertRaises(sp.Problem) as e:
            p.view(sp.Principal("svc", None, {"smss-service"}))       # no tenant, not SSE: nothing
        self.assertEqual(403, e.exception.status)

    def test_NFR_OPS_003_recent_incidents_and_running_maintenance_are_listed(self):
        p = page(health=lambda: self.HEALTH)
        old = incident(p, "old", {"platform": True})
        p.close_incident(old["id"], {"message": "done"}, OPERATOR)
        p.announce_maintenance({"title": "Finance patch", "starts_at": at(10, 23), "ends_at": at(11, 1),
                                "scope": {"platform": True}, "components": ["finance"]}, OPERATOR)
        p.clock = FixedClock(dt.datetime(2026, 12, 10, 23, 30, tzinfo=EAT))
        v = p.view(MFI_A)
        self.assertEqual([old["id"]], [i["id"] for i in v["incidents"]["recent"]])
        self.assertEqual("in_progress", v["maintenance"][0]["state"])
        self.assertEqual("maintenance", {c["id"]: c["status"] for c in v["components"]}["finance"])
        p.clock = FixedClock(NOW + dt.timedelta(days=15))
        self.assertEqual([], p.view(MFI_A)["incidents"]["recent"])


class PersistenceTest(unittest.TestCase):
    def test_NFR_OPS_003_notices_survive_a_restart(self):
        import tempfile
        with tempfile.TemporaryDirectory() as d:
            p = sp.StatusPage(policy=sp.MaintenancePolicy("22:00", "05:00", 5), health=lambda: {}, services=[],
                              clock=FixedClock(NOW), data_dir=d)
            inc = incident(p, "kept", {"platform": True})
            q = sp.StatusPage(policy=p.policy, health=lambda: {}, services=[], clock=FixedClock(NOW), data_dir=d)
            self.assertEqual("kept", q.incident(inc["id"], MFI_A)["title"])
            self.assertEqual("INC-0002", incident(q, "next", {"platform": True})["id"])


class IdempotencyTest(unittest.TestCase):
    def test_NFR_OPS_003_stored_idempotency_keys_expire_and_are_bounded(self):
        clock = FixedClock(NOW)
        p = sp.StatusPage(policy=sp.MaintenancePolicy("22:00", "05:00", 5), health=lambda: {}, services=[],
                          clock=clock, data_dir=None, idempotency_ttl_hours=24, idempotency_max_keys=3)
        p.idempotent("k", {"a": 1}, lambda: (201, {"n": 1}))
        with self.assertRaises(sp.Problem):                       # reused within the TTL: refused
            p.idempotent("k", {"a": 2}, lambda: (201, {"n": 2}))
        clock.now = NOW + dt.timedelta(hours=25)
        self.assertEqual((201, {"n": 2}), p.idempotent("k", {"a": 2}, lambda: (201, {"n": 2})))   # expired: new request
        for i in range(10):
            p.idempotent("x%d" % i, {}, lambda: (200, {}))
        self.assertLessEqual(len(p.state["idempotency"]), 3)
        self.assertIn("x9", p.state["idempotency"])                # the newest are kept


class MonitoringTest(unittest.TestCase):
    def test_NFR_OPS_003_component_health_is_read_from_prometheus(self):
        answers = {
            'up{job="smss-metrics"}': [({"service": "finance"}, "1"), ({"service": "aml"}, "0")],
            'probe_success{job="smss-readiness",probe="readiness"}': [({"service": "finance"}, "1"),
                                                                      ({"service": "aml"}, "0")],
            'up{job="apisix"}': [({"service": "apisix"}, "1")]}
        health = sp.prometheus_health(lambda q: answers[q])()
        self.assertEqual({"finance": {"up": 1, "ready": 1}, "aml": {"up": 0, "ready": 0},
                          "apisix": {"up": 1, "ready": None}}, health)

        def broken(q):
            raise OSError("connection refused")
        self.assertIsNone(sp.prometheus_health(broken)())


# ── HTTP API with real RS256 tokens ──
import base64
import hashlib
import random
import threading
import urllib.error
import urllib.request
from http.server import ThreadingHTTPServer


def _prime(bits, rnd):
    while True:
        n = rnd.getrandbits(bits) | (1 << (bits - 1)) | 1
        if all(pow(a, n - 1, n) == 1 for a in (2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37)):
            return n


def rsa_key(seed):
    rnd = random.Random(seed)
    e = 65537
    while True:
        p, q = _prime(512, rnd), _prime(512, rnd)
        phi = (p - 1) * (q - 1)
        if p != q and phi % e:
            return p * q, e, pow(e, -1, phi)


def b64(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=").decode()


def sign(key, claims, kid="k1"):
    n, _, d = key
    head = b64(json.dumps({"alg": "RS256", "typ": "JWT", "kid": kid}).encode())
    body = b64(json.dumps(claims).encode())
    k = (n.bit_length() + 7) // 8
    digest = bytes.fromhex("3031300d060960864801650304020105000420") + hashlib.sha256((head + "." + body).encode()).digest()
    em = b"\x00\x01" + b"\xff" * (k - len(digest) - 3) + b"\x00" + digest
    sig = pow(int.from_bytes(em, "big"), d, n).to_bytes(k, "big")
    return head + "." + body + "." + b64(sig)


KEY, OTHER_KEY = rsa_key(1), rsa_key(2)
ISSUER = "http://localhost:8180/realms/smss"


def jwks():
    n, e, _ = KEY
    return {"keys": [{"kty": "RSA", "kid": "k1", "alg": "RS256", "use": "sig",
                      "n": b64(n.to_bytes((n.bit_length() + 7) // 8, "big")), "e": b64(e.to_bytes(3, "big"))}]}


def token(key=KEY, **claims):
    base = {"iss": ISSUER, "aud": ["smss", "account"], "sub": "u1", "exp": int(NOW.timestamp()) + 300}
    base.update(claims)
    return sign(key, {k: v for k, v in base.items() if v is not None})


class ApiTest(unittest.TestCase):
    def setUp(self):
        self.page = page(health=lambda: {"finance": {"up": 1, "ready": 1}})
        verifier = sp.JwtVerifier(jwks, issuer=ISSUER, audience="smss", clock=FixedClock(NOW))
        self.server = ThreadingHTTPServer(("127.0.0.1", 0), sp.make_handler(self.page, verifier))
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.base = "http://127.0.0.1:%d" % self.server.server_address[1]
        self.ops = token(sub="ops-1", roles=["sse-platform-operator"])
        self.mfi_a = token(sub="user-a", mfi_id="mfi-a", roles=["branch-manager"])

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()

    def call(self, method, path, tok=None, body=None, key=None):
        req = urllib.request.Request(self.base + path, method=method,
                                     data=json.dumps(body).encode() if body is not None else None)
        if tok:
            req.add_header("Authorization", "Bearer " + tok)
        if key:
            req.add_header("Idempotency-Key", key)
        req.add_header("Content-Type", "application/json")
        try:
            with urllib.request.urlopen(req, timeout=5) as r:
                return r.status, r.headers.get("Content-Type"), r.read().decode()
        except urllib.error.HTTPError as e:
            return e.code, e.headers.get("Content-Type"), e.read().decode()

    def test_NFR_OPS_003_api_requires_a_valid_keycloak_token(self):
        for tok in (None, "not.a.jwt", token(key=OTHER_KEY, mfi_id="mfi-a"),            # forged signature
                    token(mfi_id="mfi-a", exp=int(NOW.timestamp()) - 1),                # expired
                    token(mfi_id="mfi-a", aud="account"),                               # not for SMSS
                    token(mfi_id="mfi-a", iss="http://evil/realms/smss")):
            status, ctype, body = self.call("GET", "/api/status/v1/status", tok)
            self.assertEqual(401, status, tok)
            self.assertEqual("application/problem+json", ctype)
        unsigned = b64(b'{"alg":"none"}') + "." + b64(json.dumps({"mfi_id": "mfi-a", "aud": "smss"}).encode()) + "."
        self.assertEqual(401, self.call("GET", "/api/status/v1/status", unsigned)[0])
        self.assertEqual(200, self.call("GET", "/healthz")[0])

    def test_NFR_OPS_003_jwt_verifier_fails_closed_without_issuer_or_audience(self):
        for issuer, audience in (("", "smss"), (None, "smss"), (ISSUER, ""), (ISSUER, None)):
            with self.assertRaises(ValueError):
                sp.JwtVerifier(jwks, issuer=issuer, audience=audience, clock=FixedClock(NOW))

    def test_NFR_OPS_003_unexpected_error_on_read_is_a_problem_500(self):
        def broken():
            raise RuntimeError("boom")
        self.page.health = broken
        status, ctype, text = self.call("GET", "/api/status/v1/status", self.mfi_a)
        self.assertEqual((500, "application/problem+json", "INTERNAL_ERROR"), (status, ctype, json.loads(text)["code"]))
        self.assertNotIn("boom", text)

    def test_NFR_OPS_003_sse_operations_write_through_the_api_and_mfi_reads_its_page(self):
        body = {"title": "Collections slow", "severity": "P2", "scope": {"mfi_ids": ["mfi-a"]}, "message": "looking",
                "evidence": [{"ref": "loki:{service=\"collections\"} |= \"timeout\""}]}
        status, ctype, text = self.call("POST", "/api/status/v1/incidents", self.ops, body)
        self.assertEqual((400, "IDEMPOTENCY_KEY_REQUIRED"), (status, json.loads(text)["code"]))
        status, _, text = self.call("POST", "/api/status/v1/incidents", self.ops, body, key="k-1")
        self.assertEqual(201, status)
        inc = json.loads(text)
        again = self.call("POST", "/api/status/v1/incidents", self.ops, body, key="k-1")
        self.assertEqual((201, inc["id"]), (again[0], json.loads(again[2])["id"]))      # replay, no second notice
        self.assertEqual(403, self.call("POST", "/api/status/v1/incidents", self.mfi_a, body, key="k-2")[0])
        status, _, text = self.call("POST", "/api/status/v1/incidents/%s/updates" % inc["id"], self.ops,
                                    {"status": "monitoring", "message": "recovering"}, key="k-3")
        self.assertEqual(200, status)
        status, _, text = self.call("POST", "/api/status/v1/incidents/%s/close" % inc["id"], self.ops,
                                    {"message": "ok", "root_cause": "slow query"}, key="k-4")
        self.assertEqual("resolved", json.loads(text)["status"])
        status, _, text = self.call("GET", "/api/status/v1/status", self.mfi_a)
        self.assertEqual([inc["id"]], [i["id"] for i in json.loads(text)["incidents"]["recent"]])
        status, _, text = self.call("GET", "/api/status/v1/incidents/" + inc["id"], self.mfi_a)
        self.assertEqual(["investigating", "monitoring", "resolved"], [e["status"] for e in json.loads(text)["timeline"]])
        b = token(sub="user-b", mfi_id="mfi-b", roles=["mfi-admin"])
        self.assertEqual(404, self.call("GET", "/api/status/v1/incidents/" + inc["id"], b)[0])
        self.assertEqual(403, self.call("GET", "/api/status/v1/status?mfi_id=mfi-a", b)[0])

    def test_NFR_OPS_003_malformed_body_length_is_refused_before_reading(self):
        import http.client
        port = self.server.server_address[1]
        for headers, want in (({"Content-Length": "-1"}, 400), ({"Content-Length": "abc"}, 400),
                              ({"Transfer-Encoding": "chunked"}, 411)):
            conn = http.client.HTTPConnection("127.0.0.1", port, timeout=5)
            conn.putrequest("POST", "/api/status/v1/incidents", skip_accept_encoding=True)
            conn.putheader("Authorization", "Bearer " + self.ops)
            conn.putheader("Idempotency-Key", "len-" + want.__str__() + headers.get("Content-Length", "c"))
            for k, v in headers.items():
                conn.putheader(k, v)
            conn.endheaders()
            r = conn.getresponse()
            self.assertEqual((want, "application/problem+json"), (r.status, r.getheader("Content-Type")), headers)
            r.read()
            conn.close()

    def test_NFR_AVL_002_maintenance_refusal_is_a_problem_response(self):
        status, ctype, text = self.call("POST", "/api/status/v1/maintenance", self.ops,
                                        {"title": "x", "starts_at": at(2, 23), "ends_at": at(3, 1),
                                         "scope": {"platform": True}}, key="m-1")
        self.assertEqual((422, "application/problem+json"), (status, ctype))
        self.assertEqual("MAINTENANCE_NOTICE_TOO_SHORT", json.loads(text)["code"])
        status, _, text = self.call("POST", "/api/status/v1/maintenance", self.ops,
                                    {"title": "x", "starts_at": at(10, 23), "ends_at": at(11, 1),
                                     "scope": {"platform": True}}, key="m-2")
        self.assertEqual(201, status)
        mid = json.loads(text)["id"]
        self.assertEqual(200, self.call("POST", "/api/status/v1/maintenance/%s/cancel" % mid, self.ops,
                                        {"message": "no longer needed"}, key="m-3")[0])

    def test_NFR_OPS_003_INT_005_status_page_html_loads_nothing_from_outside(self):
        self.page.create_incident({"title": "<script>x</script>", "severity": "P1", "scope": {"platform": True},
                                   "message": "m"}, OPERATOR)
        status, ctype, html = self.call("GET", "/api/status/v1/page", self.mfi_a)
        self.assertEqual(200, status)
        self.assertTrue(ctype.startswith("text/html"))
        self.assertIn("finance", html)
        self.assertIn("&lt;script&gt;", html)                       # notice text is escaped
        self.assertNotIn("<script", html)
        for external in ("http://", "https://", 'src="//', "href=\"//", "@import"):
            self.assertNotIn(external, html)


if __name__ == "__main__":
    unittest.main()
