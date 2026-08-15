const API_BASE = import.meta.env.VITE_API_URL || '';

async function fetchJson(path) {
  const res = await fetch(`${API_BASE}${path}`);
  if (!res.ok) throw new Error(`API ${path}: ${res.status}`);
  return res.json();
}

export const api = {
  getVictims: () => fetchJson('/api/victims'),
  getStats: () => fetchJson('/api/stats'),
  getEventBreakdown: () => fetchJson('/api/analytics/events'),
  getTimeline: () => fetchJson('/api/analytics/timeline'),
  getHopDistribution: () => fetchJson('/api/analytics/hops'),
  acknowledge: (messageId) =>
    fetch(`${API_BASE}/acknowledge/${messageId}`, { method: 'POST' }).then((r) =>
      r.json()
    ),
  health: () => fetchJson('/health'),
};
