"use client";

import { useEffect, useState } from "react";
import "leaflet/dist/leaflet.css";
import { getBackendUrl } from "@/lib/api";

import {
  MapContainer,
  TileLayer,
  Marker,
  Popup,
  useMap,
} from "react-leaflet";

import L from "leaflet";

// Fix Leaflet marker icons
delete (L.Icon.Default.prototype as any)._getIconUrl;

L.Icon.Default.mergeOptions({
  iconRetinaUrl:
    "https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon-2x.png",
  iconUrl:
    "https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon.png",
  shadowUrl:
    "https://unpkg.com/leaflet@1.9.4/dist/images/marker-shadow.png",
});

// ---------------------------------------------------------
// Alert type matching the FastAPI /alerts response
// ---------------------------------------------------------

interface AlertLocation {
  latitude: number;
  longitude: number;
}

export interface RescueContext {
  risk_level: string;
  risk_score: number;
  scoring_factors?: string[];
  nearest_rescue_team?: {
    name: string;
    distance_km: number;
    eta_minutes: number;
  };
  nearest_safe_zone?: {
    name: string;
    distance_km: number;
  };
  recommended_action?: string;
}

interface Alert {
  message_id: string;
  disaster_type: string;
  priority: number;
  timestamp: number;
  voice_detected: boolean;
  ttl: number;
  hop_count: number;
  location: AlertLocation;
  context?: RescueContext;
}

// ---------------------------------------------------------
// Automatically move map to SOS locations
// ---------------------------------------------------------
// Robust viewport strategy (no hardcoded region):
// - clustered alerts -> fit bounds over ALL valid locations
// - geographically distant outlier(s) -> fit bounds over the
//   largest grid cluster so the map stays operational instead
//   of collapsing to a world view. ALL markers are still
//   rendered; only the camera target is restricted.

function MapController({ alerts }: { alerts: Alert[] }) {
  const map = useMap();

  useEffect(() => {
    const validLocations = alerts
      .map((alert) => [
        alert.location?.latitude,
        alert.location?.longitude,
      ] as [number, number])
      .filter(
        ([latitude, longitude]) =>
          Number.isFinite(latitude) &&
          Number.isFinite(longitude) &&
          !(latitude === 0 && longitude === 0)
      );

    if (validLocations.length === 0) {
      return;
    }

    // Only one SOS location
    if (validLocations.length === 1) {
      map.setView(validLocations[0], 13);
      return;
    }

    // Multiple SOS locations: guard against world-view collapse.
    // A span > 30 degrees (~3000 km) cannot be an operational cluster.
    let minLat = validLocations[0][0],
      maxLat = validLocations[0][0];
    let minLon = validLocations[0][1], maxLon = validLocations[0][1];
    for (const [lat, lon] of validLocations) {
      if (lat < minLat) minLat = lat;
      if (lat > maxLat) maxLat = lat;
      if (lon < minLon) minLon = lon;
      if (lon > maxLon) maxLon = lon;
    }

    const latSpan = maxLat - minLat;
    const lonSpan = maxLon - minLon;

    let targetLocations = validLocations;
    if (latSpan > 30 || lonSpan > 30) {
      // Densest 10x10-degree grid cell wins (stable for any region,
      // unlike median filtering which breaks on 50/50 splits).
      const cellOf = ([lat, lon]: [number, number]) =>
        `${Math.floor(lat / 10)}:${Math.floor(lon / 10)}`;
      const cells = new Map<string, [number, number][]>();
      for (const loc of validLocations) {
        const key = cellOf(loc);
        const bucket = cells.get(key);
        if (bucket) {
          bucket.push(loc);
        } else {
          cells.set(key, [loc]);
        }
      }
      let best: [number, number][] = validLocations;
      let bestSize = 0;
      for (const bucket of cells.values()) {
        if (bucket.length > bestSize) {
          bestSize = bucket.length;
          best = bucket;
        }
      }
      if (bestSize > 0) {
        targetLocations = best;
      }
    }

    // Single-cell cluster collapsed to one point -> setView, else fitBounds
    if (targetLocations.length === 1) {
      map.setView(targetLocations[0], 13);
      return;
    }
    const tMinLat = Math.min(...targetLocations.map((l) => l[0]));
    const tMaxLat = Math.max(...targetLocations.map((l) => l[0]));
    const tMinLon = Math.min(...targetLocations.map((l) => l[1]));
    const tMaxLon = Math.max(...targetLocations.map((l) => l[1]));
    if (tMinLat === tMaxLat && tMinLon === tMaxLon) {
      map.setView(targetLocations[0], 13);
      return;
    }

    const bounds = L.latLngBounds(targetLocations);

    map.fitBounds(bounds, {
      padding: [50, 50],
      maxZoom: 13,
    });
  }, [alerts, map]);

  return null;
}

function formatPopupTimestamp(ts?: number | null): string {
  if (ts === undefined || ts === null || !Number.isFinite(ts)) return "N/A";
  const tsMs = ts > 1e11 ? ts : ts * 1000;
  const d = new Date(tsMs);
  return Number.isNaN(d.getTime())
    ? "N/A"
    : d.toLocaleString([], {
        month: "short",
        day: "numeric",
        hour: "2-digit",
        minute: "2-digit",
      });
}

// ---------------------------------------------------------
// Map component
// ---------------------------------------------------------

export default function MapView() {
  const [alerts, setAlerts] = useState<Alert[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");



  // -------------------------------------------------------
  // Fetch SOS alerts
  // -------------------------------------------------------

  useEffect(() => {
    let cancelled = false;

    const fetchAlerts = async () => {
      try {
        const response = await fetch(`${getBackendUrl()}/alerts`, {
          cache: "no-store",
        });

        if (!response.ok) {
          throw new Error(
            `Backend returned status ${response.status}`
          );
        }

        const data: Alert[] = await response.json();

        if (!cancelled) {
          setAlerts(data);
          setError("");
        }
      } catch (err) {
        console.error("Map alerts error:", err);

        if (!cancelled) {
          setAlerts([]);
          setError("Unable to load SOS locations.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    fetchAlerts();

    const interval = setInterval(fetchAlerts, 10000);

    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, []);

  // -------------------------------------------------------
  // Render
  // -------------------------------------------------------

  return (
    <div className="relative">
      {/* Loading message */}
      {loading && (
        <div className="absolute z-[1000] top-4 left-4 bg-white rounded-lg shadow px-4 py-2">
          <p className="text-sm text-gray-600">
            Loading SOS locations...
          </p>
        </div>
      )}

      {/* Error message */}
      {error && (
        <div className="absolute z-[1000] top-4 left-4 bg-white rounded-lg shadow px-4 py-2">
          <p className="text-sm text-red-500">
            {error}
          </p>
        </div>
      )}

      {/* No alerts */}
      {!loading && !error && alerts.length === 0 && (
        <div className="absolute z-[1000] top-4 left-4 bg-white rounded-lg shadow px-4 py-2">
          <p className="text-sm text-gray-600">
            No SOS alerts available.
          </p>
        </div>
      )}

      {/* Leaflet map */}
      <MapContainer
        center={[12.9716, 77.5946]}
        zoom={5}
        style={{
          height: "500px",
          width: "100%",
          borderRadius: "12px",
        }}
      >
        <TileLayer
          attribution="&copy; OpenStreetMap contributors"
          url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
        />

        {/* Automatically move map to alerts */}
        <MapController alerts={alerts} />

        {/* SOS markers */}
        {alerts.map((alert, index) => {
          const latitude = alert.location?.latitude;
          const longitude = alert.location?.longitude;

          // Ignore invalid coordinates
          if (
            !Number.isFinite(latitude) ||
            !Number.isFinite(longitude) ||
            (latitude === 0 && longitude === 0)
          ) {
            return null;
          }

          return (
            <Marker
              key={`${alert.message_id}-${index}`}
              position={[latitude, longitude]}
            >
              <Popup>
                <div className="text-xs space-y-1.5 min-w-[200px]">
                  <div className="flex items-center justify-between border-b pb-1">
                    <strong className="text-sm text-red-600 font-bold">
                      {alert.disaster_type} SOS
                    </strong>
                    {alert.context?.risk_level && (
                      <span
                        className={`px-1.5 py-0.5 rounded text-[10px] font-semibold text-white ${
                          alert.context.risk_level === "CRITICAL"
                            ? "bg-red-600"
                            : alert.context.risk_level === "HIGH"
                            ? "bg-orange-500"
                            : "bg-blue-600"
                        }`}
                      >
                        {alert.context.risk_level} ({Math.round(alert.context.risk_score * 100)}%)
                      </span>
                    )}
                  </div>

                  <div>
                    <span className="font-semibold text-gray-700">Location:</span>{" "}
                    {latitude.toFixed(4)}, {longitude.toFixed(4)}
                  </div>

                  <div>
                    <span className="font-semibold text-gray-700">Time:</span>{" "}
                    {formatPopupTimestamp(alert.timestamp)}
                  </div>

                  {alert.voice_detected && (
                    <div className="bg-red-50 text-red-700 px-1.5 py-0.5 rounded font-medium text-[11px]">
                      🔊 Audio Voice Distress Detected
                    </div>
                  )}

                  {alert.context?.nearest_rescue_team && (
                    <div className="bg-blue-50 text-blue-900 p-1.5 rounded">
                      <span className="font-semibold">Nearest Team:</span>{" "}
                      {alert.context.nearest_rescue_team.name}
                      <br />
                      <span className="text-[11px] text-blue-700">
                        {alert.context.nearest_rescue_team.distance_km} km away (ETA ~{alert.context.nearest_rescue_team.eta_minutes} min)
                      </span>
                    </div>
                  )}

                  {alert.context?.nearest_safe_zone && (
                    <div>
                      <span className="font-semibold text-gray-700">Safe Zone:</span>{" "}
                      {alert.context.nearest_safe_zone.name} ({alert.context.nearest_safe_zone.distance_km} km)
                    </div>
                  )}

                  {alert.context?.recommended_action && (
                    <div className="border-t pt-1 text-[11px] text-gray-800 italic">
                      <strong>Action:</strong> {alert.context.recommended_action}
                    </div>
                  )}

                  <div className="text-[10px] text-gray-400 border-t pt-1">
                    ID: {alert.message_id.slice(0, 8)}... | Hops: {alert.hop_count}
                  </div>
                </div>
              </Popup>
            </Marker>
          );
        })}
      </MapContainer>
    </div>
  );
}
