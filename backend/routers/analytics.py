from fastapi import APIRouter
from sqlalchemy.orm import Session
from database.db import SessionLocal
from database.models import PacketMetrics

router = APIRouter()


def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


@router.get("/packet-analytics")
def packet_analytics():

    db = SessionLocal()

    total_packets = db.query(PacketMetrics).count()

    delivered_packets = db.query(PacketMetrics).filter(
        PacketMetrics.status == "SUCCESS"
    ).count()

    dropped_packets = db.query(PacketMetrics).filter(
        PacketMetrics.status == "DROPPED"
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