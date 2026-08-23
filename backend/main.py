from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel

from database.db import engine, SessionLocal
from database.models import SOSData

from routers.disaster_info import router as disaster_router
from routers.analytics import router as analytics_router
from routers.routing import router as routing_router
from routers.rescue import router as rescue_router
from routers.risk import router as risk_router
from routers.voice import router as voice_router
from routers.packet import router as packet_router
from routers.live_packets import router as live_packet_router


# ---------------------------------------------------------
# Create database tables
# ---------------------------------------------------------

SOSData.metadata.create_all(bind=engine)


# ---------------------------------------------------------
# FastAPI Application
# ---------------------------------------------------------

app = FastAPI()


# ---------------------------------------------------------
# CORS
# ---------------------------------------------------------

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


# ---------------------------------------------------------
# Routers
# ---------------------------------------------------------

app.include_router(voice_router)
app.include_router(risk_router)
app.include_router(rescue_router)
app.include_router(packet_router)
app.include_router(live_packet_router)
app.include_router(routing_router)
app.include_router(analytics_router)
app.include_router(disaster_router)


# ---------------------------------------------------------
# Health Check
# ---------------------------------------------------------

@app.get("/")
def home():
    return {
        "message": "Disaster Backend Running"
    }


# ---------------------------------------------------------
# Location Model
# ---------------------------------------------------------

class Location(BaseModel):
    latitude: float
    longitude: float


# ---------------------------------------------------------
# Android SOS Request
# ---------------------------------------------------------

class SOSRequest(BaseModel):
    """
    Exact SOS payload sent by the ResQNet Android application.

    No victim name.
    No manually entered message.
    No device ID.
    No battery information.
    No signal strength.
    No disaster risk score.
    No route path.
    No accuracy field.
    """

    message_id: str
    disaster_type: str
    priority: int
    timestamp: int
    voice_detected: bool
    ttl: int
    hop_count: int
    location: Location


# ---------------------------------------------------------
# Receive SOS
# ---------------------------------------------------------

@app.post("/sos")
def receive_sos(data: SOSRequest):

    db = SessionLocal()

    try:

        sos_entry = SOSData(
            message_id=data.message_id,
            timestamp=data.timestamp,
            latitude=data.location.latitude,
            longitude=data.location.longitude,
            disaster_type=data.disaster_type,
            priority=data.priority,
            voice_detected=data.voice_detected,
            ttl=data.ttl,
            hop_count=data.hop_count,
        )

        db.add(sos_entry)
        db.commit()
        db.refresh(sos_entry)

        return {
            "success": True,
            "status": "SOS stored successfully",
            "message_id": data.message_id,
        }

    except Exception as e:

        db.rollback()

        return {
            "success": False,
            "status": "SOS storage failed",
            "error": str(e),
        }

    finally:

        db.close()


# ---------------------------------------------------------
# Get SOS Alerts
# ---------------------------------------------------------

@app.get("/alerts")
def get_alerts():

    db = SessionLocal()

    try:

        alerts = db.query(SOSData).all()

        result = []

        for alert in alerts:

            result.append(
                {
                    "message_id": alert.message_id,
                    "disaster_type": alert.disaster_type,
                    "priority": alert.priority,
                    "timestamp": alert.timestamp,
                    "voice_detected": alert.voice_detected,
                    "ttl": alert.ttl,
                    "hop_count": alert.hop_count,
                    "location": {
                        "latitude": alert.latitude,
                        "longitude": alert.longitude,
                    },
                }
            )

        return result

    finally:

        db.close()