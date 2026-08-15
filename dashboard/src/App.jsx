import { useResQNetData } from './hooks/useResQNetData';
import Header from './components/Header';
import StatsPanel from './components/StatsPanel';
import RescueMap from './components/RescueMap';
import VictimList from './components/VictimList';
import AnalyticsCharts from './components/AnalyticsCharts';
import './App.css';

export default function App() {
  const {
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
  } = useResQNetData();

  return (
    <div className="app">
      <Header online={online} onRefresh={refresh} />

      {error && (
        <div className="banner error">
          Cannot reach API at localhost:8000 — start the FastAPI backend first.
        </div>
      )}

      <StatsPanel stats={stats} />

      <main className="dashboard-grid">
        <section className="panel map-panel">
          <h2>Live Victim Map</h2>
          {loading ? <p className="muted">Loading map...</p> : <RescueMap victims={victims} />}
        </section>

        <section className="panel list-panel">
          <h2>SOS Alerts</h2>
          <VictimList victims={victims} onAcknowledge={acknowledgeVictim} />
        </section>
      </main>

      <section className="panel charts-panel">
        <h2>Network Analytics</h2>
        <AnalyticsCharts events={events} timeline={timeline} hops={hops} stats={stats} />
      </section>
    </div>
  );
}
