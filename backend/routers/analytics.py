from fastapi import APIRouter, Depends
from pydantic import BaseModel
from typing import Optional
from database.db import SessionLocal
from database.models import PacketMetrics

router = APIRouter()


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
    """Store Android packet logs for the existing packet analytics dashboard."""

    try:
        for log in data.logs:
            db.add(
                PacketMetrics(
                    packet_id=log.message_id,
                    status=EVENT_STATUS_MAP.get(
                        log.event_type.upper(), log.event_type.upper()
                    ),
                    hop_count=log.hop_count,
                    # The Android analytics DTO does not include TTL or a
                    # measured delivery duration, so leave these nullable
                    # database fields unset rather than inventing values.
                    ttl=None,
                    delivery_time=None,
                )
            )

        db.commit()

        return {
            "success": True,
            "ack_id": None,
            "message": f"Stored {len(data.logs)} analytics log(s)",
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
