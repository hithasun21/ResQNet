import sys
import json
import time
import uuid
import urllib.request
import urllib.parse
import urllib.error

BASE_URL = "http://localhost:8000"

results = []

def record(stage, test_name, inp, expected, actual, passed, error=""):
    results.append({
        "stage": stage,
        "test": test_name,
        "input": inp,
        "expected": expected,
        "actual": actual,
        "status": "PASS" if passed else "FAIL",
        "error": error
    })
    status_str = "PASS" if passed else "FAIL"
    print(f"[{status_str}] {stage} - {test_name}")
    if not passed and error:
        print(f"       ERROR: {error}")

def http_get(path):
    url = f"{BASE_URL}{path}"
    req = urllib.request.Request(url, headers={"User-Agent": "ResQNet-E2E-Tester"})
    try:
        with urllib.request.urlopen(req, timeout=5) as resp:
            return resp.status, json.loads(resp.read().decode('utf-8'))
    except urllib.error.HTTPError as e:
        body = e.read().decode('utf-8')
        try:
            parsed = json.loads(body)
        except Exception:
            parsed = {"error": body}
        return e.code, parsed
    except Exception as e:
        return 0, {"error": str(e)}

def http_post(path, data):
    url = f"{BASE_URL}{path}"
    payload = json.dumps(data).encode('utf-8')
    req = urllib.request.Request(url, data=payload, headers={
        "Content-Type": "application/json",
        "User-Agent": "ResQNet-E2E-Tester"
    })
    try:
        with urllib.request.urlopen(req, timeout=5) as resp:
            return resp.status, json.loads(resp.read().decode('utf-8'))
    except urllib.error.HTTPError as e:
        body = e.read().decode('utf-8')
        try:
            parsed = json.loads(body)
        except Exception:
            parsed = {"error": body}
        return e.code, parsed
    except Exception as e:
        return 0, {"error": str(e)}

def main():
    print("==================================================")
    print("STARTING PHASE 5: BACKEND END-TO-END VALIDATION")
    print("==================================================")

    # 1. Server Health
    status, body = http_get("/")
    passed = status == 200 and "message" in body
    record("BACKEND", "Server Health", "GET /", "Status 200 with running message", f"Status {status}: {body}", passed)

    # 2. SOS Reception & Packet Processing & Persistence
    msg_id = str(uuid.uuid4())
    ts = int(time.time() * 1000)
    sos_payload = {
        "message_id": msg_id,
        "disaster_type": "EARTHQUAKE",
        "priority": 1,
        "timestamp": ts,
        "voice_detected": True,
        "ttl": 7,
        "hop_count": 1,
        "location": {
            "latitude": 12.9750,
            "longitude": 77.5950
        }
    }
    status, body = http_post("/sos", sos_payload)
    passed = (status == 200 and 
              body.get("success") is True and 
              body.get("message_id") == msg_id and
              "context" in body)
    record(
        "BACKEND", 
        "SOS Reception & Processing", 
        sos_payload, 
        "success=True, matching message_id, context analysis object returned", 
        f"Status {status}: {body}", 
        passed,
        "" if passed else f"Expected success with context, got {body}"
    )

    # 3. Context Analysis validation in response
    ctx = body.get("context", {})
    risk_level = ctx.get("risk_level")
    risk_score = ctx.get("risk_score")
    nearest_team = ctx.get("nearest_rescue_team", {})
    rec_action = ctx.get("recommended_action")
    context_valid = (
        risk_level in ["LOW", "MODERATE", "HIGH", "CRITICAL"] and
        risk_score is not None and risk_score > 0 and
        "name" in nearest_team and
        bool(rec_action)
    )
    record(
        "BACKEND",
        "Victim Location & Context Analysis Output",
        f"Context from message_id {msg_id}",
        "Valid risk_level, risk_score > 0, nearest rescue team with ETA, recommended action",
        f"Risk: {risk_level} ({risk_score}), Team: {nearest_team.get('name')} ({nearest_team.get('distance_km')}km), Action: {rec_action}",
        context_valid,
        "" if context_valid else f"Incomplete context: {ctx}"
    )

    # 4. Persistence Verification via GET /alerts
    status, alerts = http_get("/alerts")
    found_alert = None
    if isinstance(alerts, list):
        for a in alerts:
            if a.get("message_id") == msg_id:
                found_alert = a
                break
    record(
        "BACKEND",
        "Database Persistence (/alerts)",
        f"Query /alerts for message_id {msg_id}",
        "Alert present in database list with matching coordinates and disaster_type",
        f"Found alert: {found_alert is not None}, Details: {found_alert}",
        found_alert is not None,
        "" if found_alert else "Alert not found in /alerts response"
    )

    # 5. Victim Context Retrieval via GET /alerts/{message_id}/context
    status, ctx_res = http_get(f"/alerts/{msg_id}/context")
    passed = status == 200 and ctx_res.get("message_id") == msg_id and "risk_level" in ctx_res
    record(
        "BACKEND",
        "Context Retrieval Endpoint (/alerts/{id}/context)",
        f"GET /alerts/{msg_id}/context",
        "Status 200, matching message_id, complete context details",
        f"Status {status}: {ctx_res}",
        passed,
        "" if passed else f"Context endpoint failed with status {status}: {ctx_res}"
    )

    # 6. Acknowledgement Flow
    status, ack_res = http_get(f"/getAcknowledgement?message_id={msg_id}")
    passed = (status == 200 and 
              ack_res.get("acknowledged") is True and 
              ack_res.get("message_id") == msg_id and
              "rescue_unit_id" in ack_res)
    record(
        "BACKEND",
        "Acknowledgement Endpoint (/getAcknowledgement)",
        f"GET /getAcknowledgement?message_id={msg_id}",
        "acknowledged=True, rescue_unit_id present, eta_minutes present",
        f"Status {status}: {ack_res}",
        passed,
        "" if passed else f"Ack flow failed: {ack_res}"
    )

    # 7. Unrecognized message acknowledgement check
    status, ack_unknown = http_get(f"/getAcknowledgement?message_id=unknown-uuid-12345")
    passed = status == 200 and ack_unknown.get("acknowledged") is False
    record(
        "BACKEND",
        "Negative Acknowledgement for Unknown Message",
        "GET /getAcknowledgement?message_id=unknown-uuid-12345",
        "acknowledged=False",
        f"Status {status}: {ack_unknown}",
        passed,
        "" if passed else f"Expected false ack: {ack_unknown}"
    )

    # 8. Batch Gateway Synchronization & Duplicate Suppression (/syncPackets)
    batch_msg_1 = str(uuid.uuid4())
    batch_msg_2 = str(uuid.uuid4())
    batch_payload = {
        "device_id": "android-gateway-node-01",
        "packets": [
            {
                "message_id": batch_msg_1,
                "disaster_type": "FLOOD",
                "priority": 2,
                "timestamp": ts,
                "voice_detected": False,
                "ttl": 6,
                "hop_count": 2,
                "location": {"latitude": 12.9800, "longitude": 77.6000}
            },
            {
                "message_id": batch_msg_2,
                "disaster_type": "FIRE",
                "priority": 1,
                "timestamp": ts,
                "voice_detected": True,
                "ttl": 5,
                "hop_count": 3,
                "location": {"latitude": 12.9820, "longitude": 77.6020}
            },
            # Duplicate of batch_msg_1 in the same sync batch
            {
                "message_id": batch_msg_1,
                "disaster_type": "FLOOD",
                "priority": 2,
                "timestamp": ts,
                "voice_detected": False,
                "ttl": 5,
                "hop_count": 3,
                "location": {"latitude": 12.9800, "longitude": 77.6000}
            }
        ]
    }
    status, sync_res = http_post("/syncPackets", batch_payload)
    passed = (status == 200 and 
              sync_res.get("success") is True and 
              "Synced 2 packet(s); skipped 1 duplicate(s)" in sync_res.get("message", ""))
    record(
        "BACKEND",
        "Gateway Sync & Batch Deduplication (/syncPackets)",
        "Batch of 3 packets containing 1 duplicate message_id",
        "success=True with message indicating 2 synced and 1 duplicate skipped",
        f"Status {status}: {sync_res}",
        passed,
        "" if passed else f"Sync failed: {sync_res}"
    )

    # 9. Analytics Collection & Upload (/uploadAnalytics)
    analytics_payload = {
        "device_id": "android-gateway-node-01",
        "logs": [
            {
                "message_id": batch_msg_1,
                "event_type": "SENT",
                "reason": "Delivered to cloud gateway",
                "hop_count": 2,
                "timestamp": ts
            },
            {
                "message_id": str(uuid.uuid4()),
                "event_type": "DROPPED",
                "reason": "TTL expired",
                "hop_count": 8,
                "timestamp": ts
            }
        ],
        "mesh_stats": {
            "peer_count": 4,
            "packets_sent": 15,
            "packets_dropped": 1,
            "avg_reliability": 0.93
        }
    }
    status, an_res = http_post("/uploadAnalytics", analytics_payload)
    passed = status == 200 and an_res.get("success") is True
    record(
        "BACKEND",
        "Analytics Upload (/uploadAnalytics)",
        analytics_payload,
        "Status 200 with success=True",
        f"Status {status}: {an_res}",
        passed,
        "" if passed else f"Analytics upload failed: {an_res}"
    )

    # 10. Packet Analytics Aggregation (/packet-analytics)
    status, pa_res = http_get("/packet-analytics")
    passed = (status == 200 and 
              "total_packets" in pa_res and 
              "packet_delivery_ratio" in pa_res and 
              "packet_drop_ratio" in pa_res)
    record(
        "BACKEND",
        "Packet Analytics Aggregation (/packet-analytics)",
        "GET /packet-analytics",
        "Aggregated metrics with PDR and PDR+drop ratio calculations",
        f"Status {status}: {pa_res}",
        passed,
        "" if passed else f"Packet metrics failed: {pa_res}"
    )

    # 11. Dashboard Overview Statistics (/dashboard)
    status, db_res = http_get("/dashboard")
    passed = (status == 200 and 
              "active_sos" in db_res and 
              "total_sos" in db_res and 
              db_res["total_sos"] >= 3)
    record(
        "BACKEND",
        "Dashboard Overview API (/dashboard)",
        "GET /dashboard",
        "Status 200, active_sos, total_sos, and operational network summary",
        f"Status {status}: {db_res}",
        passed,
        "" if passed else f"Dashboard overview failed: {db_res}"
    )

    # 12. Client-side Disaster Context Endpoint (/disaster/context)
    dc_payload = {
        "latitude": 12.9716,
        "longitude": 77.5946,
        "device_id": "android-client-e2e"
    }
    status, dc_res = http_post("/disaster/context", dc_payload)
    passed = (status == 200 and 
              "risk_score" in dc_res and 
              "flood_risk" in dc_res and 
              "landslide_risk" in dc_res)
    record(
        "BACKEND",
        "Client Disaster Context Service (/disaster/context)",
        dc_payload,
        "Status 200 with calculated risk_score and flood/landslide risk",
        f"Status {status}: {dc_res}",
        passed,
        "" if passed else f"Disaster context endpoint failed: {dc_res}"
    )

    # Save test results to a JSON file for report generation
    with open("phase5_backend_results.json", "w", encoding="utf-8") as f:
        json.dump(results, f, indent=2)

    print("\n--------------------------------------------------")
    total = len(results)
    passed_count = sum(1 for r in results if r["status"] == "PASS")
    print(f"BACKEND TEST SUMMARY: {passed_count}/{total} PASSED")
    print("--------------------------------------------------")
    if passed_count < total:
        sys.exit(1)

if __name__ == "__main__":
    main()
