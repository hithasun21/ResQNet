from fastapi import APIRouter

router = APIRouter()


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