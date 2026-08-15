import { useEffect, useMemo } from 'react';
import { MapContainer, TileLayer, CircleMarker, Popup, useMap } from 'react-leaflet';
import L from 'leaflet';

function FitBounds({ victims }) {
  const map = useMap();
  useEffect(() => {
    if (!victims.length) return;
    const bounds = L.latLngBounds(victims.map((v) => [v.latitude, v.longitude]));
    map.fitBounds(bounds, { padding: [40, 40], maxZoom: 14 });
  }, [victims, map]);
  return null;
}

function priorityColor(priority) {
  if (priority >= 3) return '#ff3b30';
  if (priority === 2) return '#d29922';
  return '#58a6ff';
}

export default function RescueMap({ victims }) {
  const center = useMemo(() => {
    if (!victims.length) return [20.5937, 78.9629];
    const lat = victims.reduce((s, v) => s + v.latitude, 0) / victims.length;
    const lng = victims.reduce((s, v) => s + v.longitude, 0) / victims.length;
    return [lat, lng];
  }, [victims]);

  return (
    <div className="map-container">
      <MapContainer center={center} zoom={6} className="rescue-map">
        <TileLayer
          attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OSM</a>'
          url="https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png"
        />
        <FitBounds victims={victims} />
        {victims.map((v) => (
          <CircleMarker
            key={v.message_id}
            center={[v.latitude, v.longitude]}
            radius={10 + v.disaster_risk_score * 12}
            pathOptions={{
              color: priorityColor(v.priority),
              fillColor: priorityColor(v.priority),
              fillOpacity: 0.75,
              weight: 2,
            }}
          >
            <Popup>
              <strong>{v.device_id}</strong>
              <br />
              Priority: {v.priority} | Risk: {(v.disaster_risk_score * 100).toFixed(0)}%
              <br />
              Battery: {v.battery_level}% | Hops: {v.hop_count}
              <br />
              {v.acknowledged
                ? `ACK: ${v.rescue_unit_id} (${v.eta_minutes} min)`
                : 'Awaiting rescue'}
            </Popup>
          </CircleMarker>
        ))}
      </MapContainer>
    </div>
  );
}
