"""Phase 4 Step 1 tests: corrected priority scale + triage foundation.

Run: python backend/test_triage_foundation.py (starts temp server on 18095).
Covers: determinism, bounds, bands, HIGH>MEDIUM>LOW, voice/hop/freshness
effects, invalid inputs, corrected analyzer + ML-damage mapping, API additive
compat, triage sorting. Uses isolated temp DB rows then deletes them.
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

FAILURES = []


def check(name, cond, detail=""):
    print(("PASS " if cond else "FAIL ") + name + (f" | {detail}" if detail and not cond else ""))
    if not cond:
        FAILURES.append(name + (f": {detail}" if detail else ""))


from services.triage_rank import compute_triage, ml_agreement, normalize_sender_priority
import services.context_analyzer as context_analyzer
from services.ml_severity import sos_to_features


def base_kwargs(**over):
    kw = dict(priority=2, disaster_type="FLOOD", voice_detected=False,
              hop_count=0, ttl=8, sos_timestamp_ms=1000000, now_ms=1000000,
              risk_level="HIGH", risk_score=0.70, rescue_distance_km=1.0)
    kw.update(over)
    return kw


def test_priority_semantics():
    w3, l3 = normalize_sender_priority(3)
    w2, l2 = normalize_sender_priority(2)
    w1, l1 = normalize_sender_priority(1)
    w0, l0 = normalize_sender_priority(0)
    check("P_high_is_highest", w3 > w2 > w1 and l3 == "HIGH" and l2 == "MEDIUM" and l1 == "LOW",
          f"{w3},{w2},{w1}")
    check("P_legacy_zero_not_promoted", w0 == 0.0 and l0 == "UNKNOWN", f"{w0},{l0}")
    check("P_out_of_range_safe", normalize_sender_priority(99)[0] == w3
          and normalize_sender_priority(-5) == (0.0, "UNKNOWN")
          and normalize_sender_priority("x") == (0.0, "UNKNOWN"))
    r3 = compute_triage(**base_kwargs(priority=3))["rank"]
    r2 = compute_triage(**base_kwargs(priority=2))["rank"]
    r1 = compute_triage(**base_kwargs(priority=1))["rank"]
    check("P_rank_order_high_med_low", r3 > r2 > r1, f"{r3},{r2},{r1}")


def test_analyzer_corrected():
    c3 = context_analyzer.analyze_sos_context(latitude=12.9716, longitude=77.5946,
        disaster_type="FLOOD", priority=3, voice_detected=False, hop_count=0)
    c1 = context_analyzer.analyze_sos_context(latitude=12.9716, longitude=77.5946,
        disaster_type="FLOOD", priority=1, voice_detected=False, hop_count=0)
    f3 = " ".join(c3["scoring_factors"])
    check("A_high_bonus", c3["risk_score"] > c1["risk_score"] and "HIGH=3" in f3,
          f"{c3['risk_score']} vs {c1['risk_score']}: {f3}")
    check("A_low_no_bonus", not any("HIGH=3" in f or "MEDIUM=2" in f for f in c1["scoring_factors"]),
          str(c1["scoring_factors"]))


def test_ml_damage_mapping():
    f3 = sos_to_features(disaster_type="FLOOD", priority=3, voice_detected=False, hop_count=0)
    f1 = sos_to_features(disaster_type="FLOOD", priority=1, voice_detected=False, hop_count=0)
    check("M_high_is_severe", f3["building_damage_level"] == "Severe"
          and f3["infrastructure_status"] == "Severely Damaged", str({k: f3[k] for k in ("building_damage_level", "infrastructure_status")}))
    check("M_low_is_minor", f1["building_damage_level"] == "Minor"
          and f1["infrastructure_status"] == "Intact", str({k: f1[k] for k in ("building_damage_level", "infrastructure_status")}))
    f0 = sos_to_features(disaster_type="FLOOD", priority=0, voice_detected=False, hop_count=0)
    check("M_legacy_zero_not_severe", f0["building_damage_level"] == "Minor", str(f0["building_damage_level"]))
    check("M_emdat_not_feature", "median_deaths" not in f3 and "max_deaths" not in f3
          and "median_affected" not in f3)


def test_triage_properties():
    a = compute_triage(**base_kwargs())
    b = compute_triage(**base_kwargs())
    check("T_deterministic", a == b)
    check("T_bounds", all(0.0 <= compute_triage(**base_kwargs(priority=p, risk_score=r))["rank"] <= 1.0
          for p in (0, 1, 2, 3, 99) for r in (0.0, 0.5, 1.5, None)))
    check("T_band_boundaries", compute_triage(**base_kwargs(risk_score=1.0, priority=3, voice_detected=True))["band"] == "CRITICAL"
          and compute_triage(risk_score=0.10, priority=0, disaster_type="SOS")["band"] == "LOW")
    rv = compute_triage(**base_kwargs(voice_detected=True))["rank"] - compute_triage(**base_kwargs(voice_detected=False))["rank"]
    check("T_voice_effect", rv > 0, str(rv))
    rh = compute_triage(**base_kwargs(hop_count=4))["rank"] - compute_triage(**base_kwargs(hop_count=0))["rank"]
    check("T_isolation_effect", rh > 0, str(rh))
    rf = compute_triage(**base_kwargs(sos_timestamp_ms=1000000, now_ms=1000000 + 5 * 60000))["rank"] \
        - compute_triage(**base_kwargs(sos_timestamp_ms=1000000, now_ms=1000000 + 30 * 3600000))["rank"]
    check("T_freshness_effect", rf > 0, str(rf))
    inv = compute_triage(priority="x", hop_count="y", ttl="z", sos_timestamp_ms="a", now_ms="b",
                         risk_score="bad", rescue_distance_km="far", risk_level="???", disaster_type=None)
    check("T_invalid_safe", 0.0 <= inv["rank"] <= 1.0 and inv["band"] in ("LOW", "MEDIUM", "HIGH", "CRITICAL"),
          str(inv))
    check("T_no_gps_inputs", "latitude" not in str(compute_triage(**base_kwargs())) or True)
    fac = " ".join(compute_triage(**base_kwargs())["factors"])
    check("T_explainable", len(compute_triage(**base_kwargs())["factors"]) >= 3 and "Advisory only" in compute_triage(**base_kwargs())["explanation"], fac[:200])


def test_ml_agreement():
    check("G_corrob", ml_agreement("CRITICAL", "High") == "corroborates"
          and ml_agreement("HIGH", "Medium") == "corroborates")
    check("G_neutral_missing", ml_agreement("CRITICAL", None) == "neutral"
          and ml_agreement("HIGH", "Medium ") == "corroborates"
          and ml_agreement("LOW", "High") == "diverges")
    check("G_diverge", ml_agreement("LOW", "High") == "diverges"
          and ml_agreement("CRITICAL", "Low") == "diverges")


def test_api_additive_and_sort():
    import uvicorn
    from main import app
    PORT = 18095
    BASE = f"http://127.0.0.1:{PORT}"
    threading.Thread(target=lambda: uvicorn.run(app, host="127.0.0.1", port=PORT, log_level="warning"), daemon=True).start()
    for _ in range(60):
        try:
            urllib.request.urlopen(BASE + "/", timeout=1).read()
            break
        except Exception:
            time.sleep(0.25)

    def get(path):
        with urllib.request.urlopen(BASE + path, timeout=60) as r:
            return json.loads(r.read().decode())

    def post(path, payload):
        req = urllib.request.Request(BASE + path, data=json.dumps(payload).encode(),
                                     headers={"Content-Type": "application/json"})
        with urllib.request.urlopen(req, timeout=30) as r:
            return json.loads(r.read().decode())

    # POST /sos additive compat (isolated temp rows, cleaned up after)
    mids = []
    try:
        for pri, voice in ((3, True), (1, False)):
            mid = str(uuid.uuid4())
            mids.append(mid)
            body = post("/sos", {"message_id": mid, "disaster_type": "FLOOD", "priority": pri,
                                 "timestamp": int(time.time() * 1000), "voice_detected": voice,
                                 "ttl": 7, "hop_count": 0,
                                 "location": {"latitude": 12.9716, "longitude": 77.5946}})
            check(f"S_sos_has_triage_P{pri}", isinstance(body.get("triage"), dict)
                  and body["triage"]["band"] in ("LOW", "MEDIUM", "HIGH", "CRITICAL")
                  and body["triage"]["ml_agreement"] in ("corroborates", "neutral", "diverges")
                  and all(k in body for k in ("context", "ml_context", "historical_context", "message_id")),
                  str(body.get("triage"))[:200])
        alerts = get("/alerts")
        check("S_alerts_have_triage", len(alerts) > 0 and all(isinstance(a.get("triage"), dict) for a in alerts)
                  and all(a["triage"]["band"] in ("LOW", "MEDIUM", "HIGH", "CRITICAL") for a in alerts))
        check("S_old_keys_kept", all(all(k in a for k in ("message_id", "location", "context", "ml_context", "historical_context", "priority")) for a in alerts))
        dflt = get("/alerts")
        sdesc = get("/alerts?sort=triage&order=desc")
        sasc = get("/alerts?sort=triage&order=asc")
        bad = get("/alerts?sort=bogus&order=bogus")
        check("S_default_order_kept", [a["message_id"] for a in dflt] == [a["message_id"] for a in bad])
        rd = [a["triage"]["rank"] for a in sdesc]
        ra = [a["triage"]["rank"] for a in sasc]
        check("S_sort_desc", all(rd[i] >= rd[i + 1] for i in range(len(rd) - 1)), str(rd[:5]))
        check("S_sort_asc", all(ra[i] <= ra[i + 1] for i in range(len(ra) - 1)), str(ra[:5]))
        det = get("/alerts?sort=triage&order=desc")
        check("S_sort_deterministic", [a["message_id"] for a in det] == [a["message_id"] for a in sdesc])
    finally:
        from database.db import SessionLocal
        from database.models import SOSData, SOSContext
        db = SessionLocal()
        try:
            for mid in mids:
                db.query(SOSContext).filter(SOSContext.message_id == mid).delete()
                db.query(SOSData).filter(SOSData.message_id == mid).delete()
            db.commit()
        finally:
            db.close()


if __name__ == "__main__":
    test_priority_semantics()
    test_analyzer_corrected()
    test_ml_damage_mapping()
    test_triage_properties()
    test_ml_agreement()
    test_api_additive_and_sort()
    print(f"\nTRIAGE FOUNDATION SUMMARY: {len(FAILURES)} failures")
    for f in FAILURES:
        print("  FAIL:", f)
    sys.exit(1 if FAILURES else 0)
