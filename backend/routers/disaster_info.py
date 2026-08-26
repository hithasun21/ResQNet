from fastapi import APIRouter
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

    # -----------------------------------------------------
    # Temporary/demo risk calculation
    # -----------------------------------------------------
    #
    # This provides a valid disaster-context response for
    # the Android application.
    #
    # Later, this can be connected to the ML/satellite
    # analysis module.
    # -----------------------------------------------------

    risk_score = 0.5
    flood_risk = 0.5
    landslide_risk = 0.3

    return DisasterContextResponse(
        risk_score=risk_score,
        flood_risk=flood_risk,
        landslide_risk=landslide_risk,
        satellite_metadata={
            "latitude": data.latitude,
            "longitude": data.longitude,
            "radius_km": data.radius_km,
            "device_id": data.device_id,
            "source": "ResQNet Disaster Context Service"
        }
    )


# ---------------------------------------------------------
# Existing Disaster Information Endpoint
# ---------------------------------------------------------

@router.post("/disaster-info")
def disaster_info(
    latitude: float,
    longitude: float,
    disaster_type: str
):

    disaster_images = {
        "flood": "flood.jpg",
        "fire": "fire.jpg",
        "earthquake": "earthquake.jpg",
        "cyclone": "cyclone.jpg"
    }

    rescue_teams = [
        "NDRF Team A",
        "Fire Rescue Team",
        "Medical Emergency Unit"
    ]

    risk_level = "HIGH"

    image = disaster_images.get(
        disaster_type.lower(),
        "default.jpg"
    )

    return {
        "victim_location": {
            "latitude": latitude,
            "longitude": longitude
        },
        "disaster_type": disaster_type,
        "risk_level": risk_level,
        "disaster_image": image,
        "nearby_rescue_teams": rescue_teams,
        "status": "Emergency Support Activated"
    }