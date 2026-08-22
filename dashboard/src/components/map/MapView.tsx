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

interface Alert {
  victim_name: string;
  disaster_type: string;
  message: string;
  priority: string;
  location: [number, number];
}

// Automatically moves the map to where the SOS markers are
function MapController({ alerts }: { alerts: Alert[] }) {
  const map = useMap();

  useEffect(() => {
    const validLocations = alerts
      .map((alert) => alert.location)
      .filter(
        (location) =>
          Array.isArray(location) &&
          location.length === 2 &&
          Number.isFinite(location[0]) &&
          Number.isFinite(location[1]) &&
          !(location[0] === 0 && location[1] === 0)
      );

    if (validLocations.length === 0) {
      return;
    }

    // If there is only one SOS location
    if (validLocations.length === 1) {
      map.setView(validLocations[0], 13);
      return;
    }

    // If there are multiple SOS locations,
    // show all of them inside the map
    const bounds = L.latLngBounds(validLocations);

    map.fitBounds(bounds, {
      padding: [50, 50],
      maxZoom: 13,
    });
  }, [alerts, map]);

  return null;
}

export default function MapView() {
  const [alerts, setAlerts] = useState<Alert[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const API_URL =
    process.env.NEXT_PUBLIC_API_URL ||
    "https://disaster-backend-tls2.onrender.com";

  useEffect(() => {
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

        console.log("SOS alerts received:", data);

        setAlerts(data);
      } catch (err) {
        console.error("Map alerts error:", err);
        setError("Unable to load SOS locations.");
      } finally {
        setLoading(false);
      }
    };

    fetchAlerts();
  }, [API_URL]);

  return (
    <div className="relative">
      {loading && (
        <div className="absolute z-[1000] top-4 left-4 bg-white rounded-lg shadow px-4 py-2">
          <p className="text-sm text-gray-600">
            Loading SOS locations...
          </p>
        </div>
      )}

      {error && (
        <div className="absolute z-[1000] top-4 left-4 bg-white rounded-lg shadow px-4 py-2">
          <p className="text-sm text-red-500">
            {error}
          </p>
        </div>
      )}

      {!loading && !error && alerts.length === 0 && (
        <div className="absolute z-[1000] top-4 left-4 bg-white rounded-lg shadow px-4 py-2">
          <p className="text-sm text-gray-600">
            No SOS alerts available.
          </p>
        </div>
      )}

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

        <MapController alerts={alerts} />

        {alerts.map((alert, index) => {
          const [latitude, longitude] = alert.location;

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
              key={`${alert.victim_name}-${index}`}
              position={[latitude, longitude]}
            >
              <Popup>
                <div>
                  <strong>SOS Alert</strong>

                  <br />

                  Victim: {alert.victim_name}

                  <br />

                  Disaster: {alert.disaster_type}

                  <br />

                  Priority: {alert.priority}

                  <br />

                  Message: {alert.message}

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