const DEFAULT_API_URL = "http://localhost:8000";

function getApiUrl(): string {
  if (typeof window !== "undefined") {
    const savedUrl = localStorage.getItem("resqnet_backend_url");

    if (savedUrl && savedUrl.trim()) {
      return savedUrl.trim().replace(/\/+$/, "");
    }
  }

  return DEFAULT_API_URL;
}

export async function getDashboardData() {
  const response = await fetch(`${getApiUrl()}/dashboard`, {
    cache: "no-store",
  });

  if (!response.ok) {
    throw new Error(
      `Dashboard API returned status ${response.status}`
    );
  }

  return response.json();
}

export async function getAlerts() {
  const response = await fetch(`${getApiUrl()}/alerts`, {
    cache: "no-store",
  });

  if (!response.ok) {
    throw new Error(
      `Alerts API returned status ${response.status}`
    );
  }

  return response.json();
}

export async function getPacketAnalytics() {
  const response = await fetch(`${getApiUrl()}/packet-analytics`, {
    cache: "no-store",
  });

  if (!response.ok) {
    throw new Error(
      `Analytics API returned status ${response.status}`
    );
  }

  return response.json();
}

export async function getDisasterContext(
  latitude: number,
  longitude: number,
  disasterType: string
) {
  const response = await fetch(`${getApiUrl()}/disaster-info`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      latitude,
      longitude,
      disaster_type: disasterType,
    }),
  });

  if (!response.ok) {
    throw new Error(
      `Disaster context API returned status ${response.status}`
    );
  }

  return response.json();
}

export function getBackendUrl(): string {
  return getApiUrl();
}
