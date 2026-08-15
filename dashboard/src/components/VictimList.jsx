const PRIORITY_LABEL = { 3: 'HIGH', 2: 'MEDIUM', 1: 'LOW' };

export default function VictimList({ victims, onAcknowledge }) {
  if (!victims.length) {
    return <p className="muted panel-empty">No SOS alerts received yet.</p>;
  }

  return (
    <ul className="victim-list">
      {victims.map((v) => (
        <li key={v.message_id} className={`victim-item priority-${v.priority}`}>
          <div className="victim-header">
            <strong>{v.device_id}</strong>
            <span className={`badge priority-${v.priority}`}>
              {PRIORITY_LABEL[v.priority] || 'LOW'}
            </span>
          </div>
          <p className="victim-meta">
            {v.latitude.toFixed(5)}, {v.longitude.toFixed(5)}
          </p>
          <p className="victim-meta">
            Risk: {(v.disaster_risk_score * 100).toFixed(0)}% | Battery: {v.battery_level}%
            {v.voice_detected && ' | Voice SOS'}
          </p>
          <p className="victim-meta">
            Status: {v.status}
            {v.acknowledged && v.rescue_unit_id && (
              <> — {v.rescue_unit_id} ETA {v.eta_minutes}m</>
            )}
          </p>
          {!v.acknowledged && (
            <button
              type="button"
              className="btn-ack"
              onClick={() => onAcknowledge(v.message_id)}
            >
              Dispatch Rescue
            </button>
          )}
        </li>
      ))}
    </ul>
  );
}
