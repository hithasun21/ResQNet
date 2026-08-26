from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from fastapi.openapi.utils import get_openapi
from pydantic import BaseModel

from database.db import engine, SessionLocal
from database.models import SOSData, PacketMetrics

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
PacketMetrics.metadata.create_all(bind=engine)


# ---------------------------------------------------------
# FastAPI Application
# ---------------------------------------------------------

app = FastAPI()


def custom_openapi():
    """
    Hide FastAPI's implicit validation response from Swagger's
    response list.

    FastAPI still validates requests and returns a 422 response
    when a client sends invalid input; this only removes the
    generic entry from the documentation.
    """

    if app.openapi_schema:
        return app.openapi_schema

    openapi_schema = get_openapi(
        title=app.title,
        version=app.version,
        routes=app.routes,
    )

    for path in openapi_schema.get("paths", {}).values():
        for operation in path.values():
            if isinstance(operation, dict):
                operation.get("responses", {}).pop("422", None)

    app.openapi_schema = openapi_schema

    return app.openapi_schema


app.openapi = custom_openapi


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
    """

    message_id: str
    disaster_type: str
    priority: int
    timestamp: int
    voice_detected: bool
    ttl: int
    hop_count: int
    location: Location


class SyncPacketsRequest(BaseModel):
    """
    Batch SOS payload sent by the Android mesh gateway.
    """

    device_id: str
    packets: list[SOSRequest]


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
# Sync queued Android SOS packets
# ---------------------------------------------------------

@app.post("/syncPackets")
def sync_packets(data: SyncPacketsRequest):

    db = SessionLocal()

    stored_count = 0
    duplicate_count = 0

    try:

        for packet in data.packets:

            existing = (
                db.query(SOSData)
                .filter(
                    SOSData.message_id == packet.message_id
                )
                .first()
            )

            if existing is not None:

                duplicate_count += 1
                continue

            db.add(
                SOSData(
                    message_id=packet.message_id,
                    timestamp=packet.timestamp,
                    latitude=packet.location.latitude,
                    longitude=packet.location.longitude,
                    disaster_type=packet.disaster_type,
                    priority=packet.priority,
                    voice_detected=packet.voice_detected,
                    ttl=packet.ttl,
                    hop_count=packet.hop_count,
                )
            )

            stored_count += 1

        db.commit()

        return {
            "success": True,
            "ack_id": None,
            "message": (
                f"Synced {stored_count} packet(s); "
                f"skipped {duplicate_count} duplicate(s)"
            ),
        }

    except Exception as e:

        db.rollback()

        return {
            "success": False,
            "ack_id": None,
            "message": f"Packet sync failed: {e}",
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


# ---------------------------------------------------------
# Dashboard Statistics
# ---------------------------------------------------------

@app.get("/dashboard")
def get_dashboard():

    """
    Return real-time dashboard statistics calculated from
    the ResQNet database.
    """

    db = SessionLocal()

    try:

        # -------------------------------------------------
        # SOS statistics
        # -------------------------------------------------

        total_sos = db.query(SOSData).count()

        active_sos = (
            db.query(SOSData)
            .filter(SOSData.priority >= 3)
            .count()
        )

        # -------------------------------------------------
        # Packet statistics
        # -------------------------------------------------

        total_packets = db.query(PacketMetrics).count()

        delivered_packets = (
            db.query(PacketMetrics)
            .filter(
                PacketMetrics.status == "Delivered"
            )
            .count()
        )

        dropped_packets = (
            db.query(PacketMetrics)
            .filter(
                PacketMetrics.status == "Dropped"
            )
            .count()
        )

        # -------------------------------------------------
        # Packet loss calculation
        # -------------------------------------------------

        if total_packets > 0:

            packet_loss = round(
                (dropped_packets / total_packets) * 100,
                2,
            )

        else:

            packet_loss = 0

        return {
            "active_sos": active_sos,
            "total_sos": total_sos,
            "packets_relayed": total_packets,
            "packets_delivered": delivered_packets,
            "packets_dropped": dropped_packets,
            "packet_loss": packet_loss,
        }

    finally:
        db.close()


# ---------------------------------------------------------
# SOS Acknowledgement
# ---------------------------------------------------------

@app.get("/getAcknowledgement")
def get_acknowledgement(message_id: str):

    db = SessionLocal()

    try:

        alert = (
            db.query(SOSData)
            .filter(
                SOSData.message_id == message_id
            )
            .first()
        )

        # -------------------------------------------------
        # SOS does not exist
        # -------------------------------------------------

        if alert is None:

            return {
                "message_id": message_id,
                "acknowledged": False,
                "rescue_unit_id": None,
                "eta_minutes": None,
            }

        # -------------------------------------------------
        # SOS exists in database
        # -------------------------------------------------

        return {
            "message_id": alert.message_id,
            "acknowledged": True,
            "rescue_unit_id": "NDRF-TEAM-A",
            "eta_minutes": 10,
        }

    finally:
        db.close()
