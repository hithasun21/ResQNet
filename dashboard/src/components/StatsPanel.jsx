export default function StatsPanel({ stats }) {
  if (!stats) {
    return (
      <div className="stats-panel">
        <p className="muted">Loading statistics...</p>
      </div>
    );
  }

  const cards = [
    { label: 'Total SOS', value: stats.total_sos, color: 'var(--red)' },
    { label: 'Active', value: stats.active_sos, color: 'var(--amber)' },
    { label: 'Acknowledged', value: stats.acknowledged, color: 'var(--green)' },
    { label: 'Avg Risk', value: stats.avg_risk_score.toFixed(2), color: 'var(--text)' },
    { label: 'Dropped Packets', value: stats.packets_dropped, color: 'var(--red)' },
    { label: 'Events (1h)', value: stats.events_last_hour, color: 'var(--muted)' },
  ];

  return (
    <div className="stats-panel">
      {cards.map((c) => (
        <div key={c.label} className="stat-card">
          <span className="stat-value" style={{ color: c.color }}>
            {c.value}
          </span>
          <span className="stat-label">{c.label}</span>
        </div>
      ))}
    </div>
  );
}
