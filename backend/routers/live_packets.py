from fastapi import APIRouter
from database.db import SessionLocal
from database.models import PacketMetrics

router = APIRouter()


@router.get("/live-packets")
def get_live_packets():
    """
    Return genuine live packet statistics aggregated from the PacketMetrics database.
    Deterministic and consistent with /packet-analytics.
    """
    db = SessionLocal()
    try:
        outcome_statuses = ("SUCCESS", "DROPPED")

        total_packets = (
            db.query(PacketMetrics)
            .filter(
                PacketMetrics.status.in_(outcome_statuses),
                PacketMetrics.is_simulated == False,  # noqa: E712
            )
            .count()
        )

        delivered_packets = (
            db.query(PacketMetrics)
            .filter(
                PacketMetrics.status == "SUCCESS",
                PacketMetrics.is_simulated == False,  # noqa: E712
            )
            .count()
        )

        dropped_packets = (
            db.query(PacketMetrics)
            .filter(
                PacketMetrics.status == "DROPPED",
                PacketMetrics.is_simulated == False,  # noqa: E712
            )
            .count()
        )

        packet_loss = (
            round((dropped_packets / total_packets) * 100, 2)
            if total_packets > 0
            else 0.0
        )

        return {
            "sent": total_packets,
            "delivered": delivered_packets,
            "dropped": dropped_packets,
            "packet_loss": packet_loss,
        }
    finally:
        db.close()