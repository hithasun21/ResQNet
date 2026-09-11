"""
ml_severity.py
--------------
Loads the pre-trained RandomForest severity classifier and provides inference.

IMPORTANT LIMITATIONS (must be surfaced in API responses):
  - The model was trained on a synthetically generated dataset (DisasterScope).
  - Accuracy figures are measured on synthetic labels only.
  - Outputs are 'modelled estimates', not field-validated predictions.
  - Many environmental features are not available from SOS packets and are
    estimated from disaster type defaults. This is documented per prediction.

The model is loaded once at first call and cached in memory.
"""

import functools
import os
import logging
from typing import Dict, Any, Optional, List

import joblib
import numpy as np

logger = logging.getLogger(__name__)

_BUNDLE = None
_MODEL_PATH = os.path.join(
    os.path.dirname(__file__), "..", "models", "severity_model.joblib"
)

# Default environmental values per disaster type.
# These are conservative mid-range estimates used when real sensor data is absent.
# They are NOT claimed to be measured values.
_DISASTER_ENV_DEFAULTS: Dict[str, Dict] = {
    "FLOOD": {
        "temperature": 28.0,
        "humidity": 80,
        "wind_speed": 15,
        "air_quality_index": 100,
        "water_level": 3,
        "vegetation_cover": 50,
        "affected_area_type": "Flooded",
    },
    "FIRE": {
        "temperature": 38.0,
        "humidity": 30,
        "wind_speed": 25,
        "air_quality_index": 350,
        "water_level": 0,
        "vegetation_cover": 25,
        "affected_area_type": "Fire-Damaged",
    },
    "EARTHQUAKE": {
        "temperature": 25.0,
        "humidity": 50,
        "wind_speed": 5,
        "air_quality_index": 150,
        "water_level": 0,
        "vegetation_cover": 50,
        "affected_area_type": "Collapsed Structure",
    },
    "CYCLONE": {
        "temperature": 26.0,
        "humidity": 90,
        "wind_speed": 50,
        "air_quality_index": 200,
        "water_level": 2,
        "vegetation_cover": 25,
        "affected_area_type": "Flooded",
    },
    "LANDSLIDE": {
        "temperature": 22.0,
        "humidity": 80,
        "wind_speed": 10,
        "air_quality_index": 100,
        "water_level": 1,
        "vegetation_cover": 50,
        "affected_area_type": "Collapsed Structure",
    },
    # Default for generic SOS or unknown type
    "__DEFAULT__": {
        "temperature": 25.0,
        "humidity": 60,
        "wind_speed": 10,
        "air_quality_index": 150,
        "water_level": 0,
        "vegetation_cover": 50,
        "affected_area_type": "Unblocked",
    },
}

# Building damage and infrastructure maps from SOS priority.
# Corrected Phase 4 Step 1 semantics: Android LOW=1 < MEDIUM=2 < HIGH=3.
# HIGH sender assertion implies severe impact; LOW implies minor impact.
# Legacy/test value 0 and out-of-range values map to ("Minor", "Intact")
# and are NEVER promoted above an explicit LOW.
_PRIORITY_DAMAGE_MAP = {
    1: ("Minor",    "Intact"),
    2: ("Moderate", "Damaged"),
    3: ("Severe",   "Severely Damaged"),
}


def _load_bundle():
    global _BUNDLE
    if _BUNDLE is not None:
        return _BUNDLE
    path = os.path.abspath(_MODEL_PATH)
    if not os.path.exists(path):
        logger.warning(
            "severity_model.joblib not found at %s — ML severity prediction disabled.", path
        )
        return None
    try:
        _BUNDLE = joblib.load(path)
        logger.info("Severity model loaded from %s", path)
        return _BUNDLE
    except Exception as exc:
        logger.error("Failed to load severity model: %s", exc)
        return None


def sos_to_features(
    disaster_type: str,
    priority: int,
    voice_detected: bool,
    hop_count: int,
) -> Dict[str, Any]:
    """
    Map available SOS packet fields to DisasterScope feature space.

    Fields that cannot be measured from the Android device are set to
    disaster-type-appropriate defaults. This is documented in the returned
    dict under 'estimated_fields'.
    """
    dtype = (disaster_type or "SOS").upper()
    env = _DISASTER_ENV_DEFAULTS.get(dtype, _DISASTER_ENV_DEFAULTS["__DEFAULT__"]).copy()

    # Fields derived from SOS packet (not estimated)
    people_detected = 2 if voice_detected else 1
    heat_signatures = 1 if voice_detected else 0
    hazardous = 1 if dtype == "FIRE" else 0

    # Priority → damage/infrastructure (corrected LOW=1<MEDIUM=2<HIGH=3 scale).
    # Out-of-range/legacy values fall back to ("Minor", "Intact") — never
    # promoted above an explicit LOW sender assertion.
    try:
        p_int = int(priority)
    except (TypeError, ValueError):
        p_int = 1
    if p_int not in _PRIORITY_DAMAGE_MAP:
        clamp_priority = 1
    else:
        clamp_priority = p_int
    building_damage, infra_status = _PRIORITY_DAMAGE_MAP.get(
        clamp_priority, ("Minor", "Intact")
    )
    # Infrastructure more disrupted with high hop count (indicates tower outage)
    if hop_count >= 3 and infra_status == "Intact":
        infra_status = "Damaged"

    road_condition = "Blocked" if hop_count >= 3 else ("Obstructed" if hop_count >= 1 else "Intact")

    estimated_fields = [
        "temperature", "humidity", "wind_speed", "air_quality_index",
        "water_level", "vegetation_cover",
    ]

    return {
        # Environmental (estimated from disaster type)
        "temperature":          env["temperature"],
        "humidity":             env["humidity"],
        "wind_speed":           env["wind_speed"],
        "air_quality_index":    env["air_quality_index"],
        "water_level":          env["water_level"],
        "vegetation_cover":     env["vegetation_cover"],
        # Derived from SOS packet fields
        "building_damage_level":       building_damage,
        "road_condition":              road_condition,
        "infrastructure_status":       infra_status,
        "people_detected":             people_detected,
        "heat_signatures":             heat_signatures,
        "hazardous_material_detected": hazardous,
        "affected_area_type":          env["affected_area_type"],
        # Metadata
        "_estimated_fields": estimated_fields,
        "_sos_derived_fields": [
            "building_damage_level", "road_condition", "infrastructure_status",
            "people_detected", "heat_signatures", "hazardous_material_detected",
            "affected_area_type",
        ],
    }


@functools.lru_cache(maxsize=128)
def predict_severity(
    disaster_type: str = "SOS",
    priority: int = 2,
    voice_detected: bool = False,
    hop_count: int = 0,
) -> Dict[str, Any]:
    """
    Run the severity classifier on a SOS event and return predictions.

    Returns a dict with:
      - severity_level: Low / Medium / High
      - immediate_action_required: Yes / No
      - survivor_presence_likelihood: High / Low
      - confidence: probability of the predicted severity class
      - estimated_from_defaults: list of fields not measured on device
      - model_note: mandatory caveat string

    Returns a dict with 'available: False' if the model is not loaded.
    """
    bundle = _load_bundle()
    if bundle is None:
        return {
            "available": False,
            "model_note": "ML severity model not available. Rule-based context only.",
        }

    features = sos_to_features(disaster_type, priority, voice_detected, hop_count)
    estimated_fields = features.pop("_estimated_fields")
    sos_derived = features.pop("_sos_derived_fields")

    clf_sev     = bundle["clf_severity"]
    clf_act     = bundle["clf_action"]
    clf_sur     = bundle["clf_survivor"]
    le_sev      = bundle["le_severity"]
    le_act      = bundle["le_action"]
    le_sur      = bundle["le_survivor"]
    ord_encs    = bundle["ordinal_encoders"]
    feature_cols = bundle["feature_cols"]
    area_dummies = bundle["area_type_dummies"]

    try:
        # Build a single-row dataframe matching training feature space
        import pandas as pd

        row = {k: v for k, v in features.items() if not k.startswith("_")}

        # Ordinal encode
        for col, enc in ord_encs.items():
            row[col] = float(enc.transform([[row[col]]])[0][0])

        # One-hot encode affected_area_type
        area_val = row.pop("affected_area_type")
        for dummy_col in area_dummies:
            area_label = dummy_col.replace("affected_area_type_", "")
            row[dummy_col] = 1.0 if area_val == area_label else 0.0

        # Reorder to training column order
        X_row = np.array([[row.get(col, 0.0) for col in feature_cols]])

        # Predict
        pred_sev_idx  = clf_sev.predict(X_row)[0]
        pred_act_idx  = clf_act.predict(X_row)[0]
        pred_sur_idx  = clf_sur.predict(X_row)[0]

        severity_level = le_sev.inverse_transform([pred_sev_idx])[0]
        action_req     = le_act.inverse_transform([pred_act_idx])[0]
        survivor_like  = le_sur.inverse_transform([pred_sur_idx])[0]

        # Confidence — max class probability for severity
        sev_proba  = clf_sev.predict_proba(X_row)[0]
        confidence = float(round(float(np.max(sev_proba)), 3))

        return {
            "available": True,
            "severity_level":              severity_level,
            "immediate_action_required":   action_req,
            "survivor_presence_likelihood": survivor_like,
            "confidence":                  confidence,
            "estimated_from_defaults":     estimated_fields,
            "derived_from_sos":            sos_derived,
            "model_note": (
                "Modelled estimate from DisasterScope dataset (synthetic). "
                "Environmental fields marked 'estimated_from_defaults' were not "
                "measured on the device — they use disaster-type defaults."
            ),
        }

    except Exception as exc:
        logger.error("Severity prediction failed: %s", exc)
        return {
            "available": False,
            "model_note": f"Prediction error: {exc}",
        }
