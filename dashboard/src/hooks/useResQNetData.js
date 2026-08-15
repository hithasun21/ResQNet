import { useCallback, useEffect, useState } from 'react';
import { api } from '../api/client';

const POLL_MS = 5000;

export function useResQNetData() {
  const [victims, setVictims] = useState([]);
  const [stats, setStats] = useState(null);
  const [events, setEvents] = useState(null);
  const [timeline, setTimeline] = useState(null);
  const [hops, setHops] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);
  const [online, setOnline] = useState(false);

  const refresh = useCallback(async () => {
    try {
      await api.health();
      setOnline(true);
      const [v, s, e, t, h] = await Promise.all([
        api.getVictims(),
        api.getStats(),
        api.getEventBreakdown(),
        api.getTimeline(),
        api.getHopDistribution(),
      ]);
      setVictims(v);
      setStats(s);
      setEvents(e);
      setTimeline(t);
      setHops(h);
      setError(null);
    } catch (err) {
      setOnline(false);
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    refresh();
    const id = setInterval(refresh, POLL_MS);
    return () => clearInterval(id);
  }, [refresh]);

  const acknowledgeVictim = async (messageId) => {
    await api.acknowledge(messageId);
    await refresh();
  };

  return {
    victims,
    stats,
    events,
    timeline,
    hops,
    loading,
    error,
    online,
    refresh,
    acknowledgeVictim,
  };
}
