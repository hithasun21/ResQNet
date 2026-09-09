"use client";

import { useEffect, useState } from "react";
import { getBackendUrl } from "@/lib/api";

export default function GatewayStatus() {
  const [isOnline, setIsOnline] = useState<boolean | null>(null);
  const [lastSyncText, setLastSyncText] = useState<string>("Loading...");

  useEffect(() => {
    let cancelled = false;

    const checkGateway = async () => {
      const backendUrl = getBackendUrl();

      // Check genuine cloud connection / backend reachability
      try {
        const res = await fetch(`${backendUrl}/`, { cache: "no-store" });
        if (!cancelled) {
          setIsOnline(res.ok);
        }
      } catch {
        if (!cancelled) {
          setIsOnline(false);
        }
      }

      // Query most recent genuine backend ingestion timestamp
      try {
        const alertsRes = await fetch(`${backendUrl}/alerts`, { cache: "no-store" });
        if (alertsRes.ok) {
          const alerts: Array<{ timestamp: number }> = await alertsRes.json();
          if (!cancelled) {
            if (alerts.length > 0) {
              const maxTs = Math.max(...alerts.map((a) => a.timestamp));
              const tsMs = maxTs > 1e11 ? maxTs : maxTs * 1000;
              const diffMs = Date.now() - tsMs;

              if (diffMs < 60_000 && diffMs >= 0) {
                setLastSyncText("Just now");
              } else if (diffMs < 3600_000 && diffMs >= 0) {
                const mins = Math.floor(diffMs / 60_000);
                setLastSyncText(`${mins} min ago`);
              } else if (diffMs < 86400_000 && diffMs >= 0) {
                const hrs = Math.floor(diffMs / 3600_000);
                setLastSyncText(`${hrs}h ago`);
              } else {
                const d = new Date(tsMs);
                setLastSyncText(
                  d.toLocaleDateString([], { month: "short", day: "numeric" }) +
                    " " +
                    d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })
                );
              }
            } else {
              setLastSyncText("None recorded");
            }
          }
        } else {
          if (!cancelled) setLastSyncText("Not available");
        }
      } catch {
        if (!cancelled) setLastSyncText("Not available");
      }
    };

    checkGateway();
    const interval = setInterval(checkGateway, 15000);
    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, []);

  return (
    <div className="bg-white rounded-2xl shadow p-6">
      <h2 className="text-2xl font-bold mb-6">
        Gateway Status
      </h2>

      <div className="space-y-5">
        <div className="flex justify-between items-center">
          <span>Cloud Connected</span>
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
          <span>Last Sync</span>
          <span className="font-semibold text-gray-700">
            {lastSyncText}
          </span>
        </div>

        <div className="flex justify-between items-center">
          <span>Gateway ID</span>
          <span className="text-gray-400 font-medium">
            Not registered
          </span>
        </div>
      </div>
    </div>
  );
}