import threading
import time
import uuid
import requests
import uvicorn
from main import app

def run_server():
    uvicorn.run(app, host="127.0.0.1", port=8888, log_level="warning")

def run_tests():
    server_thread = threading.Thread(target=run_server, daemon=True)
    server_thread.start()
    
    # Wait for server to be up
    base_url = "http://127.0.0.1:8888"
    for _ in range(30):
        try:
            r = requests.get(f"{base_url}/alerts")
            if r.status_code == 200:
                break
        except Exception:
            time.sleep(0.2)
    else:
        print("FAIL: Server did not start in time")
        return False

    print("SUCCESS: Server started and responsive\n")
    
    # -------------------------------------------------------------
    # TEST 1: Standard SOS with Context Analysis
    # -------------------------------------------------------------
    msg_id_flood = str(uuid.uuid4())
    print(f"--- TEST 1: Flood SOS (No Voice) [{msg_id_flood[:8]}] ---")
    flood_payload = {
        "message_id": msg_id_flood,
        "disaster_type": "FLOOD",
        "priority": 1,
        "timestamp": int(time.time() * 1000),
        "voice_detected": False,
        "ttl": 8,
        "hop_count": 0,
        "location": {
            "latitude": 12.9716,
            "longitude": 77.5946
        }
    }
    r = requests.post(f"{base_url}/sos", json=flood_payload)
    print(f"POST /sos -> {r.status_code}: {r.json()}")
    assert r.status_code == 200
    sos_res = r.json()
    assert sos_res.get("success") is True
    assert "context" in sos_res, "Expected 'context' in /sos response"
    ctx = sos_res["context"]
    assert "risk_level" in ctx
    assert "nearest_rescue_team" in ctx
    assert "recommended_action" in ctx
    print(f"  -> Risk: {ctx['risk_level']} (Score: {ctx['risk_score']})")
    print(f"  -> Nearest Team: {ctx['nearest_rescue_team']['name']} ({ctx['nearest_rescue_team']['distance_km']} km, ETA ~{ctx['nearest_rescue_team']['eta_minutes']} min)")
    print(f"  -> Action: {ctx['recommended_action']}\n")

    # -------------------------------------------------------------
    # TEST 2: High Severity SOS with Acoustic Voice Distress
    # -------------------------------------------------------------
    msg_id_voice = str(uuid.uuid4())
    print(f"--- TEST 2: Fire SOS + Acoustic Voice Distress [{msg_id_voice[:8]}] ---")
    voice_payload = {
        "message_id": msg_id_voice,
        "disaster_type": "FIRE",
        "priority": 1,
        "timestamp": int(time.time() * 1000),
        "voice_detected": True,
        "ttl": 7,
        "hop_count": 2,
        "location": {
            "latitude": 13.0010,
            "longitude": 77.6000
        }
    }
    r = requests.post(f"{base_url}/sos", json=voice_payload)
    print(f"POST /sos (Voice Distress) -> {r.status_code}")
    assert r.status_code == 200
    voice_ctx = r.json().get("context")
    print(f"  -> Risk Level: {voice_ctx['risk_level']} (Score: {voice_ctx['risk_score']})")
    print(f"  -> Nearest Team: {voice_ctx['nearest_rescue_team']['name']} ({voice_ctx['nearest_rescue_team']['distance_km']} km)")
    print(f"  -> Action: {voice_ctx['recommended_action']}")
    print(f"  -> Scoring Factors: {voice_ctx['scoring_factors']}")
    assert voice_ctx["risk_level"] == "CRITICAL", "Voice distress on fire priority 1 must escalate to CRITICAL"
    assert "URGENT" in voice_ctx["recommended_action"], "Voice distress must trigger URGENT action warning"
    assert any("voice distress" in f.lower() for f in voice_ctx["scoring_factors"]), "Voice factor must be listed"
    print()

    # -------------------------------------------------------------
    # TEST 3: Dedicated Alert Context Endpoint
    # -------------------------------------------------------------
    print(f"--- TEST 3: GET /alerts/{msg_id_voice}/context ---")
    r = requests.get(f"{base_url}/alerts/{msg_id_voice}/context")
    print(f"GET /alerts/{{id}}/context -> {r.status_code}: {r.json()}")
    assert r.status_code == 200
    detail_ctx = r.json()
    assert detail_ctx["message_id"] == msg_id_voice
    assert detail_ctx["risk_level"] == "CRITICAL"
    assert "nearest_safe_zone" in detail_ctx
    print(f"  -> Nearest Safe Zone: {detail_ctx['nearest_safe_zone']['name']} ({detail_ctx['nearest_safe_zone']['distance_km']} km)\n")

    # -------------------------------------------------------------
    # TEST 4: GET /alerts Includes Explainable Context
    # -------------------------------------------------------------
    print("--- TEST 4: Verify /alerts Includes Context Objects ---")
    r = requests.get(f"{base_url}/alerts")
    assert r.status_code == 200
    alerts = r.json()
    matching_flood = [a for a in alerts if a.get("message_id") == msg_id_flood]
    assert len(matching_flood) == 1
    assert "context" in matching_flood[0]
    assert matching_flood[0]["context"]["risk_level"] in ["CRITICAL", "HIGH", "MEDIUM"]
    print(f"Verified /alerts contains {len(alerts)} total alerts with embedded context\n")

    # -------------------------------------------------------------
    # TEST 5: Android Disaster Context Endpoint with Real Proximity
    # -------------------------------------------------------------
    print("--- TEST 5: POST /disaster/context (Android Client Interface) ---")
    r = requests.post(f"{base_url}/disaster/context", json={
        "latitude": 12.9716,
        "longitude": 77.5946,
        "device_id": "android-sensor-device-01"
    })
    print(f"POST /disaster/context -> {r.status_code}: {r.json()}")
    assert r.status_code == 200
    d_ctx = r.json()
    assert d_ctx["risk_score"] > 0
    assert "nearest_rescue_team" in d_ctx["satellite_metadata"]
    print(f"  -> Android received risk_score: {d_ctx['risk_score']}")
    print(f"  -> Nearest Team: {d_ctx['satellite_metadata']['nearest_rescue_team']} ({d_ctx['satellite_metadata']['rescue_distance_km']} km)")
    print(f"  -> Recommended Action: {d_ctx['satellite_metadata']['recommended_action']}\n")

    # -------------------------------------------------------------
    # TEST 6: Acknowledgement Flow
    # -------------------------------------------------------------
    print(f"--- TEST 6: GET /getAcknowledgement [{msg_id_flood[:8]}] ---")
    r = requests.get(f"{base_url}/getAcknowledgement", params={"message_id": msg_id_flood})
    print(f"GET /getAcknowledgement -> {r.status_code}: {r.json()}")
    assert r.status_code == 200
    assert r.json().get("acknowledged") is True
    print()

    # -------------------------------------------------------------
    # TEST 7: Dashboard Metrics & Analytics Pipeline
    # -------------------------------------------------------------
    print("--- TEST 7: Dashboard & Analytics Pipeline ---")
    r = requests.get(f"{base_url}/dashboard")
    assert r.status_code == 200
    dash = r.json()
    print(f"GET /dashboard -> Active SOS: {dash['active_sos']}, Total SOS: {dash['total_sos']}")

    analytics_payload = {
        "device_id": "test-device-android-123",
        "logs": [
            {
                "message_id": msg_id_flood,
                "event_type": "DELIVERED",
                "reason": "Direct cloud gateway transmission",
                "hop_count": 0,
                "timestamp": int(time.time() * 1000)
            }
        ],
        "mesh_stats": {
            "peer_count": 2,
            "packets_sent": 1,
            "packets_dropped": 0,
            "avg_reliability": 0.98
        }
    }
    r = requests.post(f"{base_url}/uploadAnalytics", json=analytics_payload)
    assert r.status_code == 200

    r = requests.get(f"{base_url}/packet-analytics")
    assert r.status_code == 200
    print(f"GET /packet-analytics -> 200: {r.json()}")

    print("\n========================================================")
    print("ALL PHASE 3 VICTIM LOCATION & CONTEXT TESTS PASSED!")
    print("========================================================")
    return True

if __name__ == "__main__":
    success = run_tests()
    exit(0 if success else 1)
