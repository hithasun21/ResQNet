from sqlalchemy import Column, Integer, String, Float
from database.db import Base


class SOSData(Base):

    __tablename__ = "sos_alerts"

    id = Column(Integer, primary_key=True, index=True)

    message_id = Column(String, unique=True)
    victim_name = Column(String)
    latitude = Column(Float)
    longitude = Column(Float)
    disaster_type = Column(String)

    # ADD THESE TWO COLUMNS
    message = Column(String)
    priority = Column(String)


class PacketMetrics(Base):

    __tablename__ = "packet_metrics"

    id = Column(Integer, primary_key=True, index=True)

    packet_id = Column(String)
    status = Column(String)
    hop_count = Column(Integer)
    ttl = Column(Integer)
    delivery_time = Column(Float)