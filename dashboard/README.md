# ResQNet Rescue Dashboard

React + Leaflet.js + Chart.js command center for real-time disaster SOS monitoring.

## Prerequisites

- Node.js 18+
- ResQNet FastAPI backend running on port 8000

## Quick start

```bash
cd ResQNet-Dashboard
npm install
npm run dev
```

Open http://localhost:5173

## Features

- **Live map** — victim markers sized by risk score, colored by priority
- **SOS list** — dispatch rescue acknowledgement per alert
- **Statistics** — total/active/acknowledged SOS, avg risk, packet drops
- **Charts** — event types (pie), mesh timeline (line), hop distribution (bar), priority breakdown

## API proxy

Vite proxies `/api/*` to `http://localhost:8000`. Override with `.env`:

```env
VITE_API_URL=http://192.168.1.100:8000
```

## Build for production

```bash
npm run build
npm run preview
```

Serve `dist/` behind nginx and point `VITE_API_URL` to your production API.
