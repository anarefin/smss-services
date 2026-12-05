"""Unit tests for the simulated on-call pager (platform-compose#05, NFR-OPS-002).

Run: python3 -m unittest discover -s deploy/alerting/oncall -p 'test_*.py'
Stdlib only; Alertmanager is replaced by a recording fake (its silence API is the only outbound call).
"""
import datetime as dt
import json
import os
import tempfile
import unittest

import pager

EAT = dt.timezone(dt.timedelta(hours=3))
ROTATION = {
    "utc_offset_hours": 3,
    "anchor": "2026-11-30T08:00:00",     # a Monday 08:00 EAT handover
    "rotation_days": 7,
    "primary": ["oncall-a", "oncall-b", "oncall-c"],
    "escalation": ["platform-lead"],
}


def at(s):
    return dt.datetime.fromisoformat(s).replace(tzinfo=EAT)


def notification(receiver, status, incident, starts_at, severity="P1", **extra):
    labels = {"alertname": incident.split("/")[0], "incident": incident, "severity": severity}
    labels.update(extra)
    return {"version": "4", "status": status, "receiver": receiver, "groupLabels": {"incident": incident},
            "alerts": [{"status": status, "labels": labels, "annotations": {"summary": incident},
                        "startsAt": starts_at.isoformat(), "fingerprint": "f-" + incident}]}


class FakeAlertmanager:
    def __init__(self):
        self.silences = []

    def create_silence(self, body):
        self.silences.append(body)
        return "silence-%d" % len(self.silences)


class PagerTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.am = FakeAlertmanager()
        self.now = at("2026-12-05T10:00:00")
        self.pager = pager.Pager(ROTATION, ack_target_seconds=900, silence_hours=4,
                                 alertmanager=self.am, data_dir=self.tmp.name, clock=lambda: self.now)

    def tearDown(self):
        self.tmp.cleanup()

    def test_NFR_OPS_002_rotation_picks_the_weekly_primary_and_hands_over_monday_0800_EAT(self):
        self.assertEqual("oncall-a", self.pager.on_call("primary", at("2026-11-30T08:00:00")))
        self.assertEqual("oncall-a", self.pager.on_call("primary", at("2026-12-07T07:59:00")))
        self.assertEqual("oncall-b", self.pager.on_call("primary", at("2026-12-07T08:00:00")))
        self.assertEqual("oncall-a", self.pager.on_call("primary", at("2026-12-21T08:00:00")))
        self.assertEqual("platform-lead", self.pager.on_call("escalation", at("2026-12-05T03:00:00")))

    def test_NFR_OPS_002_p1_notification_pages_the_on_call_primary(self):
        started = at("2026-12-05T09:58:00")
        self.pager.receive("p1", notification("oncall-p1", "firing", "ServiceDown/aml", started, service="aml"))
        inc = self.pager.incident("ServiceDown/aml")
        self.assertEqual("P1", inc["severity"])
        self.assertEqual("oncall-a", inc["paged"])
        self.assertEqual(self.now.isoformat(), inc["first_paged_at"])
        self.assertIsNone(inc["acked_at"])
        self.assertEqual(1, self.pager.metrics_counters[("pages", "p1", "P1")])
        with open(os.path.join(self.tmp.name, "pages.jsonl")) as f:
            self.assertEqual("ServiceDown/aml", json.loads(f.readline())["incident"])

    def test_NFR_OPS_002_ack_records_time_to_acknowledge_and_silences_the_incident(self):
        self.pager.receive("p1", notification("oncall-p1", "firing", "ServiceDown/aml", at("2026-12-05T09:59:00")))
        self.now = at("2026-12-05T10:06:30")
        inc = self.pager.ack("ServiceDown/aml", "oncall-a")
        self.assertEqual(390, inc["tta_seconds"])          # 10:00:00 page -> 10:06:30 ack
        self.assertTrue(inc["within_target"])
        silence = self.am.silences[0]
        self.assertEqual([{"name": "incident", "value": "ServiceDown/aml", "isRegex": False, "isEqual": True}],
                         silence["matchers"])
        self.assertEqual("oncall-a", silence["createdBy"])
        self.assertEqual(at("2026-12-05T14:06:30"), dt.datetime.fromisoformat(silence["endsAt"]))

    def test_NFR_OPS_002_ack_after_15_minutes_misses_the_target(self):
        self.pager.receive("p1", notification("oncall-p1", "firing", "ServiceDown/aml", at("2026-12-05T09:59:00")))
        self.now = at("2026-12-05T10:15:01")
        inc = self.pager.ack("ServiceDown/aml", "oncall-a")
        self.assertEqual(901, inc["tta_seconds"])
        self.assertFalse(inc["within_target"])
        text = self.pager.metrics_text()
        self.assertIn("smss_oncall_p1_acks_total 1", text)
        self.assertIn("smss_oncall_p1_acks_within_target_total 0", text)
        self.assertIn("smss_oncall_p1_ack_seconds_sum 901", text)

    def test_NFR_OPS_002_escalation_notification_pages_the_escalation_tier(self):
        self.pager.receive("p1", notification("oncall-p1", "firing", "ServiceDown/aml", at("2026-12-05T09:59:00")))
        self.now = at("2026-12-05T10:15:30")
        self.pager.receive("escalation", notification("oncall-escalation", "firing", "ServiceDown/aml",
                                                      at("2026-12-05T10:15:00"), escalation="true",
                                                      source_alert="ServiceDown"))
        inc = self.pager.incident("ServiceDown/aml")
        self.assertEqual("platform-lead", inc["escalated_to"])
        self.assertEqual(self.now.isoformat(), inc["escalated_at"])
        self.assertIn("smss_oncall_escalations_total 1", self.pager.metrics_text())

    def test_NFR_OPS_002_unacked_open_p1_gauge_and_resolution(self):
        self.pager.receive("p1", notification("oncall-p1", "firing", "ServiceDown/aml", at("2026-12-05T09:59:00")))
        self.assertIn("smss_oncall_p1_unacknowledged 1", self.pager.metrics_text())
        self.pager.receive("p1", notification("oncall-p1", "resolved", "ServiceDown/aml", at("2026-12-05T09:59:00")))
        self.assertIsNotNone(self.pager.incident("ServiceDown/aml")["resolved_at"])
        self.assertIn("smss_oncall_p1_unacknowledged 0", self.pager.metrics_text())

    def test_NFR_OPS_002_ack_of_unknown_incident_is_rejected(self):
        with self.assertRaises(KeyError):
            self.pager.ack("Nope/x", "oncall-a")
        self.assertEqual([], self.am.silences)


class PagerHttpAuthTest(unittest.TestCase):
    """Bearer-token authentication at the HTTP seam: webhooks only from Alertmanager's principal, acks only from
    an on-call principal, and the recorded acknowledger is the authenticated principal, never the request body."""

    def setUp(self):
        import threading
        import urllib.request  # noqa: F401
        self.tmp = tempfile.TemporaryDirectory()
        tokens = os.path.join(self.tmp.name, "tokens")
        os.makedirs(tokens)
        for principal, token in (("alertmanager", "am-secret"), ("oncall-engineer-1", "eng1-secret")):
            with open(os.path.join(tokens, principal), "w") as f:
                f.write(token + "\n")
        self.am = FakeAlertmanager()
        self.pager = pager.Pager(ROTATION, ack_target_seconds=900, silence_hours=4, alertmanager=self.am,
                                 data_dir=self.tmp.name)
        self.server = pager.ThreadingHTTPServer(("127.0.0.1", 0), pager.make_handler(
            self.pager, pager.load_tokens(tokens)))
        threading.Thread(target=self.server.serve_forever, daemon=True).start()
        self.base = "http://127.0.0.1:%d" % self.server.server_address[1]

    def tearDown(self):
        self.server.shutdown()
        self.server.server_close()
        self.tmp.cleanup()

    def call(self, method, path, body=None, token=None):
        import urllib.error
        import urllib.request
        req = urllib.request.Request(self.base + path, method=method,
                                     data=None if body is None else json.dumps(body).encode(),
                                     headers={"Content-Type": "application/json"})
        if token:
            req.add_header("Authorization", "Bearer " + token)
        try:
            with urllib.request.urlopen(req, timeout=5) as resp:
                return resp.status, json.loads(resp.read() or b"null")
        except urllib.error.HTTPError as e:
            return e.code, None

    def page(self):
        return self.call("POST", "/webhook/p1", notification("oncall-p1", "firing", "ServiceDown/aml",
                                                             at("2026-12-05T09:59:00")), token="am-secret")

    def test_NFR_OPS_002_unauthenticated_ack_is_refused(self):
        self.assertEqual(200, self.page()[0])
        self.assertEqual(401, self.call("POST", "/ack", {"incident": "ServiceDown/aml", "by": "x"})[0])
        self.assertEqual(401, self.call("POST", "/ack", {"incident": "ServiceDown/aml"}, token="wrong")[0])
        self.assertEqual([], self.am.silences)
        self.assertIsNone(self.pager.incident("ServiceDown/aml")["acked_at"])

    def test_NFR_OPS_002_unauthenticated_or_non_alertmanager_webhook_is_refused(self):
        body = notification("oncall-p1", "firing", "ServiceDown/aml", at("2026-12-05T09:59:00"))
        self.assertEqual(401, self.call("POST", "/webhook/p1", body)[0])
        self.assertEqual(403, self.call("POST", "/webhook/p1", body, token="eng1-secret")[0])
        self.assertEqual([], self.pager.pages)

    def test_NFR_OPS_002_alertmanager_principal_cannot_acknowledge(self):
        self.page()
        self.assertEqual(403, self.call("POST", "/ack", {"incident": "ServiceDown/aml"}, token="am-secret")[0])

    def test_NFR_OPS_002_ack_records_the_authenticated_principal_not_the_body(self):
        self.page()
        code, inc = self.call("POST", "/ack", {"incident": "ServiceDown/aml", "by": "someone-else"}, token="eng1-secret")
        self.assertEqual(200, code)
        self.assertEqual("oncall-engineer-1", inc["acked_by"])
        self.assertEqual("oncall-engineer-1", self.am.silences[0]["createdBy"])

    def test_NFR_OPS_002_incident_and_page_lists_need_a_token(self):
        self.assertEqual(401, self.call("GET", "/incidents")[0])
        self.assertEqual(401, self.call("GET", "/pages")[0])
        self.assertEqual(200, self.call("GET", "/incidents", token="eng1-secret")[0])
        self.assertEqual(200, self.call("GET", "/healthz")[0])


if __name__ == "__main__":
    unittest.main()
