"use client";

import "leaflet/dist/leaflet.css";

import { MapContainer, TileLayer, Marker, Popup } from "react-leaflet";
import L from "leaflet";

delete (L.Icon.Default.prototype as any)._getIconUrl;

L.Icon.Default.mergeOptions({
  iconRetinaUrl:
    "https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon-2x.png",
  iconUrl:
    "https://unpkg.com/leaflet@1.9.4/dist/images/marker-icon.png",
  shadowUrl:
    "https://unpkg.com/leaflet@1.9.4/dist/images/marker-shadow.png",
});

const sosLocations = [
  {
    id: "SOS-001",
    lat: 12.9716,
    lng: 77.5946,
    status: "Critical",
  },
  {
    id: "SOS-002",
    lat: 12.9791,
    lng: 77.6108,
    status: "Pending",
  },
  {
    id: "SOS-003",
    lat: 12.9647,
    lng: 77.5800,
    status: "Relayed",
  },
];

export default function MapView() {
  return (
    <MapContainer
      center={[12.9716, 77.5946]}
      zoom={13}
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

      {sosLocations.map((location) => (
        <Marker
          key={location.id}
          position={[location.lat, location.lng]}
        >
          <Popup>
            <strong>{location.id}</strong>
            <br />
            Status: {location.status}
          </Popup>
        </Marker>
      ))}
    </MapContainer>
  );
}