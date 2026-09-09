from fastapi import APIRouter, HTTPException
from pydantic import BaseModel
from typing import Optional, Dict, Any

router = APIRouter()


# ---------------------------------------------------------
# Android Disaster Context Request
# ---------------------------------------------------------

class DisasterContextRequest(BaseModel):
    latitude: float
    longitude: float
    device_id: str
    radius_km: float = 5.0


# ---------------------------------------------------------
# Android Disaster Context Response
# ---------------------------------------------------------

class DisasterContextResponse(BaseModel):
    risk_score: float
    flood_risk: Optional[float] = None
    landslide_risk: Optional[float] = None
    satellite_metadata: Optional[Dict[str, Any]] = None


# ---------------------------------------------------------
# Android Disaster Context Endpoint
# ---------------------------------------------------------

@router.post("/disaster/context", response_model=DisasterContextResponse)
def get_disaster_context(data: DisasterContextRequest):

    from services.context_analyzer import analyze_sos_context

    analysis = analyze_sos_context(
        latitude=data.latitude,
        longitude=data.longitude,
        disaster_type="SOS",
        priority=1,
    )

    # Contextual geographic risk assessment
    flood_risk = 0.7 if data.latitude > 12.95 else 0.4
    landslide_risk = 0.6 if data.longitude > 77.60 else 0.2

    return DisasterContextResponse(
        risk_score=analysis["risk_score"],
        flood_risk=flood_risk,
        landslide_risk=landslide_risk,
        satellite_metadata={
            "latitude": data.latitude,
            "longitude": data.longitude,
            "radius_km": data.radius_km,
            "device_id": data.device_id,
            "nearest_rescue_team": analysis["nearest_rescue_team"]["name"],
            "rescue_distance_km": analysis["nearest_rescue_team"]["distance_km"],
            "rescue_eta_minutes": analysis["nearest_rescue_team"]["eta_minutes"],
            "recommended_action": analysis["recommended_action"],
            "source": "ResQNet Disaster Context Service",
        },
    )


# ---------------------------------------------------------
# Existing Disaster Information Endpoint
# ---------------------------------------------------------

class DisasterInfoRequest(BaseModel):
    latitude: float
    longitude: float
    disaster_type: str


@router.post("/disaster-info")
def disaster_info(
    data: Optional[DisasterInfoRequest] = None,
    latitude: Optional[float] = None,
    longitude: Optional[float] = None,
    disaster_type: Optional[str] = None,
):
    lat = data.latitude if data is not None else latitude
    lon = data.longitude if data is not None else longitude
    dtype = data.disaster_type if data is not None else disaster_type

    if lat is None or lon is None or dtype is None:
        raise HTTPException(
            status_code=400,
            detail="Missing required parameters: latitude, longitude, disaster_type",
        )

    disaster_images = {
        "flood": "flood.jpg",
        "fire": "fire.jpg",
        "earthquake": "earthquake.jpg",
        "cyclone": "cyclone.jpg",
    }

    rescue_teams = [
        "NDRF Team A",
        "Fire Rescue Team",
        "Medical Emergency Unit",
    ]

    risk_level = "HIGH"

    image = disaster_images.get(dtype.lower(), "default.jpg")

    return {
        "victim_location": {
            "latitude": lat,
            "longitude": lon,
        },
        "disaster_type": dtype,
        "risk_level": risk_level,
        "disaster_image": image,
        "nearby_rescue_teams": rescue_teams,
        "status": "Emergency Support Activated",
    }