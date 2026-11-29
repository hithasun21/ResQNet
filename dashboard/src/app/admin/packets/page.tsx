"use client";

import { useEffect, useState, useCallback } from "react";
import MainLayout from "@/components/layout/MainLayout";
import { getBackendUrl } from "@/lib/api";

interface PacketAnalytics {
  total_packets: number;
  delivered_packets: number;
  dropped_packets: number;
  packet_delivery_ratio: number;
  packet_drop_ratio: number;
}

interface PacketRecord {
  id: number;
  packet_id: string;
  status: string;
  hop_count: number;
  ttl: number;
  delivery_time: number | null;
}

export default function PacketHistoryPage() {
  const [analytics, setAnalytics] = useState<PacketAnalytics | null>(null);
  const [packets, setPackets] = useState<PacketRecord[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const fetchData = useCallback(async () => {
    try {
      const backendUrl = getBackendUrl();
      const [analyticsRes, packetsRes] = await Promise.all([
        fetch(`${backendUrl}/packet-analytics`, { cache: "no-store" }),
        fetch(`${backendUrl}/packets?limit=50`, { cache: "no-store" }),
      ]);

      if (analyticsRes.ok) {
        const aData: PacketAnalytics = await analyticsRes.json();
        setAnalytics(aData);
      } else {
        setAnalytics(null);
      }

      if (packetsRes.ok) {
        const pData: PacketRecord[] = await packetsRes.json();
        setPackets(pData);
      } else {
        setPackets([]);
      }

      if (!analyticsRes.ok || !packetsRes.ok) {
        const failed = [
          !analyticsRes.ok ? `packet-analytics HTTP ${analyticsRes.status}` : null,
          !packetsRes.ok ? `packets HTTP ${packetsRes.status}` : null,
        ]
          .filter(Boolean)
          .join(", ");
        setError(`Unable to load packet history (${failed}).`);
      } else {
        setError("");
      }
    } catch (err) {
      console.error("PacketHistory fetch error:", err);
      setAnalytics(null);
      setPackets([]);
      setError("Unable to load packet history from backend.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchData();
    const interval = setInterval(fetchData, 15000);
    return () => clearInterval(interval);
  }, [fetchData]);

  const fmt = (n: number | undefined) =>
    n !== undefined ? n.toLocaleString() : "—";

  return (
    <MainLayout>
      <div className="space-y-8">
        {/* Heading */}
        <div>
          <h1 className="text-4xl font-bold">
            Packet History
          </h1>

          <p className="text-gray-500 mt-2">
            Monitor packet transmission, relay activity and dropped packets from actual network telemetry.
          </p>
        </div>

        {error && (
          <div className="bg-red-50 border border-red-200 rounded-xl p-4">
            <p className="text-red-600 text-sm font-medium">{error}</p>
          </div>
        )}

        {/* Summary Cards */}
        <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-gray-500 text-sm">
              Total Packets
            </p>

            <p className="text-3xl font-bold mt-2 text-blue-600">
              {loading ? "..." : fmt(analytics?.total_packets)}
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-gray-500 text-sm">
              Delivered
            </p>

            <p className="text-3xl font-bold mt-2 text-green-600">
              {loading ? "..." : fmt(analytics?.delivered_packets)}
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-gray-500 text-sm">
              Dropped
            </p>

            <p className="text-3xl font-bold mt-2 text-red-600">
              {loading ? "..." : fmt(analytics?.dropped_packets)}
            </p>
          </div>
        </div>

        {/* Packet Table */}
        <div className="bg-white rounded-2xl shadow overflow-hidden">
          <div className="p-6 border-b flex justify-between items-center">
            <h2 className="text-xl font-semibold">
              Recent Packet Activity
            </h2>
            <span className="text-xs text-gray-400 font-medium">
              Source: PacketMetrics DB
            </span>
          </div>

          <div className="overflow-x-auto">
            {loading && packets.length === 0 ? (
              <div className="p-6 text-gray-500 text-center">Loading packets...</div>
            ) : packets.length === 0 ? (
              <div className="p-6 text-gray-500 text-center">
                No packet records logged yet. Records appear when nodes transmit through the network.
              </div>
            ) : (
              <table className="w-full text-left">
                <thead className="bg-slate-50 border-b">
                  <tr>
                    <th className="px-6 py-4 text-xs font-semibold text-gray-500 uppercase">Packet ID</th>
                    <th className="px-6 py-4 text-xs font-semibold text-gray-500 uppercase">Status</th>
                    <th className="px-6 py-4 text-xs font-semibold text-gray-500 uppercase">Hops</th>
                    <th className="px-6 py-4 text-xs font-semibold text-gray-500 uppercase">TTL</th>
                    <th className="px-6 py-4 text-xs font-semibold text-gray-500 uppercase">Delivery Time</th>
                  </tr>
                </thead>

                <tbody className="divide-y divide-gray-100">
                  {packets.map((packet) => {
                    const statusUpper = (packet.status || "UNKNOWN").toUpperCase();
                    const isDelivered =
                      statusUpper === "SUCCESS" ||
                      statusUpper === "DELIVERED" ||
                      statusUpper === "SENT";

                    return (
                      <tr key={packet.id} className="hover:bg-slate-50">
                        <td className="px-6 py-4 font-mono text-xs font-medium text-gray-900">
                          {packet.packet_id}
                        </td>

                        <td className="px-6 py-4">
                          <span
                            className={`px-3 py-1 rounded-full text-xs font-semibold ${
                              isDelivered
                                ? "bg-green-100 text-green-700"
                                : statusUpper === "DROPPED"
                                ? "bg-red-100 text-red-700"
                                : "bg-gray-100 text-gray-700"
                            }`}
                          >
                            {packet.status}
                          </span>
                        </td>

                        <td className="px-6 py-4 text-sm text-gray-600">
                          {packet.hop_count}
                        </td>

                        <td className="px-6 py-4 text-sm text-gray-600">
                          {packet.ttl > 0 ? packet.ttl : "—"}
                        </td>

                        <td className="px-6 py-4 text-sm text-gray-600">
                          {packet.delivery_time !== null && packet.delivery_time !== undefined
                            ? `${packet.delivery_time} ms`
                            : "Not measured"}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            )}
          </div>
        </div>
      </div>
    </MainLayout>
  );
}