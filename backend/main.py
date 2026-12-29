from fastapi import FastAPI
from fastapi.middleware.cors import CORSMiddleware
from fastapi.openapi.utils import get_openapi
from pydantic import BaseModel
from typing import Optional


import json
from database.db import engine, SessionLocal
from database.models import SOSData, PacketMetrics, SOSContext, DeviceTelemetry, ProcessedAnalyticsEvent
import warnings
import services.context_analyzer as context_analyzer
import services.triage_rank as triage_rank
from services.ml_severity import predict_severity as ml_predict_severity
from services.historical_lookup import lookup_historical_context
from services.country_resolver import resolve_country_iso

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
SOSContext.metadata.create_all(bind=engine)
DeviceTelemetry.metadata.create_all(bind=engine)
ProcessedAnalyticsEvent.metadata.create_all(bind=engine)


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
        existing = (
            db.query(SOSData)
            .filter(SOSData.message_id == data.message_id)
            .first()
        )
        if existing is not None:
            ctx = (
                db.query(SOSContext)
                .filter(SOSContext.message_id == data.message_id)
                .first()
            )
            context_data = {
                "risk_level": ctx.risk_level,
                "risk_score": ctx.risk_score,
                "scoring_factors": json.loads(ctx.factors_json) if ctx.factors_json else [],
                "nearest_rescue_team": {
                    "name": ctx.nearest_rescue_team,
                    "distance_km": ctx.rescue_distance_km,
                    "eta_minutes": ctx.rescue_eta_minutes,
                },
                "nearest_safe_zone": {
                    "name": ctx.nearest_safe_zone,
                    "distance_km": ctx.safe_zone_distance_km,
                },
                "recommended_action": ctx.recommended_action,
            } if ctx else context_analyzer.analyze_sos_context(
                latitude=existing.latitude,
                longitude=existing.longitude,
                disaster_type=existing.disaster_type,
                priority=existing.priority,
                voice_detected=existing.voice_detected,
                hop_count=existing.hop_count,
            )

            return {
                "success": True,
                "message": "SOS already stored",
                "ack_id": None,
                "message_id": data.message_id,
                "context": context_data,
            }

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

        # Context Analysis (Geospatial proximity + Multi-factor Risk + Rescue Action)
        context_data = context_analyzer.analyze_and_store_context(db, sos_entry)

        # ML Severity Prediction (DisasterScope model — modelled estimate)
        with warnings.catch_warnings():
            warnings.simplefilter("ignore")
            ml_context = ml_predict_severity(
                disaster_type=data.disaster_type,
                priority=data.priority,
                voice_detected=data.voice_detected,
                hop_count=data.hop_count,
            )

        # Resolve country ISO code from coordinates for location-conditioned historical context
        iso_code = resolve_country_iso(data.location.latitude, data.location.longitude)

        # Historical context from EM-DAT lookup (post-event reference only)
        historical_context = lookup_historical_context(
            iso_code=iso_code,
            disaster_type=data.disaster_type,
        )

        # Assistive triage rank (Phase 4 Step 1): deterministic, explainable,
        # rule-based ordering aid for human operators. ML is advisory
        # corroboration only (ml_agreement) and NEVER sets the numeric rank.
        # Sender priority is an input, not the final decision.
        triage_core = triage_rank.compute_triage(
            priority=data.priority,
            disaster_type=data.disaster_type,
            voice_detected=data.voice_detected,
            hop_count=data.hop_count,
            ttl=data.ttl,
            sos_timestamp_ms=data.timestamp,
            risk_level=context_data.get("risk_level"),
            risk_score=context_data.get("risk_score"),
            rescue_distance_km=(context_data.get("nearest_rescue_team") or {}).get("distance_km"),
        )
        triage_block = {
            "rank": triage_core["rank"],
            "band": triage_core["band"],
            "factors": triage_core["factors"],
            "explanation": triage_core["explanation"],
            "ml_agreement": triage_rank.ml_agreement(
                triage_core["band"],
                (ml_context or {}).get("severity_level"),
            ),
        }

        return {
            "success": True,
            "message": "SOS stored successfully",
            "ack_id": None,
            "message_id": data.message_id,
            "context": context_data,
            "ml_context": ml_context,
            "historical_context": historical_context,
            "triage": triage_block,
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

            new_entry = SOSData(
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
            db.add(new_entry)
            db.commit()
            db.refresh(new_entry)

            # Analyze and persist emergency context
            context_analyzer.analyze_and_store_context(db, new_entry)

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
def get_alerts(sort: Optional[str] = None, order: Optional[str] = None):

    db = SessionLocal()

    try:

        alerts = (
            db.query(SOSData)
            .order_by(SOSData.timestamp.desc(), SOSData.id.desc())
            .all()
        )
        contexts = {c.message_id: c for c in db.query(SOSContext).all()}

        # Per-request memoization: many alerts share identical
        # (disaster_type, priority, voice, hop) combos and identical or
        # nearby coordinates. ML is additionally cached process-wide via
        # lru_cache in ml_severity.py; these dicts avoid repeating the
        # offline country resolution + EM-DAT lookup per row.
        # EM-DAT stays reference-only; ML stays non-GPS advisory.
        iso_cache: dict = {}
        hist_cache: dict = {}

        result = []

        for alert in alerts:

            ctx = contexts.get(alert.message_id)
            if ctx:
                ctx_dict = {
                    "risk_level": ctx.risk_level,
                    "risk_score": ctx.risk_score,
                    "scoring_factors": json.loads(ctx.factors_json) if ctx.factors_json else [],
                    "nearest_rescue_team": {
                        "name": ctx.nearest_rescue_team,
                        "distance_km": ctx.rescue_distance_km,
                        "eta_minutes": ctx.rescue_eta_minutes,
                    },
                    "nearest_safe_zone": {
                        "name": ctx.nearest_safe_zone,
                        "distance_km": ctx.safe_zone_distance_km,
                    },
                    "recommended_action": ctx.recommended_action,
                }
            else:
                ctx_dict = context_analyzer.analyze_sos_context(
                    latitude=alert.latitude,
                    longitude=alert.longitude,
                    disaster_type=alert.disaster_type,
                    priority=alert.priority,
                    voice_detected=alert.voice_detected,
                    hop_count=alert.hop_count,
                )

            # ML severity prediction for each alert (suppress sklearn feature name warnings)
            with warnings.catch_warnings():
                warnings.simplefilter("ignore")
                ml_ctx = ml_predict_severity(
                    disaster_type=alert.disaster_type,
                    priority=alert.priority,
                    voice_detected=alert.voice_detected,
                    hop_count=alert.hop_count,
                )

            # Resolve country ISO code from coordinates (memoized per request)
            coord_key = (round(float(alert.latitude), 2), round(float(alert.longitude), 2))
            iso_code = iso_cache.get(coord_key)
            if iso_code is None and coord_key not in iso_cache:
                iso_code = resolve_country_iso(alert.latitude, alert.longitude)
                iso_cache[coord_key] = iso_code

            # Historical reference context (memoized per request)
            hist_key = (iso_code, (alert.disaster_type or "SOS").upper())
            hist_ctx = hist_cache.get(hist_key)
            if hist_ctx is None and hist_key not in hist_cache:
                hist_ctx = lookup_historical_context(
                    iso_code=iso_code,
                    disaster_type=alert.disaster_type,
                )
                hist_cache[hist_key] = hist_ctx

            # Assistive triage rank (Phase 4 Step 1): deterministic ordering
            # aid for human operators. Rule-based only; ML contributes solely
            # via ml_agreement corroboration, never the numeric rank.
            # Sender priority is an input (corrected LOW=1<MEDIUM=2<HIGH=3),
            # not the final decision. Stored values are never rewritten.
            _triage_core = triage_rank.compute_triage(
                priority=alert.priority,
                disaster_type=alert.disaster_type,
                voice_detected=alert.voice_detected,
                hop_count=alert.hop_count,
                ttl=alert.ttl,
                sos_timestamp_ms=alert.timestamp,
                risk_level=(ctx_dict or {}).get("risk_level"),
                risk_score=(ctx_dict or {}).get("risk_score"),
                rescue_distance_km=((ctx_dict or {}).get("nearest_rescue_team") or {}).get("distance_km"),
            )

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
                    "context": ctx_dict,
                    "ml_context": ml_ctx,
                    "historical_context": hist_ctx,
                    "triage": {
                        "rank": _triage_core["rank"],
                        "band": _triage_core["band"],
                        "factors": _triage_core["factors"],
                        "explanation": _triage_core["explanation"],
                        "ml_agreement": triage_rank.ml_agreement(
                            _triage_core["band"],
                            (ml_ctx or {}).get("severity_level"),
                        ),
                    },
                }
            )

        # Optional triage ordering (additive; default order unchanged).
        # ?sort=triage&order=desc|asc sorts a copy by (rank, timestamp);
        # anything else returns insertion order safely.
        try:
            _sort = (sort or "").strip().lower() if isinstance(sort, str) else ""
            _order = (order or "desc").strip().lower() if isinstance(order, str) else "desc"
        except Exception:
            _sort, _order = "", "desc"
        if _sort == "triage":
            _reverse = _order != "asc"
            try:
                result = sorted(
                    result,
                    key=lambda a: (
                        float((a.get("triage") or {}).get("rank", 0.0)),
                        int(a.get("timestamp") or 0),
                        str(a.get("message_id") or ""),
                    ),
                    reverse=_reverse,
                )
            except Exception:
                pass

        return result

    finally:
        db.close()


@app.get("/alerts/{message_id}/context")
def get_alert_context(message_id: str):
    """
    Dedicated endpoint to retrieve explainable emergency context and
    rescue prioritization details for a specific SOS alert.
    """
    db = SessionLocal()
    try:
        alert = db.query(SOSData).filter(SOSData.message_id == message_id).first()
        if not alert:
            return {"error": "Alert not found", "message_id": message_id}

        ctx = db.query(SOSContext).filter(SOSContext.message_id == message_id).first()
        if ctx:
            return {
                "message_id": message_id,
                "disaster_type": alert.disaster_type,
                "location": {"latitude": alert.latitude, "longitude": alert.longitude},
                "priority": alert.priority,
                "voice_detected": alert.voice_detected,
                "risk_level": ctx.risk_level,
                "risk_score": ctx.risk_score,
                "scoring_factors": json.loads(ctx.factors_json) if ctx.factors_json else [],
                "nearest_rescue_team": {
                    "name": ctx.nearest_rescue_team,
                    "distance_km": ctx.rescue_distance_km,
                    "eta_minutes": ctx.rescue_eta_minutes,
                },
                "nearest_safe_zone": {
                    "name": ctx.nearest_safe_zone,
                    "distance_km": ctx.safe_zone_distance_km,
                },
                "recommended_action": ctx.recommended_action,
            }

        analysis = context_analyzer.analyze_sos_context(
            latitude=alert.latitude,
            longitude=alert.longitude,
            disaster_type=alert.disaster_type,
            priority=alert.priority,
            voice_detected=alert.voice_detected,
            hop_count=alert.hop_count,
        )
        return {
            "message_id": message_id,
            "disaster_type": alert.disaster_type,
            "location": {"latitude": alert.latitude, "longitude": alert.longitude},
            **analysis,
        }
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

        # All stored SOS records represent active emergency events.
        # Sender priority semantics (Phase 4 Step 1): Android LOW=1 < MEDIUM=2
        # < HIGH=3. Stored values are kept verbatim; interpretation happens
        # in context_analyzer / triage_rank, never by rewriting the database.
        active_sos = total_sos

        # -------------------------------------------------
        # Packet statistics
        # -------------------------------------------------

        from sqlalchemy import func

        total_packets = (
            db.query(PacketMetrics)
            .filter(PacketMetrics.is_simulated == False)
            .count()
        )

        _DELIVERED = ("SUCCESS", "DELIVERED", "SENT")
        _DROPPED = ("DROPPED",)

        delivered_packets = (
            db.query(PacketMetrics)
            .filter(
                PacketMetrics.is_simulated == False,
                func.upper(PacketMetrics.status).in_(_DELIVERED),
            )
            .count()
        )

        dropped_packets = (
            db.query(PacketMetrics)
            .filter(
                PacketMetrics.is_simulated == False,
                func.upper(PacketMetrics.status).in_(_DROPPED),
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
