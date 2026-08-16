from fastapi import APIRouter

router = APIRouter()

@router.post("/disaster-risk")
def disaster_risk(latitude: float, longitude: float):

    if latitude > 12:
        risk = "Flood Risk"
        severity = "High"

    else:
        risk = "Earthquake Risk"
        severity = "Medium"

    return {
        "latitude": latitude,
        "longitude": longitude,
        "risk": risk,
        "severity": severity
    }