import json
import math
from typing import Dict, Any, List, Optional
from routers.rescue import rescue_teams, safe_zones


def haversine_distance_km(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    """
    Calculate the great circle distance between two points on the Earth
    specified in decimal degrees (WGS84).
    """
    R = 6371.0  # Earth's radius in kilometers
    dlat = math.radians(lat2 - lat1)
    dlon = math.radians(lon2 - lon1)
    a = (
        math.sin(dlat / 2.0) ** 2
        + math.cos(math.radians(lat1))
        * math.cos(math.radians(lat2))
        * math.sin(dlon / 2.0) ** 2
    )
    c = 2.0 * math.atan2(math.sqrt(a), math.sqrt(1.0 - a))
    return round(R * c, 2)


def find_nearest_rescue_team(latitude: float, longitude: float) -> Dict[str, Any]:
    """
    Finds the nearest active rescue team using Haversine distance and computes
    an estimated arrival time based on typical urban/disaster emergency transit.
    """
    if not rescue_teams:
        return {"name": "NDRF Quick Response", "distance_km": 1.0, "eta_minutes": 5}

    nearest = min(
        rescue_teams,
        key=lambda team: haversine_distance_km(
            latitude, longitude, team["latitude"], team["longitude"]
        ),
    )
    dist = haversine_distance_km(
        latitude, longitude, nearest["latitude"], nearest["longitude"]
    )
    # Estimated emergency transit at 30 km/h + 2 min prep
    eta = max(3, int(dist / 30.0 * 60) + 2)

    return {
        "name": nearest["name"],
        "distance_km": dist,
        "eta_minutes": eta,
        "latitude": nearest["latitude"],
        "longitude": nearest["longitude"],
    }


def find_nearest_safe_zone(latitude: float, longitude: float) -> Dict[str, Any]:
    """
    Finds the nearest designated safe zone / relief camp for civilian evacuation.
    """
    if not safe_zones:
        return {"name": "Central Relief Camp", "distance_km": 1.0}

    nearest = min(
        safe_zones,
        key=lambda zone: haversine_distance_km(
            latitude, longitude, zone["latitude"], zone["longitude"]
        ),
    )
    dist = haversine_distance_km(
        latitude, longitude, nearest["latitude"], nearest["longitude"]
    )

    return {
        "name": nearest["name"],
        "distance_km": dist,
        "latitude": nearest["latitude"],
        "longitude": nearest["longitude"],
    }


def analyze_sos_context(
    latitude: float,
    longitude: float,
    disaster_type: str = "SOS",
    priority: int = 1,
    voice_detected: bool = False,
    hop_count: int = 0,
    message_text: Optional[str] = None,
) -> Dict[str, Any]:
    """
    Explainable emergency context analysis:
    1. Geospatial proximity to rescue teams and safe zones.
    2. Multi-factor hazard and urgency scoring with explicit explainable factors.
    3. Actionable operational recommendations for rescue coordination.
    """
    dtype = (disaster_type or "SOS").upper()

    # 1. Proximity calculations
    nearest_team = find_nearest_rescue_team(latitude, longitude)
    nearest_safe = find_nearest_safe_zone(latitude, longitude)

    # 2. Multi-factor explainable risk scoring
    # Base risk derived from hazard nature
    base_scores = {
        "FLOOD": 0.65,
        "FIRE": 0.70,
        "EARTHQUAKE": 0.75,
        "CYCLONE": 0.60,
        "LANDSLIDE": 0.70,
        "SOS": 0.50,
    }
    score = base_scores.get(dtype, 0.50)
    factors: List[str] = [f"Base hazard severity for {dtype} ({score:.2f})"]

    # Factor: Voice distress / Acoustic trigger
    if voice_detected:
        score += 0.20
        factors.append("Acoustic voice distress detected on victim handset (+0.20)")

    # Factor: Sender priority asserted on the victim handset.
    # Corrected Phase 4 Step 1 semantics: Android PacketPriority
    # LOW=1 < MEDIUM=2 < HIGH=3 (higher number = more urgent).
    # Stored values are sender assertions (input), not the triage decision.
    # Legacy/test value 0 (and any out-of-range value) is treated as
    # unknown and receives NO bonus — never promoted above explicit LOW.
    try:
        _p = int(priority)
    except (TypeError, ValueError):
        _p = -1
    if _p == 3:
        score += 0.15
        factors.append("High sender priority (HIGH=3) asserted by victim or emergency sensor (+0.15)")
    elif _p == 2:
        score += 0.08
        factors.append("Medium sender priority (MEDIUM=2) (+0.08)")

    # Factor: Remote rescue distance (> 5 km)
    if nearest_team["distance_km"] > 5.0:
        score += 0.10
        factors.append(
            f"Extended response distance ({nearest_team['distance_km']} km to nearest unit) (+0.10)"
        )

    # Factor: Multi-hop MANET relaying indicates communication isolation
    if hop_count >= 3:
        score += 0.05
        factors.append(
            f"MANET multi-hop relay ({hop_count} hops) indicates cellular/tower outage (+0.05)"
        )

    # Clamp score to [0.10, 1.00]
    final_score = min(1.0, max(0.10, round(score, 2)))

    # Determine risk level
    if final_score >= 0.80:
        risk_level = "CRITICAL"
    elif final_score >= 0.60:
        risk_level = "HIGH"
    elif final_score >= 0.40:
        risk_level = "MEDIUM"
    else:
        risk_level = "LOW"

    # 3. Actionable operational recommendation
    action_templates = {
        "FLOOD": "Deploy water rescue craft / inflatable boat. Prepare flotation vests and hypothermia kits.",
        "FIRE": "Dispatch fire tender and thermal imaging drone. Establish perimeter water supply and burn triage.",
        "EARTHQUAKE": "Deploy urban search and rescue (USAR) acoustic listening devices and structural shoring equipment.",
        "CYCLONE": "Deploy heavy debris removal equipment and high-wind rescue transports.",
        "LANDSLIDE": "Dispatch earthmoving equipment, ground-penetrating radar, and trauma medical units.",
    }
    recommended_action = action_templates.get(
        dtype,
        "Dispatch nearest rescue unit to coordinates for direct victim localization and extraction.",
    )

    if voice_detected:
        recommended_action = f"URGENT: Audio cries for help detected. {recommended_action}"

    return {
        "risk_level": risk_level,
        "risk_score": final_score,
        "scoring_factors": factors,
        "nearest_rescue_team": nearest_team,
        "nearest_safe_zone": nearest_safe,
        "recommended_action": recommended_action,
    }


def analyze_and_store_context(db, sos_entry) -> Dict[str, Any]:
    """
    Performs context analysis and saves an SOSContext record in the database.
    """
    from database.models import SOSContext

    context = analyze_sos_context(
        latitude=sos_entry.latitude,
        longitude=sos_entry.longitude,
        disaster_type=sos_entry.disaster_type,
        priority=sos_entry.priority,
        voice_detected=sos_entry.voice_detected,
        hop_count=sos_entry.hop_count,
    )

    # Check if context already exists
    existing = (
        db.query(SOSContext)
        .filter(SOSContext.message_id == sos_entry.message_id)
        .first()
    )

    if existing is None:
        db_context = SOSContext(
            message_id=sos_entry.message_id,
            risk_level=context["risk_level"],
            risk_score=context["risk_score"],
            factors_json=json.dumps(context["scoring_factors"]),
            nearest_rescue_team=context["nearest_rescue_team"]["name"],
            rescue_distance_km=context["nearest_rescue_team"]["distance_km"],
            rescue_eta_minutes=context["nearest_rescue_team"]["eta_minutes"],
            nearest_safe_zone=context["nearest_safe_zone"]["name"],
            safe_zone_distance_km=context["nearest_safe_zone"]["distance_km"],
            recommended_action=context["recommended_action"],
        )
        db.add(db_context)
        db.commit()
    else:
        # Update existing
        existing.risk_level = context["risk_level"]
        existing.risk_score = context["risk_score"]
        existing.factors_json = json.dumps(context["scoring_factors"])
        existing.nearest_rescue_team = context["nearest_rescue_team"]["name"]
        existing.rescue_distance_km = context["nearest_rescue_team"]["distance_km"]
        existing.rescue_eta_minutes = context["nearest_rescue_team"]["eta_minutes"]
        existing.nearest_safe_zone = context["nearest_safe_zone"]["name"]
        existing.safe_zone_distance_km = context["nearest_safe_zone"]["distance_km"]
        existing.recommended_action = context["recommended_action"]
        db.commit()

    return context
