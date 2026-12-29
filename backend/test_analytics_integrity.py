from concurrent.futures import ThreadPoolExecutor
from sqlalchemy import create_engine
from sqlalchemy.orm import sessionmaker

from database.db import Base
from database.models import DeviceTelemetry, PacketMetrics, SOSData
import routers.analytics as analytics_router


def _make_test_session_factory(tmp_path):
    db_path = tmp_path / "test_analytics.db"
    engine = create_engine(
        f"sqlite:///{db_path}",
        connect_args={"check_same_thread": False},
    )
    Base.metadata.create_all(bind=engine)
    return sessionmaker(autocommit=False, autoflush=False, bind=engine)


def test_packet_delivery_series_deduplicates_packet_ids(tmp_path, monkeypatch):
    Session = _make_test_session_factory(tmp_path)
    monkeypatch.setattr(analytics_router, "SessionLocal", Session)

    db = Session()
    try:
        db.add_all([
            SOSData(
                message_id="sos-1",
                disaster_type="SOS",
                priority=3,
                timestamp=1798560000000,
                voice_detected=False,
                ttl=7,
                hop_count=1,
                latitude=12.91,
                longitude=77.56,
            ),
            SOSData(
                message_id="sos-2",
                disaster_type="FLOOD",
                priority=3,
                timestamp=1798563600000,
                voice_detected=False,
                ttl=7,
                hop_count=1,
                latitude=12.92,
                longitude=77.57,
            ),
        ])
        # Duplicate SUCCESS rows for sos-1, one SUCCESS for sos-2, one simulated SUCCESS
        db.add_all([
            PacketMetrics(packet_id="sos-1", status="SUCCESS", hop_count=0, is_simulated=False),
            PacketMetrics(packet_id="sos-1", status="SUCCESS", hop_count=1, is_simulated=False),
            PacketMetrics(packet_id="sos-2", status="SUCCESS", hop_count=1, is_simulated=False),
            PacketMetrics(packet_id="sos-sim", status="SUCCESS", hop_count=1, is_simulated=True),
        ])
        db.commit()
    finally:
        db.close()

    res = analytics_router.packet_delivery_series()
    assert res["total_delivered"] == 2
    assert sum(pt["delivered_packets"] for pt in res["series"]) == 2


def test_upload_analytics_idempotency_scenarios_a_to_f(tmp_path, monkeypatch):
    Session = _make_test_session_factory(tmp_path)
    monkeypatch.setattr(analytics_router, "SessionLocal", Session)

    def post_batch(device_id, logs_data):
        db = Session()
        try:
            req = analytics_router.AnalyticsUploadRequest(
                device_id=device_id,
                logs=[analytics_router.AnalyticsLog(**item) for item in logs_data],
                mesh_stats=analytics_router.MeshStats(
                    peer_count=1,
                    packets_sent=sum(1 for i in logs_data if i["event_type"] == "SENT"),
                    packets_dropped=sum(1 for i in logs_data if i["event_type"] == "DROPPED"),
                    avg_reliability=1.0,
                ),
            )
            return analytics_router.upload_analytics(req, db=db)
        finally:
            db.close()

    def get_tel(device_id):
        db = Session()
        try:
            return db.query(DeviceTelemetry).filter(DeviceTelemetry.device_id == device_id).first()
        finally:
            db.close()

    # Scenario A: First upload (2 SENT, 1 DROPPED)
    batch_a = [
        {"message_id": "m1", "event_type": "SENT", "reason": "ok", "hop_count": 1, "timestamp": 1001},
        {"message_id": "m2", "event_type": "SENT", "reason": "ok", "hop_count": 1, "timestamp": 1002},
        {"message_id": "m3", "event_type": "DROPPED", "reason": "err", "hop_count": 1, "timestamp": 1003},
    ]
    post_batch("dev-A", batch_a)
    tel_a = get_tel("dev-A")
    assert tel_a.packets_sent == 2
    assert tel_a.packets_dropped == 1

    # Scenario B: Exact retry
    post_batch("dev-A", batch_a)
    tel_a = get_tel("dev-A")
    assert tel_a.packets_sent == 2
    assert tel_a.packets_dropped == 1

    # Scenario C: New events (1 SENT, 2 DROPPED)
    batch_c = [
        {"message_id": "m4", "event_type": "SENT", "reason": "ok", "hop_count": 1, "timestamp": 1004},
        {"message_id": "m5", "event_type": "DROPPED", "reason": "err", "hop_count": 1, "timestamp": 1005},
        {"message_id": "m6", "event_type": "DROPPED", "reason": "err", "hop_count": 1, "timestamp": 1006},
    ]
    post_batch("dev-A", batch_c)
    tel_a = get_tel("dev-A")
    assert tel_a.packets_sent == 3
    assert tel_a.packets_dropped == 3

    # Scenario D: Mixed batch (1 previously processed + 1 new SENT)
    batch_d = [
        {"message_id": "m1", "event_type": "SENT", "reason": "ok", "hop_count": 1, "timestamp": 1001},
        {"message_id": "m7", "event_type": "SENT", "reason": "ok", "hop_count": 1, "timestamp": 1007},
    ]
    post_batch("dev-A", batch_d)
    tel_a = get_tel("dev-A")
    assert tel_a.packets_sent == 4
    assert tel_a.packets_dropped == 3

    # Scenario E: Different device (isolated counters)
    post_batch("dev-B", batch_a)
    tel_b = get_tel("dev-B")
    assert tel_b.packets_sent == 2
    assert tel_b.packets_dropped == 1
    tel_a = get_tel("dev-A")
    assert tel_a.packets_sent == 4
    assert tel_a.packets_dropped == 3

    # Scenario F: Concurrent duplicate uploads
    concurrent_batch = [
        {"message_id": "m8", "event_type": "SENT", "reason": "ok", "hop_count": 1, "timestamp": 2001},
        {"message_id": "m9", "event_type": "DROPPED", "reason": "err", "hop_count": 1, "timestamp": 2002},
    ]
    with ThreadPoolExecutor(max_workers=6) as pool:
        futures = [pool.submit(post_batch, "dev-C", concurrent_batch) for _ in range(6)]
        for f in futures:
            f.result()

    tel_c = get_tel("dev-C")
    assert tel_c.packets_sent == 1
    assert tel_c.packets_dropped == 1
