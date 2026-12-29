from sqlalchemy import Column, Integer, String, Float, Boolean, text
from database.db import Base


class SOSData(Base):
    __tablename__ = "sos_alerts"

    id = Column(Integer, primary_key=True, index=True)

    message_id = Column(String, unique=True, nullable=False)

    disaster_type = Column(String, nullable=False)

    priority = Column(Integer, nullable=False)

    timestamp = Column(Integer, nullable=False)

    voice_detected = Column(Boolean, nullable=False)

    ttl = Column(Integer, nullable=False)

    hop_count = Column(Integer, nullable=False)

    latitude = Column(Float, nullable=False)

    longitude = Column(Float, nullable=False)


class PacketMetrics(Base):
    __tablename__ = "packet_metrics"

    id = Column(Integer, primary_key=True, index=True)

    packet_id = Column(String)

    status = Column(String)

    hop_count = Column(Integer)

    ttl = Column(Integer)

    delivery_time = Column(Float)

    # True when this row was written by the /route-message simulation path.
    # Production rows uploaded via /uploadAnalytics always leave this False.
    is_simulated = Column(Boolean, nullable=False, server_default=text("0"))


class SOSContext(Base):
    __tablename__ = "sos_contexts"

    id = Column(Integer, primary_key=True, index=True)

    message_id = Column(String, unique=True, index=True, nullable=False)

    risk_level = Column(String, nullable=False)

    risk_score = Column(Float, nullable=False)

    factors_json = Column(String, default="[]")

    nearest_rescue_team = Column(String)

    rescue_distance_km = Column(Float)

    rescue_eta_minutes = Column(Integer)

    nearest_safe_zone = Column(String)

    safe_zone_distance_km = Column(Float)

    recommended_action = Column(String)


class DeviceTelemetry(Base):
    __tablename__ = "device_telemetry"

    device_id = Column(String, primary_key=True, index=True)
    peer_count = Column(Integer, nullable=False, default=0)
    packets_sent = Column(Integer, nullable=False, default=0)
    packets_dropped = Column(Integer, nullable=False, default=0)
    avg_reliability = Column(Float, nullable=False, default=0.0)
    last_sync_timestamp = Column(Integer, nullable=False)


class ProcessedAnalyticsEvent(Base):
    __tablename__ = "processed_analytics_events"

    id = Column(Integer, primary_key=True, index=True)
    event_key = Column(String, unique=True, index=True, nullable=False)
    device_id = Column(String, index=True, nullable=False)
    created_at_ms = Column(Integer, nullable=False)
