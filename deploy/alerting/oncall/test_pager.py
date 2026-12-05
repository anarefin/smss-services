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


if __name__ == "__main__":
    unittest.main()
