"use client";

import { useEffect, useState, useCallback } from "react";
import Link from "next/link";
import MainLayout from "@/components/layout/MainLayout";
import { getBackendUrl } from "@/lib/api";
import {
  ArrowLeft,
  History,
  RefreshCw,
} from "lucide-react";

interface PacketRecord {
  id: number;
  packet_id: string | null;
  status: string | null;
  hop_count: number | null;
  ttl: number | null;
  delivery_time: number | null;
}

function statusChip(status?: string | null) {
  if (!status) {
    return (
      <span className="px-2.5 py-0.5 rounded-full text-xs font-semibold bg-gray-100 text-gray-500">
        UNKNOWN
      </span>
    );
  }
  const up = status.toUpperCase();
  const base = "px-2.5 py-0.5 rounded-full text-xs font-semibold";
  if (up === "SUCCESS" || up === "DELIVERED" || up === "SENT" || up === "ACK_SENT")
    return <span className={`${base} bg-green-100 text-green-700`}>{status}</span>;
  if (up === "DROPPED" || up === "EXPIRED" || up === "FAILED")
    return <span className={`${base} bg-red-100 text-red-700`}>{status}</span>;
  if (up === "RELAYED" || up === "RECEIVED" || up === "CREATED")
    return <span className={`${base} bg-blue-100 text-blue-700`}>{status}</span>;
  return <span className={`${base} bg-gray-100 text-gray-600`}>{status}</span>;
}

export default function PacketHistoryViewPage() {
  const [packets, setPackets] = useState<PacketRecord[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [refreshing, setRefreshing] = useState(false);

  const fetchPackets = useCallback(async () => {
    try {
      const res = await fetch(`${getBackendUrl()}/packets?limit=50`, {
        cache: "no-store",
      });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const data: PacketRecord[] = await res.json();
      setPackets(data);
      setError("");
    } catch (e) {
      setPackets([]);
      setError("Unable to load packet history from backend.");
      console.error("PacketHistory fetch:", e);
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, []);

  useEffect(() => {
    fetchPackets();
    const iv = setInterval(fetchPackets, 10000);
    return () => clearInterval(iv);
  }, [fetchPackets]);

  const handleManualRefresh = () => {
    setRefreshing(true);
    fetchPackets();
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
                Recent packet transmission records from FastAPI (<code className="text-xs bg-gray-100 px-1.5 py-0.5 rounded font-mono">GET /packets?limit=50</code>, newest first).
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
              Packet Transmission Records ({packets.length})
            </h2>
            <span className="text-xs text-gray-400 font-medium">
              Source: packet_metrics DB · production only
            </span>
          </div>

          {loading ? (
            <p className="text-sm text-gray-400 py-8 text-center">Loading packet history…</p>
          ) : error ? (
            <p className="text-sm text-red-500 py-8 text-center">
              Packet records unavailable while backend connection is failing.
            </p>
          ) : packets.length === 0 ? (
            <div className="py-12 text-center text-gray-500">
              <p className="font-medium text-gray-700">No packet records available</p>
              <p className="text-xs text-gray-400 mt-1">
                Records appear once an Android handset uploads transmission analytics via{" "}
                <code className="text-xs bg-gray-100 px-1 rounded">POST /uploadAnalytics</code>.
              </p>
            </div>
          ) : (
            <div className="overflow-x-auto rounded-xl border border-gray-100">
              <table className="w-full text-left text-sm">
                <thead className="bg-slate-50 text-xs text-gray-500 uppercase border-b">
                  <tr>
                    <th className="px-4 py-3">Record #</th>
                    <th className="px-4 py-3">Packet ID</th>
                    <th className="px-4 py-3">Status</th>
                    <th className="px-4 py-3">Hops</th>
                    <th className="px-4 py-3">TTL</th>
                    <th className="px-4 py-3">Delivery Time</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-gray-50">
                  {packets.map((p) => (
                    <tr key={p.id} className="hover:bg-slate-50">
                      <td className="px-4 py-3 font-mono text-xs text-gray-500">
                        #{p.id}
                      </td>
                      <td className="px-4 py-3 font-mono text-xs text-gray-800 max-w-[200px] truncate" title={p.packet_id || ""}>
                        {p.packet_id || "—"}
                      </td>
                      <td className="px-4 py-3">{statusChip(p.status)}</td>
                      <td className="px-4 py-3 text-gray-600">
                        {p.hop_count !== null && p.hop_count !== undefined ? p.hop_count : "—"}
                      </td>
                      <td className="px-4 py-3 text-gray-600">
                        {p.ttl !== null && p.ttl !== undefined && p.ttl > 0 ? p.ttl : "—"}
                      </td>
                      <td className="px-4 py-3 text-gray-600">
                        {p.delivery_time !== null && p.delivery_time !== undefined
                          ? `${p.delivery_time} ms`
                          : "Not measured"}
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
