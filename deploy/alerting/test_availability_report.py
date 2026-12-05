"""Unit tests for the monthly availability report (platform-compose#05, NFR-AVL-001). Stdlib only.
Run: python3 -m unittest discover -s deploy/alerting -p 'test_availability_report.py'
"""
import datetime as dt
import unittest

import availability_report as rep

UTC = dt.timezone.utc


class WindowTest(unittest.TestCase):
    def test_NFR_AVL_001_month_window_is_calendar_month_in_EAT(self):
        start, end = rep.month_window("2026-11", now=dt.datetime(2027, 1, 1, tzinfo=UTC))
        self.assertEqual(dt.datetime(2026, 10, 31, 21, 0, tzinfo=UTC), start)   # 1 Nov 00:00 EAT
        self.assertEqual(dt.datetime(2026, 11, 30, 21, 0, tzinfo=UTC), end)     # 1 Dec 00:00 EAT

    def test_NFR_AVL_001_current_month_ends_now(self):
        now = dt.datetime(2026, 12, 5, 7, 0, tzinfo=UTC)
        start, end = rep.month_window("2026-12", now=now)
        self.assertEqual(dt.datetime(2026, 11, 30, 21, 0, tzinfo=UTC), start)
        self.assertEqual(now, end)

    def test_NFR_AVL_001_band_seconds_count_06_22_EAT_hours(self):
        start, end = rep.month_window("2026-11", now=dt.datetime(2027, 1, 1, tzinfo=UTC))
        inside, outside = rep.band_seconds(start, end, 6, 22)
        self.assertEqual(30 * 16 * 3600, inside)      # 30 days x 16 h
        self.assertEqual(30 * 8 * 3600, outside)


class ReportTest(unittest.TestCase):
    def fake_query(self, expr):
        api = {"endpoint": "api/finance", "entrypoint": "api"}
        if expr.startswith("smss:availability_target:in_hours"):
            return [({}, "0.995")]
        if expr.startswith("smss:availability_target:out_of_hours"):
            return [({}, "0.99")]
        if "sum by (entrypoint)" in expr:
            return [({"entrypoint": "api"}, "0.996" if "in_hours" in expr else "0.98")]
        if "count_over_time" in expr:
            return [(api, "57600" if "in_hours" in expr else "28800")]
        if "avg_over_time" in expr:
            return [(api, "0.996" if "in_hours" in expr else "0.98")]
        raise AssertionError(expr)

    def test_NFR_AVL_001_report_shows_both_bands_against_targets(self):
        text = rep.build_report("2026-11", self.fake_query, now=dt.datetime(2027, 1, 1, tzinfo=UTC),
                                start_h=6, end_h=22, step_seconds=30)
        self.assertIn("Availability report 2026-11", text)
        self.assertIn("| api (all endpoints) | 06:00–22:00 EAT | 99.600 % | 99.50 % | met |", text)
        self.assertIn("| api (all endpoints) | outside 06:00–22:00 EAT | 98.000 % | 99.00 % | MISSED |", text)
        self.assertIn("| api/finance | 06:00–22:00 EAT | 99.600 % | 99.50 % | met | 100.0 % |", text)
        self.assertIn("| api/finance | outside 06:00–22:00 EAT | 98.000 % | 99.00 % | MISSED | 100.0 % |", text)

    def test_NFR_AVL_001_report_without_probe_data_says_so(self):
        text = rep.build_report("2026-11", lambda e: [({}, "0.995")] if "target" in e else [],
                                now=dt.datetime(2027, 1, 1, tzinfo=UTC), start_h=6, end_h=22, step_seconds=30)
        self.assertIn("No probe data", text)


if __name__ == "__main__":
    unittest.main()
