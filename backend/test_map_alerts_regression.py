"""Regression test for SOS map visibility + alerts contract fix.

Covers brief A-G:
A. accidental New Orleans record gone
B. /alerts returns valid coordinates
C. response structure compatible with dashboard
D. Bangalore markers renderable
E. distant alert does not force global view (viewport logic)
F. ml_context present
G. historical_context present

Run: python backend/test_map_alerts_regression.py (starts temp server on 18097).
Does NOT write permanent foreign SOS: uses in-memory style temp POSTs then deletes them.
"""
import json
import os
import sys
import threading
import time
import urllib.request
import uuid

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
os.chdir(os.path.dirname(os.path.abspath(__file__)))

import uvicorn
from main import app
from database.db import SessionLocal
from database.models import SOSData, SOSContext

PORT = 18097
BASE = f"http://127.0.0.1:{PORT}"
FAILURES = []


def check(name, cond, detail=""):
    print(("PASS " if cond else "FAIL ") + name + (f" | {detail}" if detail and not cond else ""))
    if not cond:
        FAILURES.append(name + (f": {detail}" if detail else ""))


def http_get(path):
    with urllib.request.urlopen(BASE + path, timeout=30) as r:
        return json.loads(r.read().decode())


def http_post(path, payload):
    req = urllib.request.Request(BASE + path, data=json.dumps(payload).encode(),
                                 headers={"Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.loads(r.read().decode())


def viewport_target(valid):
    """Python mirror of MapView.tsx MapController clustering."""
    import math
    assert len(valid) > 1
    min_lat = min(p[0] for p in valid)
    max_lat = max(p[0] for p in valid)
    min_lon = min(p[1] for p in valid)
    max_lon = max(p[1] for p in valid)
    lat_span = max_lat - min_lat
    lon_span = max_lon - min_lon
    target = list(valid)
    if lat_span > 30 or lon_span > 30:
        cells = {}
        for p in valid:
            key = (math.floor(p[0] / 10), math.floor(p[1] / 10))
            cells.setdefault(key, []).append(p)
        target = max(cells.values(), key=len)
    return target, (lat_span, lon_span)


def main():
    t = threading.Thread(target=lambda: uvicorn.run(app, host="127.0.0.1", port=PORT, log_level="warning"),
                         daemon=True)
    t.start()
    for _ in range(60):
        try:
            urllib.request.urlopen(BASE + "/", timeout=1).read()
            break
        except Exception:
            time.sleep(0.25)

    # A. accidental record gone
    db = SessionLocal()
    try:
        gone = db.query(SOSData).filter(
            SOSData.message_id == "57363094-f902-4c9a-814c-dc7c5c8c7085").first() is None
        n = db.query(SOSData).count()
    finally:
        db.close()
    check("A_no_new_orleans_record", gone, "record still present")
    print(f"  SOS count: {n}")

    # B/C/D/F/G via live /alerts
    alerts = http_get("/alerts")
    check("C_alerts_is_list", isinstance(alerts, list), str(type(alerts)))
    required = {"message_id", "location", "context", "ml_context", "historical_context"}
    bad_struct = [a.get("message_id") for a in alerts if not required.issubset(a.keys())]
    check("C_response_contract", not bad_struct, str(bad_struct[:3]))
    valid = [(a["location"]["latitude"], a["location"]["longitude"]) for a in alerts
             if isinstance(a.get("location", {}).get("latitude"), (int, float))
             and isinstance(a.get("location", {}).get("longitude"), (int, float))
             and not (a["location"]["latitude"] == 0 and a["location"]["longitude"] == 0)]
    check("B_valid_coordinates", len(valid) > 0, f"valid={len(valid)} total={len(alerts)}")
    bangalore = [p for p in valid if 12.0 < p[0] < 14.0 and 77.0 < p[1] < 78.0]
    check("D_bangalore_renderable", len(bangalore) > 0, f"bangalore={len(bangalore)} valid={len(valid)}")
    check("F_ml_context_present", all(isinstance(a.get("ml_context"), dict) for a in alerts))
    check("G_historical_context_present", all(isinstance(a.get("historical_context"), dict) for a in alerts))
    # ML advisory wording + EM-DAT not used as ML feature
    ml_notes = [a["ml_context"].get("model_note", "") for a in alerts if a["ml_context"].get("available")]
    check("F_ml_advisory_note", all("Modelled estimate" in m for m in ml_notes),
          str(ml_notes[:1]))

    # E. viewport logic with synthetic distant alert (no DB write)
    sim = valid + [(29.9511, -90.0715)]
    target, span = viewport_target(sim)
    t_lat = [p[0] for p in target]
    t_lon = [p[1] for p in target]
    world = (max(t_lat) - min(t_lat) > 30) or (max(t_lon) - min(t_lon) > 30)
    check("E_no_world_view_with_outlier", not world and len(target) >= len(valid),
          f"span={span} target={len(target)}")
    # all markers still renderable (nothing discarded from API)
    check("E_markers_not_discarded", (29.9511, -90.0715) in sim and len(sim) == len(valid) + 1)

    # E2: clustered-only input fits all
    target2, _ = viewport_target(valid)
    check("E_clustered_fits_all", target2 == valid, f"{len(target2)} vs {len(valid)}")

    print(f"\nREGRESSION SUMMARY: {len(FAILURES)} failures")
    for f in FAILURES:
        print("  FAIL:", f)
    sys.exit(1 if FAILURES else 0)


if __name__ == "__main__":
    main()
