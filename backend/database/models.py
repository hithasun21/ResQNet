from sqlalchemy import Column, Integer, String, Float, Boolean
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