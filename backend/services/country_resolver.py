"""
country_resolver.py
-------------------
Provides 100% offline, lightweight reverse geocoding from (latitude, longitude)
to an ISO 3166-1 alpha-3 country code (e.g., 'IND', 'USA', 'FRA').

Uses a pre-compiled simplified Natural Earth 110m boundaries dataset stored
at backend/models/countries_110m.json.

Characteristics:
  - 100% offline — zero external HTTP requests or API keys.
  - Zero heavy external dependencies (pure standard library).
  - Fast execution: <0.1 ms per lookup via bounding-box pre-filtering.
  - Robust: Safe fallback to None for ocean/out-of-bounds/invalid coordinates.
  - Never raises unhandled exceptions.
"""

import json
import logging
import os
from typing import Optional, List, Dict, Any

logger = logging.getLogger(__name__)

_COUNTRIES: Optional[List[Dict[str, Any]]] = None
_DATA_PATH = os.path.join(
    os.path.dirname(__file__), "..", "models", "countries_110m.json"
)


def _load_countries() -> List[Dict[str, Any]]:
    """Load country boundary features into memory on first call."""
    global _COUNTRIES
    if _COUNTRIES is not None:
        return _COUNTRIES

    path = os.path.abspath(_DATA_PATH)
    if not os.path.exists(path):
        logger.warning(
            "Country boundaries file not found at %s. Offline country resolution disabled.",
            path,
        )
        _COUNTRIES = []
        return _COUNTRIES

    try:
        with open(path, "r", encoding="utf-8") as f:
            _COUNTRIES = json.load(f)
        logger.info("Loaded %d country boundaries for offline resolution", len(_COUNTRIES))
    except Exception as exc:
        logger.error("Failed to load country boundaries from %s: %s", path, exc)
        _COUNTRIES = []

    return _COUNTRIES


def _point_in_ring(lon: float, lat: float, ring: List[List[float]]) -> bool:
    """Ray casting algorithm to determine if (lon, lat) is inside a polygon ring."""
    n = len(ring)
    inside = False
    p1x, p1y = ring[0]
    for i in range(1, n + 1):
        p2x, p2y = ring[i % n]
        if lat > min(p1y, p2y):
            if lat <= max(p1y, p2y):
                if lon <= max(p1x, p2x):
                    if p1y != p2y:
                        xinters = (lat - p1y) * (p2x - p1x) / (p2y - p1y) + p1x
                    if p1x == p2x or lon <= xinters:
                        inside = not inside
        p1x, p1y = p2x, p2y
    return inside


def resolve_country_iso(latitude: Optional[float], longitude: Optional[float]) -> Optional[str]:
    """
    Resolve (latitude, longitude) to an ISO-A3 country code.

    Returns:
        ISO 3166-1 alpha-3 code (e.g. 'IND', 'USA') if inside a known country boundary.
        None if in the ocean, unmapped territory, or if coordinates are invalid.
    """
    if latitude is None or longitude is None:
        return None

    try:
        lat = float(latitude)
        lon = float(longitude)
    except (ValueError, TypeError):
        return None

    # Validate coordinate ranges
    if not (-90.0 <= lat <= 90.0 and -180.0 <= lon <= 180.0):
        return None

    countries = _load_countries()
    if not countries:
        return None

    try:
        for country in countries:
            bbox = country.get("bbox")
            if not bbox or len(bbox) < 4:
                continue

            min_lon, min_lat, max_lon, max_lat = bbox
            # Bounding box filter (fast rejection)
            if not (min_lon <= lon <= max_lon and min_lat <= lat <= max_lat):
                continue

            geom = country.get("geom")
            if not geom:
                continue

            geom_type = geom.get("type")
            coords = geom.get("coordinates", [])

            polygons = []
            if geom_type == "Polygon":
                polygons = [coords]
            elif geom_type == "MultiPolygon":
                polygons = coords
            else:
                continue

            for poly in polygons:
                if not poly:
                    continue
                # Test outer ring
                if _point_in_ring(lon, lat, poly[0]):
                    # Test interior holes (if any)
                    in_hole = False
                    for hole in poly[1:]:
                        if _point_in_ring(lon, lat, hole):
                            in_hole = True
                            break
                    if not in_hole:
                        return country.get("iso")

        return None

    except Exception as exc:
        logger.error("Error resolving country for (%s, %s): %s", lat, lon, exc)
        return None
