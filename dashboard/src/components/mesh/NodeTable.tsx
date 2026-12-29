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
  reported_devices: ReportedDevice[];
}

function formatSync(ts: number): string {
  const tsMs = ts > 1e11 ? ts : ts * 1000;
  const d = new Date(tsMs);
  return Number.isNaN(d.getTime())
    ? "N/A"
    : d.toLocaleString([], {
        month: "short",
        day: "numeric",
        hour: "2-digit",
        minute: "2-digit",
      });
}

export default function NodeTable() {
  const [devices, setDevices] = useState<ReportedDevice[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;

    const fetchDevices = async () => {
      try {
        const res = await fetch(`${getBackendUrl()}/network-status`, {
          cache: "no-store",
        });
        if (!res.ok) {
          throw new Error(`HTTP ${res.status}`);
        }
        const data: NetworkStatusResponse = await res.json();
        if (!cancelled) {
          setDevices(data.reported_devices ?? []);
          setError("");
        }
      } catch (err) {
        console.error("NodeTable fetch error:", err);
        if (!cancelled) {
          setDevices([]);
          setError("Unable to load device telemetry from backend.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    fetchDevices();
    const interval = setInterval(fetchDevices, 15000);
    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, []);

  return (
    <div className="bg-white rounded-2xl shadow p-6">
      <div className="mb-6 flex justify-between items-center">
        <div>
          <h2 className="text-xl font-bold">
            Reporting Mesh Devices
          </h2>

          <p className="text-sm text-gray-500 mt-1">
            Handsets that have uploaded analytics telemetry via POST /uploadAnalytics
          </p>
        </div>

        <span className="px-3 py-1 bg-slate-100 text-slate-700 rounded-full text-xs font-medium">
          Source: device_telemetry DB
        </span>
      </div>

      {error && (
        <div className="bg-red-50 border border-red-200 rounded-xl p-3 mb-4">
          <p className="text-red-600 text-xs font-medium">{error}</p>
        </div>
      )}

      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="border-b text-left text-gray-500">
              <th className="pb-3">Device ID</th>
              <th className="pb-3">Reported Peers</th>
              <th className="pb-3">Sent / Dropped</th>
              <th className="pb-3">Avg Reliability</th>
              <th className="pb-3">Last Analytics Sync</th>
            </tr>
          </thead>

          <tbody>
            {loading ? (
              <tr>
                <td colSpan={5} className="py-8 text-center text-gray-400">
                  Loading device telemetry...
                </td>
              </tr>
            ) : error ? (
              <tr>
                <td colSpan={5} className="py-8 text-center text-red-500">
                  Device telemetry unavailable.
                </td>
              </tr>
            ) : devices.length === 0 ? (
              <tr>
                <td colSpan={5} className="py-8 text-center text-gray-500">
                  <p className="font-medium text-gray-600">No device telemetry uploaded yet</p>
                  <p className="text-xs text-gray-400 mt-1">
                    Devices appear here once an Android gateway uploads analytics via POST /uploadAnalytics.
                  </p>
                </td>
              </tr>
            ) : (
              devices.map((d) => (
                <tr key={d.device_id} className="border-b last:border-0 hover:bg-slate-50">
                  <td className="py-3 font-mono text-xs text-gray-800" title={d.device_id}>
                    {d.device_id}
                  </td>
                  <td className="py-3 text-gray-700">{d.peer_count}</td>
                  <td className="py-3 text-gray-700">
                    {d.packets_sent !== null && d.packets_sent !== undefined &&
                    d.packets_dropped !== null && d.packets_dropped !== undefined
                      ? `${d.packets_sent} / ${d.packets_dropped}`
                      : "Not reported"}
                  </td>
                  <td className="py-3 text-gray-700">
                    {Number.isFinite(d.avg_reliability)
                      ? `${(d.avg_reliability * 100).toFixed(0)}%`
                      : "—"}
                  </td>
                  <td className="py-3 text-xs text-gray-600">
                    {formatSync(d.last_sync_timestamp)}
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
