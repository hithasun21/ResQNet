from fastapi import APIRouter, Depends
from sqlalchemy.orm import Session
from database.db import SessionLocal
from database.models import PacketMetrics

from services.simulation_graph import generate_simulation

router = APIRouter()


def get_db():
    db = SessionLocal()
    try:
        yield db
    finally:
        db.close()


@router.post("/route-message")
def route_message(message: str, db: Session = Depends(get_db)):

    simulation = generate_simulation(message)

    for i, hop in enumerate(simulation["routing"]):

        packet = PacketMetrics(
            packet_id=f"PKT-{i+1}",
            status=hop["status"],
            hop_count=i + 1,
            ttl=hop["ttl_remaining"],
            delivery_time=hop["delay"],
            is_simulated=True,  # <-- isolates this row from production analytics
        )

        db.add(packet)

    db.commit()

    return simulation