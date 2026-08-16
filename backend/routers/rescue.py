from fastapi import APIRouter
import math

router = APIRouter()

rescue_teams = [
    {
        "name": "Team Alpha",
        "latitude": 12.9718,
        "longitude": 77.5948
    },
    {
        "name": "Team Bravo",
        "latitude": 13.001,
        "longitude": 77.600
    }
]

safe_zones = [
    {
        "name": "Relief Camp A",
        "latitude": 12.975,
        "longitude": 77.590
    }
]

def calculate_distance(lat1, lon1, lat2, lon2):

    return math.sqrt(
        (lat1 - lat2) ** 2 +
        (lon1 - lon2) ** 2
    )

@router.post("/nearest-help")
def nearest_help(latitude: float, longitude: float):

    nearest_team = min(
        rescue_teams,
        key=lambda team: calculate_distance(
            latitude,
            longitude,
            team["latitude"],
            team["longitude"]
        )
    )

    nearest_safe_zone = min(
        safe_zones,
        key=lambda zone: calculate_distance(
            latitude,
            longitude,
            zone["latitude"],
            zone["longitude"]
        )
    )

    return {
        "nearest_rescue_team": nearest_team,
        "nearest_safe_zone": nearest_safe_zone
    }