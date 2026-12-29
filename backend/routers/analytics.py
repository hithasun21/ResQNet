import threading
import time
from collections import defaultdict
from datetime import datetime
from fastapi import APIRouter, Depends
from pydantic import BaseModel
from typing import Optional
from sqlalchemy import func
from sqlalchemy.dialects.sqlite import insert as sqlite_insert
from database.db import SessionLocal
from database.models import PacketMetrics, DeviceTelemetry, SOSData, ProcessedAnalyticsEvent

router = APIRouter()
_upload_lock = threading.Lock()


def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


class AnalyticsLog(BaseModel):
    """One packet-log row sent by the Android application."""

    message_id: str
    event_type: str
    reason: str
    hop_count: int
    timestamp: int


class MeshStats(BaseModel):
    peer_count: int
    packets_sent: int
    packets_dropped: int
    avg_reliability: float


class AnalyticsUploadRequest(BaseModel):
    """Matches Android's AnalyticsUploadRequest DTO exactly."""

    device_id: str
    logs: list[AnalyticsLog]
    mesh_stats: Optional[MeshStats] = None


# The Android app records lifecycle events, while the dashboard reports final
# delivery outcomes.  Keep the existing dashboard vocabulary stable.
EVENT_STATUS_MAP = {
    "SENT": "SUCCESS",
    "DROPPED": "DROPPED",
}


@router.post("/uploadAnalytics")
def upload_analytics(
    data: AnalyticsUploadRequest,
    db=Depends(get_db),
):
    """Store Android packet logs idempotently and accumulate per-device telemetry."""

    with _upload_lock:
        try:
            now_ms = int(time.time() * 1000)
            sent_in_batch = 0
            dropped_in_batch = 0
            stored_count = 0

            for log in data.logs:
                event_upper = log.event_type.upper()
                event_key = f"{data.device_id}|{log.message_id}|{event_upper}|{log.hop_count}|{log.timestamp}"

                stmt = (
                    sqlite_insert(ProcessedAnalyticsEvent)
                    .values(
                        event_key=event_key,
                        device_id=data.device_id,
                        created_at_ms=now_ms,
                    )
                    .on_conflict_do_nothing(index_elements=["event_key"])
                )
                result = db.execute(stmt)
                if result.rowcount == 0:
                    continue

                db.add(
                    PacketMetrics(
                        packet_id=log.message_id,
                        status=EVENT_STATUS_MAP.get(event_upper, event_upper),
                        hop_count=log.hop_count,
                        # The Android analytics DTO does not include TTL or a
                        # measured delivery duration, so leave these nullable
                        # database fields unset rather than inventing values.
                        ttl=None,
                        delivery_time=None,
                    )
                )
                stored_count += 1
                if event_upper == "SENT":
                    sent_in_batch += 1
                elif event_upper == "DROPPED":
                    dropped_in_batch += 1

            stats = data.mesh_stats
            existing_tel = (
                db.query(DeviceTelemetry)
                .filter(DeviceTelemetry.device_id == data.device_id)
                .first()
            )
            if existing_tel is None:
                db.add(
                    DeviceTelemetry(
                        device_id=data.device_id,
                        peer_count=stats.peer_count if stats else 0,
                        packets_sent=sent_in_batch,
                        packets_dropped=dropped_in_batch,
                        avg_reliability=stats.avg_reliability if stats else 0.0,
                        last_sync_timestamp=now_ms,
                    )
                )
            else:
                if stats is not None:
                    existing_tel.peer_count = stats.peer_count
                    existing_tel.avg_reliability = stats.avg_reliability
                existing_tel.packets_sent = (existing_tel.packets_sent or 0) + sent_in_batch
                existing_tel.packets_dropped = (existing_tel.packets_dropped or 0) + dropped_in_batch
                existing_tel.last_sync_timestamp = now_ms

            db.commit()

            return {
                "success": True,
                "ack_id": None,
                "message": f"Stored {stored_count} analytics log(s)",
            }
        except Exception:
            db.rollback()
            raise


@router.get("/packet-analytics")
def packet_analytics():

    db = SessionLocal()
    try:
        # PacketMetrics also retains non-final lifecycle events such as
        # CREATED and RELAYED.  Delivery ratios must use only final outcomes.
        # Rows written by the /route-message simulation path are excluded via
        # the is_simulated flag so they never appear in production analytics.
        outcome_statuses = ("SUCCESS", "DROPPED")

        total_packets = db.query(PacketMetrics).filter(
            PacketMetrics.status.in_(outcome_statuses),
            PacketMetrics.is_simulated == False,  # noqa: E712
        ).count()

        delivered_packets = db.query(PacketMetrics).filter(
            PacketMetrics.status == "SUCCESS",
            PacketMetrics.is_simulated == False,  # noqa: E712
        ).count()

        dropped_packets = db.query(PacketMetrics).filter(
            PacketMetrics.status == "DROPPED",
            PacketMetrics.is_simulated == False,  # noqa: E712
        ).count()

        delivery_ratio = 0
        drop_ratio = 0

        if total_packets > 0:
            delivery_ratio = delivered_packets / total_packets
            drop_ratio = dropped_packets / total_packets

        return {
            "total_packets": total_packets,
            "delivered_packets": delivered_packets,
            "dropped_packets": dropped_packets,
            "packet_delivery_ratio": delivery_ratio,
            "packet_drop_ratio": drop_ratio
        }
    finally:
        db.close()


@router.get("/packet-delivery-series")
def packet_delivery_series():
    """
    Return genuine delivered-packet counts aggregated over time.
    Uses PacketMetrics (status == 'SUCCESS', is_simulated == False) joined
    with SOSData.timestamp for exact delivery event timestamps.
    """
    db = SessionLocal()
    try:
        rows = (
            db.query(PacketMetrics.packet_id, func.min(SOSData.timestamp))
            .join(SOSData, PacketMetrics.packet_id == SOSData.message_id)
            .filter(
                PacketMetrics.status == "SUCCESS",
                PacketMetrics.is_simulated == False,  # noqa: E712
            )
            .group_by(PacketMetrics.packet_id)
            .all()
        )

        if not rows:
            return {
                "granularity": "day",
                "total_delivered": 0,
                "series": [],
            }

        timestamps_ms = [
            ts if ts > 1e11 else ts * 1000
            for _, ts in rows
            if ts is not None
        ]

        if not timestamps_ms:
            return {
                "granularity": "day",
                "total_delivered": 0,
                "series": [],
            }

        span_ms = max(timestamps_ms) - min(timestamps_ms)
        granularity = "hour" if span_ms <= 48 * 3600 * 1000 else "day"

        buckets: dict[str, dict] = defaultdict(lambda: {"timestamp_ms": 0, "count": 0})
        for ts_ms in timestamps_ms:
            dt = datetime.fromtimestamp(ts_ms / 1000.0)
            if granularity == "hour":
                key = dt.strftime("%Y-%m-%d %H:00")
                label = dt.strftime("%b %d %H:00")
            else:
                key = dt.strftime("%Y-%m-%d")
                label = dt.strftime("%b %d")

            entry = buckets[key]
            if entry["timestamp_ms"] == 0 or ts_ms < entry["timestamp_ms"]:
                entry["timestamp_ms"] = ts_ms
            entry["label"] = label
            entry["count"] += 1

        series = [
            {
                "bucket": k,
                "label": buckets[k]["label"],
                "timestamp_ms": buckets[k]["timestamp_ms"],
                "delivered_packets": buckets[k]["count"],
            }
            for k in sorted(buckets.keys())
        ]

        return {
            "granularity": granularity,
            "total_delivered": len(timestamps_ms),
            "series": series,
        }
    finally:
        db.close()


@router.get("/network-status")
def get_network_status():
    """
    Return genuine device telemetry persisted from POST /uploadAnalytics.
    Never infers connectivity from SOS packets or invents peer counts.
    """
    db = SessionLocal()
    try:
        devices = (
            db.query(DeviceTelemetry)
            .order_by(DeviceTelemetry.last_sync_timestamp.desc())
            .all()
        )

        last_sync = devices[0].last_sync_timestamp if devices else None
        total_reported_peers = sum(d.peer_count for d in devices)

        return {
            "backend_online": True,
            "last_sync_timestamp": last_sync,
            "device_count": len(devices),
            "total_reported_peers": total_reported_peers,
            "reported_devices": [
                {
                    "device_id": d.device_id,
                    "peer_count": d.peer_count,
                    "packets_sent": d.packets_sent,
                    "packets_dropped": d.packets_dropped,
                    "avg_reliability": d.avg_reliability,
                    "last_sync_timestamp": d.last_sync_timestamp,
                }
                for d in devices
            ],
        }
    finally:
        db.close()
