"use client";

import { useEffect, useState, useCallback } from "react";
import Link from "next/link";
import MainLayout from "@/components/layout/MainLayout";
import { getBackendUrl } from "@/lib/api";
import {
  ArrowLeft,
  History,
  RefreshCw,
  MapPin,
  Clock,
  Mic,
} from "lucide-react";

interface AlertLocation {
  latitude?: number | null;
  longitude?: number | null;
}

interface AlertRecord {
  message_id: string;
  priority?: number;
  timestamp?: number;
  voice_detected?: boolean;
  latitude?: number | null;
  longitude?: number | null;
  location?: AlertLocation | null;
  disaster_type?: string;
  context?: {
    risk_level?: string;
  };
}

function riskChip(level?: string) {
  const base = "px-2.5 py-0.5 rounded-full text-xs font-semibold";
  if (!level) return <span className={`${base} bg-gray-100 text-gray-500`}>—</span>;
  const up = level.toUpperCase();
  if (up === "CRITICAL") return <span className={`${base} bg-red-100 text-red-700`}>{level}</span>;
  if (up === "HIGH") return <span className={`${base} bg-orange-100 text-orange-700`}>{level}</span>;
  if (up === "MEDIUM") return <span className={`${base} bg-yellow-100 text-yellow-700`}>{level}</span>;
  return <span className={`${base} bg-green-100 text-green-700`}>{level}</span>;
}

function fmtTime(ts?: number | null) {
  if (ts === undefined || ts === null || !Number.isFinite(ts)) return "N/A";
  const tsMs = ts > 1e11 ? ts : ts * 1000;
  const d = new Date(tsMs);
  return isNaN(d.getTime()) ? "N/A" : d.toLocaleString("en-IN", { hour12: false });
}

function formatCoordinates(alert: AlertRecord): string {
  const lat = alert.location?.latitude ?? alert.latitude;
  const lon = alert.location?.longitude ?? alert.longitude;

  if (
    typeof lat === "number" &&
    typeof lon === "number" &&
    Number.isFinite(lat) &&
    Number.isFinite(lon)
  ) {
    return `${lat.toFixed(4)}, ${lon.toFixed(4)}`;
  }
  return "N/A";
}

export default function PacketHistoryViewPage() {
  const [alerts, setAlerts] = useState<AlertRecord[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [refreshing, setRefreshing] = useState(false);

  const fetchAlerts = useCallback(async () => {
    try {
      const res = await fetch(`${getBackendUrl()}/alerts`, {
        cache: "no-store",
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const data: AlertRecord[] = await res.json();
      setAlerts(data.slice(0, 50));
      setError("");
    } catch (e) {
      setError("Unable to load SOS history from backend.");
      console.error("PacketHistory fetch:", e);
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, []);

  useEffect(() => {
    fetchAlerts();
    const iv = setInterval(fetchAlerts, 20000);
    return () => clearInterval(iv);
  }, [fetchAlerts]);

  const handleManualRefresh = () => {
    setRefreshing(true);
    fetchAlerts();
  };

  return (
    <MainLayout>
      <div className="space-y-8">
        {/* Back navigation */}
        <div>
          <Link
            href="/admin/android-analytics"
            className="inline-flex items-center gap-2 text-sm text-gray-500 hover:text-gray-900 transition-colors"
          >
            <ArrowLeft className="w-4 h-4" />
            Back to Android App&apos;s Analytics
          </Link>
        </div>

        {/* Header */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <div className="w-12 h-12 rounded-xl bg-purple-50 flex items-center justify-center flex-shrink-0">
              <History className="w-6 h-6 text-purple-600" />
            </div>
            <div>
              <h1 className="text-3xl font-bold text-gray-900">
                Packet History
              </h1>
              <p className="text-gray-500 mt-1">
                Emergency SOS alert packets recorded from Android handsets (<code className="text-xs bg-gray-100 px-1.5 py-0.5 rounded font-mono">GET /alerts</code>).
              </p>
            </div>
          </div>

          <button
            onClick={handleManualRefresh}
            disabled={refreshing}
            className="inline-flex items-center gap-2 px-4 py-2 bg-white border border-gray-200 rounded-xl text-sm font-medium text-gray-700 hover:bg-gray-50 shadow-sm transition-all self-start sm:self-auto disabled:opacity-50"
          >
            <RefreshCw className={`w-4 h-4 ${refreshing ? "animate-spin" : ""}`} />
            Refresh
          </button>
        </div>

        {error && (
          <div className="bg-red-50 border border-red-200 rounded-xl p-4 text-sm text-red-600">
            {error}
          </div>
        )}

        {/* Content Table Card */}
        <div className="bg-white rounded-2xl shadow p-6 border border-gray-100">
          <div className="flex items-center justify-between mb-4">
            <h2 className="text-lg font-semibold text-gray-900">
              SOS Alert Records ({alerts.length})
            </h2>
            <span className="text-xs text-gray-400 font-medium">
              Source: sos_alerts DB · real emergency transmissions
            </span>
          </div>

          {loading ? (
            <p className="text-sm text-gray-400 py-8 text-center">Loading SOS history…</p>
          ) : alerts.length === 0 ? (
            <div className="py-12 text-center text-gray-500">
              <p className="font-medium text-gray-700">No SOS records available</p>
              <p className="text-xs text-gray-400 mt-1">
                Records appear once an Android handset dispatches an SOS via{" "}
                <code className="text-xs bg-gray-100 px-1 rounded">POST /sos</code>.
              </p>
            </div>
          ) : (
            <div className="overflow-x-auto rounded-xl border border-gray-100">
              <table className="w-full text-left text-sm">
                <thead className="bg-slate-50 text-xs text-gray-500 uppercase border-b">
                  <tr>
                    <th className="px-4 py-3">Packet ID</th>
                    <th className="px-4 py-3">Priority</th>
                    <th className="px-4 py-3">Risk</th>
                    <th className="px-4 py-3">
                      <MapPin className="w-3.5 h-3.5 inline mr-1 text-gray-400" />
                      GPS
                    </th>
                    <th className="px-4 py-3">
                      <Clock className="w-3.5 h-3.5 inline mr-1 text-gray-400" />
                      Date / Time
                    </th>
                    <th className="px-4 py-3 text-center">
                      <Mic className="w-3.5 h-3.5 inline mr-1 text-gray-400" />
                      Voice SOS
                    </th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-50">
                  {alerts.map((a, idx) => (
                    <tr key={a.message_id ? `${a.message_id}-${idx}` : `alert-${idx}`} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-mono text-xs text-gray-800 max-w-[140px] truncate">
                        {a.message_id ? a.message_id.substring(0, 12) : "N/A"}
                      </td>
                      <td className="px-4 py-3">
                        {(a.priority ?? 1) >= 3 ? (
                          <span className="px-2.5 py-0.5 rounded-full text-xs font-semibold bg-red-100 text-red-700">
                            HIGH
                          </span>
                        ) : (a.priority ?? 1) === 2 ? (
                          <span className="px-2.5 py-0.5 rounded-full text-xs font-semibold bg-orange-100 text-orange-700">
                            MEDIUM
                          </span>
                        ) : (
                          <span className="px-2.5 py-0.5 rounded-full text-xs font-semibold bg-green-100 text-green-700">
                            LOW
                          </span>
                        )}
                      </td>
                      <td className="px-4 py-3">{riskChip(a.context?.risk_level)}</td>
                      <td className="px-4 py-3 font-mono text-xs text-gray-600 whitespace-nowrap">
                        {formatCoordinates(a)}
                      </td>
                      <td className="px-4 py-3 text-xs text-gray-600 whitespace-nowrap">
                        {fmtTime(a.timestamp)}
                      </td>
                      <td className="px-4 py-3 text-center">
                        {a.voice_detected ? (
                          <span className="inline-flex items-center gap-1 text-xs font-medium text-purple-700 bg-purple-50 px-2 py-0.5 rounded-full border border-purple-200">
                            <Mic className="w-3 h-3 text-purple-600" />
                            Detected
                          </span>
                        ) : (
                          <span className="text-gray-300 text-xs">—</span>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>
    </MainLayout>
  );
}
