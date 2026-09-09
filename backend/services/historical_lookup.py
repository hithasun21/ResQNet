"""
historical_lookup.py
--------------------
Provides historical disaster severity context from the pre-built EM-DAT lookup table.
The lookup table is built offline by scripts/build_emdat_lookup.py.

These statistics are POST-EVENT reference figures. They are displayed as context
information ONLY — they are NOT used as ML input features.
"""

import json
import os
from typing import Optional, Dict, Any

_LOOKUP: Optional[Dict] = None
_LOOKUP_PATH = os.path.join(os.path.dirname(__file__), "..", "models", "emdat_lookup.json")


def _load_lookup() -> Dict:
    global _LOOKUP
    if _LOOKUP is not None:
        return _LOOKUP
    path = os.path.abspath(_LOOKUP_PATH)
    if not os.path.exists(path):
        return {}
    with open(path, "r", encoding="utf-8") as f:
        data = json.load(f)
    _LOOKUP = data.get("lookup", {})
    return _LOOKUP


# EM-DAT disaster type → ResQNet vocabulary mapping (same as build script)
_EMDAT_TYPE_MAP = {
    "FLOOD":        "FLOOD",
    "CYCLONE":      "CYCLONE",
    "STORM":        "CYCLONE",
    "EARTHQUAKE":   "EARTHQUAKE",
    "FIRE":         "FIRE",
    "LANDSLIDE":    "LANDSLIDE",
    "SOS":          None,          # Generic SOS — no specific EM-DAT category
    "VOLCANIC":     "VOLCANIC",
    "EXTREME_HEAT": "EXTREME_HEAT",
    "DROUGHT":      "DROUGHT",
}


def lookup_historical_context(
    iso_code: Optional[str],
    disaster_type: str,
) -> Dict[str, Any]:
    """
    Return historical impact statistics for (country, disaster_type) from EM-DAT.

    Falls back to global aggregate if no country-specific data exists.
    Returns an empty dict if the lookup table is unavailable.

    Args:
        iso_code:      ISO 3166-1 alpha-3 country code (e.g. "IND"), or None.
        disaster_type: ResQNet disaster type string (e.g. "FLOOD").

    Returns:
        Dict with keys: event_count, median_deaths, max_deaths,
                        median_affected, max_affected, year_min, year_max,
                        source_note. All numeric values may be None if not
                        present in the historical record.
    """
    lookup = _load_lookup()
    if not lookup:
        return {
            "available": False,
            "source_note": "EM-DAT lookup table not available.",
        }

    emdat_type = _EMDAT_TYPE_MAP.get((disaster_type or "SOS").upper())
    if emdat_type is None:
        return {
            "available": False,
            "source_note": "No EM-DAT category mapped to this disaster type.",
        }

    # Try country-specific first
    record = None
    if iso_code:
        country_key = f"{iso_code.upper()}|{emdat_type}"
        record = lookup.get(country_key)

    # Fall back to global aggregate
    if record is None:
        global_key = f"__GLOBAL__|{emdat_type}"
        record = lookup.get(global_key)

    if record is None:
        return {
            "available": False,
            "source_note": f"No EM-DAT data for disaster type {emdat_type}.",
        }

    return {
        "available": True,
        "iso_used": record["iso"],
        "disaster_type": emdat_type,
        "event_count": record.get("event_count"),
        "median_deaths": record.get("median_deaths"),
        "max_deaths": record.get("max_deaths"),
        "median_affected": record.get("median_affected"),
        "max_affected": record.get("max_affected"),
        "year_range": f"{record.get('year_min', '?')}–{record.get('year_max', '?')}",
        "source_note": (
            "Historical reference from EM-DAT (2000-2024). "
            "Post-event statistics — not real-time measurements."
        ),
    }
