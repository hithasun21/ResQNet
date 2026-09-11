"""triage_rank.py: explainable assistive SOS triage ranking (Phase 4 Step 1).

Architecture (authoritative): EM-DAT reference + advisory non-GPS ML +
rule-based operational risk (context_analyzer, primary engine) + assistive
triage rank (this module). Pure function: no network/DB/randomness. Orders
ALREADY-STORED alerts for human operators; NOT autonomous dispatch.

Sender priority (corrected): Android LOW=1 < MEDIUM=2 < HIGH=3.
normalize_sender_priority maps to (weight, label). Unknown/legacy/out-of-range
values yield (0.0, "UNKNOWN"), never promoted above explicit LOW.

Triage bands are assistive software buckets only, NOT validated dispatch
classifications. ML severity NEVER sets the numeric rank (see ml_agreement).
EM-DAT deaths/affected NEVER enter the rank. No fabricated sensor data.
"""

from typing import Any, Dict, List, Optional, Tuple

SENDER_PRIORITY_LABELS = {1: "LOW", 2: "MEDIUM", 3: "HIGH"}
SENDER_PRIORITY_WEIGHTS = {1: 0.05, 2: 0.12, 3: 0.20}


def normalize_sender_priority(priority: Any) -> Tuple[float, str]:
    """Map stored sender priority int to (urgency_weight, label)."""
    try:
        p = int(priority)
    except (TypeError, ValueError):
        return 0.0, "UNKNOWN"
    if p in SENDER_PRIORITY_WEIGHTS:
        return SENDER_PRIORITY_WEIGHTS[p], SENDER_PRIORITY_LABELS[p]
    if p < 1:
        return 0.0, "UNKNOWN"
    return SENDER_PRIORITY_WEIGHTS[3], "HIGH"


WEIGHTS = {
    "voice_distress": 0.18,
    "hazard_base": {
        "EARTHQUAKE": 0.10, "FIRE": 0.08, "FLOOD": 0.06,
        "LANDSLIDE": 0.06, "CYCLONE": 0.05, "SOS": 0.02,
    },
    "hazard_default": 0.02,
    "isolated_mesh": 0.08,
    "relayed_mesh": 0.03,
    "low_ttl": 0.03,
    "fresh_15min": 0.06,
    "fresh_1h": 0.03,
    "stale_24h_penalty": -0.05,
    "risk_critical": 0.10,
    "risk_high": 0.05,
    "far_rescue": 0.04,
}

BAND_THRESHOLDS = [(0.80, "CRITICAL"), (0.60, "HIGH"), (0.40, "MEDIUM")]
FRESH_15MIN_MS = 15 * 60 * 1000
FRESH_1H_MS = 60 * 60 * 1000
STALE_24H_MS = 24 * 60 * 60 * 1000


def _band_for(rank: float) -> str:
    for threshold, band in BAND_THRESHOLDS:
        if rank >= threshold:
            return band
    return "LOW"


def compute_triage(
    *,
    priority: Any = 2,
    disaster_type: str = "SOS",
    voice_detected: bool = False,
    hop_count: int = 0,
    ttl: Optional[int] = None,
    sos_timestamp_ms: Optional[int] = None,
    now_ms: Optional[int] = None,
    risk_level: Optional[str] = None,
    risk_score: Optional[float] = None,
    rescue_distance_km: Optional[float] = None,
) -> Dict[str, Any]:
    """Compute explainable assistive triage rank in [0.0, 1.0]."""
    factors: List[str] = []
    try:
        base = float(risk_score) if risk_score is not None else 0.50
    except (TypeError, ValueError):
        base = 0.50
    base = min(1.0, max(0.10, base))
    score = base
    factors.append(f"Operational risk base ({base:.2f})")
    p_weight, p_label = normalize_sender_priority(priority)
    if p_weight > 0:
        score += p_weight
        factors.append(f"Sender priority {p_label} asserted on handset (+{p_weight:.2f})")
    else:
        factors.append("Sender priority unknown/legacy — no priority bonus applied")
    if bool(voice_detected):
        score += WEIGHTS["voice_distress"]
        factors.append(f"Acoustic voice distress detected (+{WEIGHTS['voice_distress']:.2f})")
    dtype = (disaster_type or "SOS").upper()
    h_bonus = WEIGHTS["hazard_base"].get(dtype, WEIGHTS["hazard_default"])
    score += h_bonus
    factors.append(f"Hazard type {dtype} base (+{h_bonus:.2f})")
    try:
        hops = int(hop_count) if hop_count is not None else 0
    except (TypeError, ValueError):
        hops = 0
    hops = max(0, hops)
    if hops >= 3:
        score += WEIGHTS["isolated_mesh"]
        factors.append(f"Isolated mesh route ({hops} hops, likely tower outage) (+{WEIGHTS['isolated_mesh']:.2f})")
    elif hops >= 1:
        score += WEIGHTS["relayed_mesh"]
        factors.append(f"Relayed via mesh ({hops} hops) (+{WEIGHTS['relayed_mesh']:.2f})")
    try:
        ttl_i = int(ttl) if ttl is not None else None
    except (TypeError, ValueError):
        ttl_i = None
    if ttl_i is not None and 0 <= ttl_i <= 2:
        score += WEIGHTS["low_ttl"]
        factors.append(f"Low remaining TTL ({ttl_i}) — fragile route (+{WEIGHTS['low_ttl']:.2f})")
    try:
        ts = int(sos_timestamp_ms) if sos_timestamp_ms is not None else None
        now = int(now_ms) if now_ms is not None else None
    except (TypeError, ValueError):
        ts, now = None, None
    if ts is not None and now is not None and now >= ts:
        age = now - ts
        if age <= FRESH_15MIN_MS:
            score += WEIGHTS["fresh_15min"]
            factors.append(f"Fresh SOS ({age // 60000} min old) (+{WEIGHTS['fresh_15min']:.2f})")
        elif age <= FRESH_1H_MS:
            score += WEIGHTS["fresh_1h"]
            factors.append(f"Recent SOS ({age // 60000} min old) (+{WEIGHTS['fresh_1h']:.2f})")
        elif age > STALE_24H_MS:
            score += WEIGHTS["stale_24h_penalty"]
            factors.append(f"Stale SOS ({age // 3600000} h old) ({WEIGHTS['stale_24h_penalty']:.2f})")
    level = (risk_level or "").upper()
    if level == "CRITICAL":
        score += WEIGHTS["risk_critical"]
        factors.append(f"Operational risk CRITICAL (+{WEIGHTS['risk_critical']:.2f})")
    elif level == "HIGH":
        score += WEIGHTS["risk_high"]
        factors.append(f"Operational risk HIGH (+{WEIGHTS['risk_high']:.2f})")
    try:
        dist = float(rescue_distance_km) if rescue_distance_km is not None else None
    except (TypeError, ValueError):
        dist = None
    if dist is not None and dist > 5.0:
        score += WEIGHTS["far_rescue"]
        factors.append(f"Extended rescue distance ({dist:.1f} km) (+{WEIGHTS['far_rescue']:.2f})")
    rank = min(1.0, max(0.0, round(score, 3)))
    band = _band_for(rank)
    explanation = (
        f"Assistive triage {band} (rank {rank:.2f}): sender {p_label}, "
        f"type {dtype}, voice={'yes' if voice_detected else 'no'}, "
        f"{hops} hops. Advisory only — human operator decides dispatch."
    )
    return {
        "rank": rank, "band": band, "factors": factors, "explanation": explanation,
        "inputs_used": {
            "priority": priority, "priority_label": p_label, "disaster_type": dtype,
            "voice_detected": bool(voice_detected), "hop_count": hops, "ttl": ttl_i,
            "risk_level": level or None, "risk_score": base, "rescue_distance_km": dist,
        },
    }


_ML_SEVERITY_TO_BAND = {"High": "CRITICAL", "Medium": "HIGH", "Low": "MEDIUM"}
_BAND_ORDER = ["LOW", "MEDIUM", "HIGH", "CRITICAL"]


def ml_agreement(triage_band: str, ml_severity_level: Optional[str]) -> str:
    """Advisory corroboration only. Missing ML -> 'neutral', never penalizes."""
    if not ml_severity_level:
        return "neutral"
    ml_band = _ML_SEVERITY_TO_BAND.get(str(ml_severity_level).strip().capitalize())
    if not ml_band:
        return "neutral"
    triage = (triage_band or "").upper()
    if triage not in _BAND_ORDER:
        return "neutral"
    gap = abs(_BAND_ORDER.index(triage) - _BAND_ORDER.index(ml_band))
    if gap == 0:
        return "corroborates"
    if gap == 1:
        return "neutral"
    return "diverges"
