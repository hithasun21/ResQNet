"use client";

import { useEffect, useState } from "react";
import "leaflet/dist/leaflet.css";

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

interface Alert {
  message_id: string;
  disaster_type: string;
  priority: number;
  timestamp: number;
  voice_detected: boolean;
  ttl: number;
  hop_count: number;
  location: AlertLocation;
}

// ---------------------------------------------------------
// Automatically move map to SOS locations
// ---------------------------------------------------------

function MapController({ alerts }: { alerts: Alert[] }) {
  const map = useMap();

  useEffect(() => {
    const validLocations = alerts
      .map((alert) => [
        alert.location.latitude,
        alert.location.longitude,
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

    // Multiple SOS locations
    const bounds = L.latLngBounds(validLocations);

    map.fitBounds(bounds, {
      padding: [50, 50],
      maxZoom: 13,
    });
  }, [alerts, map]);

  return null;
}

// ---------------------------------------------------------
// Map component
// ---------------------------------------------------------

export default function MapView() {
  const [alerts, setAlerts] = useState<Alert[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const API_URL =
    process.env.NEXT_PUBLIC_API_URL ||
    "http://localhost:8000";

  // -------------------------------------------------------
  // Fetch SOS alerts
  // -------------------------------------------------------

  useEffect(() => {
    let cancelled = false;

    const fetchAlerts = async () => {
      try {
        setLoading(true);
        setError("");

        const response = await fetch(`${API_URL}/alerts`, {
          cache: "no-store",
        });

        if (!response.ok) {
          throw new Error(
            `Backend returned status ${response.status}`
          );
        }

        const data: Alert[] = await response.json();

        console.log("SOS alerts received by map:", data);

        if (!cancelled) {
          setAlerts(data);
        }
      } catch (err) {
        console.error("Map alerts error:", err);

        if (!cancelled) {
          setError("Unable to load SOS locations.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    fetchAlerts();

    return () => {
      cancelled = true;
    };
  }, [API_URL]);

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
                <div>
                  <strong>SOS Alert</strong>

                  <br />

                  Message ID: {alert.message_id}

                  <br />

                  Disaster: {alert.disaster_type}

                  <br />

                  Priority: {alert.priority}

                  <br />

                  Voice Detected:{" "}
                  {alert.voice_detected ? "Yes" : "No"}

                  <br />

                  Hop Count: {alert.hop_count}

                  <br />

                  TTL: {alert.ttl}

                  <br />

                  Location: {latitude.toFixed(4)},{" "}
                  {longitude.toFixed(4)}
                </div>
              </Popup>
            </Marker>
          );
        })}
      </MapContainer>
    </div>
  );
}
