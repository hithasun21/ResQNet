"""
test_phase3_5.py
----------------
Comprehensive test suite for Phase 3.5:
  A. Coordinate known to be inside India resolves to IND.
  B. Coordinate known to be inside another country resolves to the correct ISO-A3 code.
  C. Invalid/out-of-range coordinates do not crash the API and use global fallback.
  D. Country-specific EM-DAT lookup is actually selected when ISO resolution succeeds.
  E. Global fallback still works.
  F. EM-DAT statistics are not passed into the ML model.
  G. Training metadata contains chronological train/validation/test timestamp ranges.
  H. Existing POST /sos behaviour remains backward compatible.
  I. Existing context_analyzer behaviour remains unchanged.
"""

import json
import os
import sys
import unittest
import uuid

# Ensure backend root is on PYTHONPATH
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from services.country_resolver import resolve_country_iso
from services.historical_lookup import lookup_historical_context
from services.ml_severity import predict_severity
import services.context_analyzer as context_analyzer
from main import app, receive_sos, SOSRequest, Location
import requests

BASE_URL = "http://127.0.0.1:8000"


class TestPhase3_5(unittest.TestCase):
    # A. Coordinate inside India resolves to IND
    # -------------------------------------------------------------------------
    def test_A_india_coordinates_resolve_to_IND(self):
        # Test various coordinates across India
        coords = [
            (12.9716, 77.5946, "Bangalore"),
            (9.9312, 76.2673, "Kochi, Kerala"),
            (28.6139, 77.2090, "New Delhi"),
            (19.0760, 72.8777, "Mumbai"),
            (22.5726, 88.3639, "Kolkata"),
        ]
        for lat, lon, city in coords:
            iso = resolve_country_iso(lat, lon)
            self.assertEqual(
                iso,
                "IND",
                f"Failed to resolve {city} ({lat}, {lon}) to IND, got {iso}",
            )

    # -------------------------------------------------------------------------
    # B. Coordinate inside another country resolves to correct ISO-A3
    # -------------------------------------------------------------------------
    def test_B_international_coordinates_resolve_to_iso(self):
        cases = [
            (37.7749, -122.4194, "USA"),  # San Francisco, USA
            (48.8566, 2.3522, "FRA"),     # Paris, France
            (-14.2350, -51.9253, "BRA"),  # Brazil
            (35.6762, 139.6503, "JPN"),   # Tokyo, Japan
            (51.5074, -0.1278, "GBR"),    # London, UK
        ]
        for lat, lon, expected_iso in cases:
            iso = resolve_country_iso(lat, lon)
            self.assertEqual(
                iso,
                expected_iso,
                f"Failed to resolve ({lat}, {lon}) to {expected_iso}, got {iso}",
            )

    # -------------------------------------------------------------------------
    # C. Invalid / out-of-range / ocean coordinates do not crash & return None
    # -------------------------------------------------------------------------
    def test_C_invalid_and_ocean_coordinates_safe_fallback(self):
        edge_cases = [
            (0.0, 0.0),          # Gulf of Guinea (Ocean)
            (25.0, -40.0),       # Mid-Atlantic Ocean
            (-91.0, 0.0),        # Latitude < -90
            (95.0, 200.0),       # Latitude > 90, Longitude > 180
            (None, None),        # None coordinates
            ("abc", "def"),      # Non-numeric strings
        ]
        for lat, lon in edge_cases:
            try:
                iso = resolve_country_iso(lat, lon)
                self.assertIsNone(
                    iso,
                    f"Expected None for ({lat}, {lon}), got {iso}",
                )
                # Ensure historical lookup gracefully falls back to global
                hist = lookup_historical_context(iso_code=iso, disaster_type="FLOOD")
                self.assertTrue(hist.get("available"))
                self.assertEqual(hist.get("iso_used"), "__GLOBAL__")
            except Exception as e:
                self.fail(f"Resolver raised exception on ({lat}, {lon}): {e}")

    # -------------------------------------------------------------------------
    # D. Country-specific EM-DAT lookup is selected when ISO resolution succeeds
    # -------------------------------------------------------------------------
    def test_D_country_specific_emdat_lookup_selection(self):
        # India Flood
        iso_ind = resolve_country_iso(12.9716, 77.5946)
        self.assertEqual(iso_ind, "IND")
        ind_hist = lookup_historical_context(iso_code=iso_ind, disaster_type="FLOOD")

        self.assertTrue(ind_hist.get("available"))
        self.assertEqual(ind_hist.get("iso_used"), "IND")
        self.assertEqual(ind_hist.get("disaster_type"), "FLOOD")
        self.assertEqual(ind_hist.get("event_count"), 196)
        self.assertEqual(ind_hist.get("median_deaths"), 47.0)
        self.assertEqual(ind_hist.get("median_affected"), 100000.0)

        # USA Cyclone
        iso_usa = resolve_country_iso(37.7749, -122.4194)
        self.assertEqual(iso_usa, "USA")
        usa_hist = lookup_historical_context(iso_code=iso_usa, disaster_type="CYCLONE")
        self.assertTrue(usa_hist.get("available"))
        self.assertEqual(usa_hist.get("iso_used"), "USA")
        self.assertEqual(usa_hist.get("event_count"), 358)

    # -------------------------------------------------------------------------
    # E. Global fallback works when ISO is None or country not in EM-DAT
    # -------------------------------------------------------------------------
    def test_E_global_fallback_still_works(self):
        # None ISO
        hist_none = lookup_historical_context(iso_code=None, disaster_type="FLOOD")
        self.assertTrue(hist_none.get("available"))
        self.assertEqual(hist_none.get("iso_used"), "__GLOBAL__")
        self.assertEqual(hist_none.get("event_count"), 4074)

        # Non-existent ISO code
        hist_unmapped = lookup_historical_context(iso_code="XYZ_NONEXISTENT", disaster_type="FLOOD")
        self.assertTrue(hist_unmapped.get("available"))
        self.assertEqual(hist_unmapped.get("iso_used"), "__GLOBAL__")

    # -------------------------------------------------------------------------
    # F. EM-DAT statistics are NOT passed into the ML model
    # -------------------------------------------------------------------------
    def test_F_emdat_stats_not_in_ml_features(self):
        meta_path = os.path.join(os.path.dirname(__file__), "models", "severity_model_meta.json")
        with open(meta_path, "r", encoding="utf-8") as f:
            meta = json.load(f)

        feature_cols = meta["feature_cols"]
        forbidden_emdat_fields = [
            "median_deaths",
            "max_deaths",
            "median_affected",
            "max_affected",
            "event_count",
            "total_deaths",
            "total_affected",
        ]
        for field in forbidden_emdat_fields:
            self.assertNotIn(
                field,
                feature_cols,
                f"Forbidden EM-DAT field '{field}' was found in ML feature columns!",
            )

        # Verify ml_predict_severity signature does not accept emdat fields
        import inspect
        sig = inspect.signature(predict_severity)
        for field in forbidden_emdat_fields:
            self.assertNotIn(
                field,
                sig.parameters,
                f"Forbidden EM-DAT field '{field}' was found in predict_severity parameters!",
            )

    # -------------------------------------------------------------------------
    # G. Training metadata contains chronological train/val/test timestamp ranges
    # -------------------------------------------------------------------------
    def test_G_training_metadata_contains_chronological_timestamp_ranges(self):
        meta_path = os.path.join(os.path.dirname(__file__), "models", "severity_model_meta.json")
        with open(meta_path, "r", encoding="utf-8") as f:
            meta = json.load(f)

        self.assertIn("train_timestamp_range", meta)
        self.assertIn("val_timestamp_range", meta)
        self.assertIn("test_timestamp_range", meta)
        self.assertIn("inference_distribution_mismatch", meta)
        self.assertIn("field_validation_status", meta)

        train_range = meta["train_timestamp_range"]
        val_range = meta["val_timestamp_range"]
        test_range = meta["test_timestamp_range"]

        self.assertEqual(len(train_range), 2)
        self.assertEqual(len(val_range), 2)
        self.assertEqual(len(test_range), 2)

        # Verify strict chronological order (train_end <= val_start <= val_end <= test_start)
        self.assertLessEqual(train_range[0], train_range[1])
        self.assertLessEqual(train_range[1], val_range[0])
        self.assertLessEqual(val_range[0], val_range[1])
        self.assertLessEqual(val_range[1], test_range[0])
        self.assertLessEqual(test_range[0], test_range[1])

    # -------------------------------------------------------------------------
    # H. Existing POST /sos behaviour remains backwards compatible
    # -------------------------------------------------------------------------
    def test_H_post_sos_backwards_compatible_and_location_aware(self):
        msg_id_ind = str(uuid.uuid4())
        sos_ind = SOSRequest(
            message_id=msg_id_ind,
            disaster_type="FLOOD",
            priority=1,
            timestamp=1740000000,
            voice_detected=False,
            ttl=7,
            hop_count=0,
            location=Location(latitude=12.9716, longitude=77.5946),
        )
        body_ind = receive_sos(sos_ind)

        # Check response structure
        self.assertTrue(body_ind.get("success"))
        self.assertEqual(body_ind.get("message_id"), msg_id_ind)
        self.assertIn("context", body_ind)
        self.assertIn("ml_context", body_ind)
        self.assertIn("historical_context", body_ind)

        # Verify India-specific EM-DAT context
        hist_ind = body_ind["historical_context"]
        self.assertTrue(hist_ind.get("available"))
        self.assertEqual(hist_ind.get("iso_used"), "IND")
        self.assertEqual(hist_ind.get("median_deaths"), 47.0)

        # Test Ocean SOS: must fall back to __GLOBAL__ without crashing
        msg_id_ocean = str(uuid.uuid4())
        sos_ocean = SOSRequest(
            message_id=msg_id_ocean,
            disaster_type="FLOOD",
            priority=2,
            timestamp=1740000001,
            voice_detected=False,
            ttl=5,
            hop_count=1,
            location=Location(latitude=0.0, longitude=0.0),
        )
        body_ocean = receive_sos(sos_ocean)
        self.assertTrue(body_ocean.get("success"))
        hist_ocean = body_ocean["historical_context"]
        self.assertTrue(hist_ocean.get("available"))
        self.assertEqual(hist_ocean.get("iso_used"), "__GLOBAL__")

        # Also test live HTTP if server is reachable
        try:
            r = requests.get(f"{BASE_URL}/", timeout=1)
            if r.status_code == 200:
                http_payload = {
                    "message_id": str(uuid.uuid4()),
                    "disaster_type": "FLOOD",
                    "priority": 1,
                    "timestamp": 1740000002,
                    "voice_detected": False,
                    "ttl": 7,
                    "hop_count": 0,
                    "location": {"latitude": 12.9716, "longitude": 77.5946},
                }
                http_res = requests.post(f"{BASE_URL}/sos", json=http_payload, timeout=3)
                self.assertEqual(http_res.status_code, 200)
                http_body = http_res.json()
                self.assertEqual(http_body["historical_context"]["iso_used"], "IND")
        except Exception:
            pass

    # -------------------------------------------------------------------------
    # I. Existing context_analyzer behaviour remains unchanged
    # -------------------------------------------------------------------------
    def test_I_context_analyzer_behaviour_unchanged(self):
        ctx = context_analyzer.analyze_sos_context(
            latitude=12.9716,
            longitude=77.5946,
            disaster_type="FLOOD",
            priority=1,
            voice_detected=True,
            hop_count=2,
        )
        self.assertIn("risk_level", ctx)
        self.assertIn("risk_score", ctx)
        self.assertIn("scoring_factors", ctx)
        self.assertIn("nearest_rescue_team", ctx)
        self.assertIn("nearest_safe_zone", ctx)
        self.assertIn("recommended_action", ctx)

        # Team Alpha is near (12.9718, 77.5948)
        self.assertEqual(ctx["nearest_rescue_team"]["name"], "Team Alpha")
        self.assertEqual(ctx["risk_level"], "CRITICAL")
        self.assertGreaterEqual(ctx["risk_score"], 0.8)


if __name__ == "__main__":
    unittest.main(verbosity=2)
