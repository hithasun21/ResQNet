from routers.disaster_info import router as disaster_router
from routers.analytics import router as analytics_router
from routers.routing import router as routing_router
from routers.rescue import router as rescue_router
from routers.risk import router as risk_router
from routers.voice import router as voice_router
from sqlalchemy.orm import Session
from database.db import engine, SessionLocal
from database.models import SOSData
from ai.text_classifier import classify_priority
from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel
from routers.packet import router as packet_router
from routers.live_packets import router as live_packet_router

SOSData.metadata.create_all(bind=engine)
app = FastAPI()
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)
app.include_router(voice_router)
app.include_router(risk_router)
app.include_router(rescue_router)
app.include_router(packet_router)
app.include_router(live_packet_router)
app.include_router(routing_router)
app.include_router(analytics_router)
app.include_router(disaster_router)

@app.get("/")
def home():
    return {"message": "Disaster Backend Running"}

class SOSRequest(BaseModel):
    message_id: str
    victim_name: str
    latitude: float
    longitude: float
    disaster_type: str
    message: str
    ttl: int
    hop_count: int

@app.post("/sos")
def receive_sos(data: SOSRequest):

    priority = classify_priority(data.message)

    db = SessionLocal()

    sos_entry = SOSData(
        message_id=data.message_id,
        victim_name=data.victim_name,
        latitude=data.latitude,
        longitude=data.longitude,
        disaster_type=data.disaster_type,
        message=data.message,
        priority=priority
    )

    db.add(sos_entry)
    db.commit()

    return {
        "status": "SOS stored successfully",
        "priority": priority
    }




@app.get("/alerts")
def get_alerts():

    db = SessionLocal()

    alerts = db.query(SOSData).all()

    result = []

    for alert in alerts:
        result.append({
            "victim_name": alert.victim_name,
            "disaster_type": alert.disaster_type,
            "message": alert.message,
            "priority": alert.priority,
            "location": [
                alert.latitude,
                alert.longitude
            ]
        })

    return result