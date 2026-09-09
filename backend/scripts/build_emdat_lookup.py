# -*- coding: utf-8 -*-
"""
build_emdat_lookup.py
Offline script. Reads raw EM-DAT CSV, filters/aggregates, writes emdat_lookup.json.
Run from project root: python backend/scripts/build_emdat_lookup.py
"""

import json, math, os, sys
import numpy as np
import pandas as pd

SCRIPT_DIR   = os.path.dirname(os.path.abspath(__file__))
PROJECT_ROOT = os.path.abspath(os.path.join(SCRIPT_DIR, "..", ".."))
RAW_CSV      = os.path.join(PROJECT_ROOT, "data", "raw", "emdat", "public_emdat_project.csv")
OUT_JSON     = os.path.abspath(os.path.join(SCRIPT_DIR, "..", "models", "emdat_lookup.json"))

DISASTER_TYPE_MAP = {
    "Flood":                       "FLOOD",
    "Storm":                       "CYCLONE",
    "Earthquake":                  "EARTHQUAKE",
    "Wildfire":                    "FIRE",
    "Mass movement (wet)":         "LANDSLIDE",
    "Mass movement (dry)":         "LANDSLIDE",
    "Glacial lake outburst flood": "FLOOD",
    "Volcanic activity":           "VOLCANIC",
    "Extreme temperature":         "EXTREME_HEAT",
    "Drought":                     "DROUGHT",
}

RELEVANT_SUBGROUPS = {"Hydrological", "Meteorological", "Geophysical", "Climatological"}

print(f"Reading: {RAW_CSV}")
if not os.path.exists(RAW_CSV):
    print(f"ERROR: File not found: {RAW_CSV}")
    sys.exit(1)

df = pd.read_csv(RAW_CSV, encoding="latin-1", low_memory=False)
print(f"  Raw rows: {len(df)}")

df = df[df["Disaster Subgroup"].isin(RELEVANT_SUBGROUPS)].copy()
print(f"  After natural disaster filter: {len(df)} rows")

df["resqnet_type"] = df["Disaster Type"].map(DISASTER_TYPE_MAP)
df = df[df["resqnet_type"].notna()].copy()
print(f"  After type mapping: {len(df)} rows")

df["ISO"] = df["ISO"].fillna("UNK")
for col in ["Total Deaths", "Total Affected"]:
    df[col] = pd.to_numeric(df[col], errors="coerce")

def safe_median(s):
    v = s.dropna()
    return float(round(v.median(), 1)) if len(v) else None

def safe_max(s):
    v = s.dropna()
    return float(v.max()) if len(v) else None

lookup = {}
# Per-country aggregation
for (iso, dtype), g in df.groupby(["ISO", "resqnet_type"]):
    key = f"{iso}|{dtype}"
    lookup[key] = {
        "iso": iso, "disaster_type": dtype,
        "event_count": int(len(g)),
        "median_deaths": safe_median(g["Total Deaths"]),
        "max_deaths": safe_max(g["Total Deaths"]),
        "median_affected": safe_median(g["Total Affected"]),
        "max_affected": safe_max(g["Total Affected"]),
        "year_min": int(g["Start Year"].min()),
        "year_max": int(g["Start Year"].max()),
    }

# Global fallback
for dtype, g in df.groupby("resqnet_type"):
    key = f"__GLOBAL__|{dtype}"
    lookup[key] = {
        "iso": "__GLOBAL__", "disaster_type": dtype,
        "event_count": int(len(g)),
        "median_deaths": safe_median(g["Total Deaths"]),
        "max_deaths": safe_max(g["Total Deaths"]),
        "median_affected": safe_median(g["Total Affected"]),
        "max_affected": safe_max(g["Total Affected"]),
        "year_min": int(g["Start Year"].min()),
        "year_max": int(g["Start Year"].max()),
    }

print(f"  Total lookup keys: {len(lookup)}")

os.makedirs(os.path.dirname(OUT_JSON), exist_ok=True)
with open(OUT_JSON, "w", encoding="utf-8") as f:
    json.dump({
        "metadata": {
            "source": "EM-DAT public dataset (JSeebs/Kaggle)",
            "raw_file": "public_emdat_project.csv",
            "total_events_used": len(df),
            "unique_lookup_keys": len(lookup),
            "disaster_types_covered": sorted(df["resqnet_type"].unique().tolist()),
            "note": (
                "Median/max deaths and affected are post-event historical statistics. "
                "Used as reference context only — NOT as ML input features. "
                "Missing values preserved as null."
            ),
        },
        "lookup": lookup,
    }, f, indent=2)

print(f"Wrote: {OUT_JSON}")
print("Done.")
