"use client";

import { useEffect, useState } from "react";
import { getBackendUrl } from "@/lib/api";

interface ReportedDevice {
  device_id: string;
  peer_count: number;
  packets_sent: number;
  packets_dropped: number;
  avg_reliability: number;
  last_sync_timestamp: number;
}

interface NetworkStatusResponse {
  backend_online: boolean;
  last_sync_timestamp: number | null;
  device_count: number;
  total_reported_peers: number;
  reported_devices: ReportedDevice[];
}

function formatSyncTimestamp(ts: number | null): string {
  if (ts === null || !Number.isFinite(ts)) return "None recorded";
  const tsMs = ts > 1e11 ? ts : ts * 1000;
  const diffMs = Date.now() - tsMs;

  if (diffMs < 60_000 && diffMs >= 0) {
    return "Just now";
  }
  if (diffMs < 3600_000 && diffMs >= 0) {
    return `${Math.floor(diffMs / 60_000)} min ago`;
  }
  if (diffMs < 86400_000 && diffMs >= 0) {
    return `${Math.floor(diffMs / 3600_000)}h ago`;
  }
  const d = new Date(tsMs);
  return Number.isNaN(d.getTime())
    ? "None recorded"
    : d.toLocaleString([], {
        month: "short",
        day: "numeric",
        hour: "2-digit",
        minute: "2-digit",
      });
}

export default function GatewayStatus() {
  const [isOnline, setIsOnline] = useState<boolean | null>(null);
  const [networkStatus, setNetworkStatus] = useState<NetworkStatusResponse | null>(null);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;

    const checkGateway = async () => {
      const backendUrl = getBackendUrl();

      try {
        const res = await fetch(`${backendUrl}/network-status`, {
          cache: "no-store",
        });

        if (!res.ok) {
          throw new Error(`Network status API returned HTTP ${res.status}`);
        }

        const data: NetworkStatusResponse = await res.json();
        if (!cancelled) {
          setIsOnline(true);
          setNetworkStatus(data);
          setError("");
        }
      } catch (err) {
        console.error("GatewayStatus fetch error:", err);
        if (!cancelled) {
          setIsOnline(false);
          setNetworkStatus(null);
          setError("Unable to reach backend network status endpoint.");
        }
      }
    };

    checkGateway();
    const interval = setInterval(checkGateway, 15000);
    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, []);

  const latestDevice =
    networkStatus && networkStatus.reported_devices.length > 0
      ? networkStatus.reported_devices[0]
      : null;

  return (
    <div className="bg-white rounded-2xl shadow p-6">
      <h2 className="text-2xl font-bold mb-6">
        Gateway Status
      </h2>

      {error && (
        <div className="bg-red-50 border border-red-200 rounded-xl p-3 mb-4">
          <p className="text-red-600 text-xs font-medium">{error}</p>
        </div>
      )}

      <div className="space-y-5">
        <div className="flex justify-between items-center">
          <span>Backend API</span>
          {isOnline === null ? (
            <span className="text-gray-400 font-medium">Checking...</span>
          ) : isOnline ? (
            <span className="text-green-600 font-bold">Online</span>
          ) : (
            <span className="text-red-600 font-bold">Offline</span>
          )}
        </div>

        <div className="flex justify-between items-center">
          <span>Internet Speed</span>
          <span className="text-gray-400 font-medium">
            Not measured
          </span>
        </div>

        <div className="flex justify-between items-center">
          <span>Last Analytics Sync</span>
          <span className="font-semibold text-gray-700">
            {isOnline === null
              ? "Loading..."
              : error
              ? "Unavailable"
              : formatSyncTimestamp(networkStatus?.last_sync_timestamp ?? null)}
          </span>
        </div>

        <div className="flex justify-between items-center">
          <span>Latest Reporting Device</span>
          {isOnline === null ? (
            <span className="text-gray-400 font-medium">Loading...</span>
          ) : error ? (
            <span className="text-red-600 font-medium">Unavailable</span>
          ) : latestDevice ? (
            <span className="font-mono text-xs text-gray-700" title={latestDevice.device_id}>
              {latestDevice.device_id.slice(0, 12)}
            </span>
          ) : (
            <span className="text-gray-400 font-medium">
              None reported
            </span>
          )}
        </div>
      </div>
    </div>
  );
}
