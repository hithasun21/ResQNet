export default function Header({ online, onRefresh }) {
  return (
    <header className="header">
      <div className="header-brand">
        <h1>ResQNet</h1>
        <span className="subtitle">Rescue Command Dashboard</span>
      </div>
      <div className="header-actions">
        <span className={`status-dot ${online ? 'online' : 'offline'}`} />
        <span>{online ? 'API Connected' : 'API Offline'}</span>
        <button type="button" onClick={onRefresh} className="btn-refresh">
          Refresh
        </button>
      </div>
    </header>
  );
}
