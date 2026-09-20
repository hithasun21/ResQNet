from fastapi import APIRouter, Depends, Query
from database.db import SessionLocal
from database.models import PacketMetrics

router = APIRouter()


def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


@router.post("/packet-drop")
def packet_drop(message: str):
    """
    Packet simulation endpoint — DISABLED.

    The previous implementation used random.randint() to generate fake hop counts
    and TTL values, then persisted them into the real PacketMetrics database,
    corrupting authentic delivery statistics.

    Packet metrics are now recorded exclusively by the real SOS ingestion pipeline
    in POST /sos and POST /syncPackets. This endpoint returns an informational
    response instead of injecting simulated data.
    """
    return {
        "message": "Simulation disabled. Real packet metrics are recorded by the SOS ingestion pipeline.",
        "note": "Use POST /sos or POST /syncPackets to submit genuine packet data.",
    }


@router.get("/packets")
def get_packets(limit: int = Query(50, ge=1, le=500), db=Depends(get_db)):
    """
    Return recent packet transmission records directly from PacketMetrics database.
    """
    rows = (
        db.query(PacketMetrics)
        .filter(PacketMetrics.is_simulated == False)
        .order_by(PacketMetrics.id.desc())
        .limit(limit)
        .all()
    )

    return [
        {
            "id": r.id,
            "packet_id": r.packet_id or f"PKT-{r.id:04d}",
            "status": r.status or "UNKNOWN",
            "hop_count": r.hop_count if r.hop_count is not None else 0,
            "ttl": r.ttl if r.ttl is not None else 0,
            "delivery_time": r.delivery_time,
        }
        for r in rows
    ]