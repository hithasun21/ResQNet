"use client";

import { useEffect, useState } from "react";
import { getBackendUrl } from "@/lib/api";

interface PacketAnalytics {
  total_packets: number;
  delivered_packets: number;
  dropped_packets: number;
  packet_delivery_ratio: number;
}

interface NetworkStatusSummary {
  device_count: number;
  total_reported_peers: number;
}

export default function MeshStatus() {
  const [analytics, setAnalytics] = useState<PacketAnalytics | null>(null);
  const [networkStatus, setNetworkStatus] = useState<NetworkStatusSummary | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;

    const fetchStatus = async () => {
      try {
        const backendUrl = getBackendUrl();
        const [analyticsRes, netRes] = await Promise.all([
          fetch(`${backendUrl}/packet-analytics`, { cache: "no-store" }),
          fetch(`${backendUrl}/network-status`, { cache: "no-store" }),
        ]);

        if (!analyticsRes.ok) {
          throw new Error(`Packet analytics API returned HTTP ${analyticsRes.status}`);
        }
        if (!netRes.ok) {
          throw new Error(`Network status API returned HTTP ${netRes.status}`);
        }

        const analyticsData: PacketAnalytics = await analyticsRes.json();
        const netData: NetworkStatusSummary = await netRes.json();

        if (!cancelled) {
          setAnalytics(analyticsData);
          setNetworkStatus(netData);
          setError("");
        }
      } catch (err) {
        console.error("MeshStatus fetch error:", err);
        if (!cancelled) {
          setAnalytics(null);
          setNetworkStatus(null);
          setError("Unable to load mesh delivery health from backend.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    fetchStatus();
    const interval = setInterval(fetchStatus, 15000);
    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, []);

  const deliveryHealthDisplay = () => {
    if (loading) return "...";
    if (error) {
      return <span className="text-red-600 font-medium">Unavailable</span>;
    }
    if (!analytics || analytics.total_packets === 0) {
      return <span className="text-gray-400 font-medium">No traffic recorded</span>;
    }
    const ratio = analytics.packet_delivery_ratio;
    const pct = (ratio * 100).toFixed(1);
    const colorClass =
      ratio >= 0.7
        ? "text-green-600"
        : ratio >= 0.3
        ? "text-orange-500"
        : "text-red-600";
    return <span className={`font-bold ${colorClass}`}>{pct}% (PDR)</span>;
  };

  return (
    <div className="bg-white rounded-2xl shadow p-6">
      <h2 className="text-2xl font-bold mb-6">
        Mesh Network Status
      </h2>

      {error && (
        <div className="bg-red-50 border border-red-200 rounded-xl p-3 mb-4">
          <p className="text-red-600 text-xs font-medium">{error}</p>
        </div>
      )}

      <div className="space-y-4">
        <div className="flex justify-between items-center">
          <span>Reporting Devices</span>
          {loading ? (
            <span className="text-gray-400">...</span>
          ) : error ? (
            <span className="text-red-600 font-medium">Unavailable</span>
          ) : (
            <span className="font-semibold text-gray-700">
              {networkStatus && networkStatus.device_count > 0
                ? networkStatus.device_count
                : "None reported"}
            </span>
          )}
        </div>

        <div className="flex justify-between items-center">
          <span>Reported Mesh Peers</span>
          {loading ? (
            <span className="text-gray-400">...</span>
          ) : error ? (
            <span className="text-red-600 font-medium">Unavailable</span>
          ) : networkStatus && networkStatus.device_count > 0 ? (
            <span className="font-semibold text-gray-700">
              {networkStatus.total_reported_peers}
            </span>
          ) : (
            <span className="text-gray-400 font-medium">Not reported</span>
          )}
        </div>

        <div className="flex justify-between items-center">
          <span>Packets Waiting</span>
          <span className="text-gray-400 font-medium">
            Not measured
          </span>
        </div>

        <div className="flex justify-between items-center">
          <span>Delivery Health</span>
          {deliveryHealthDisplay()}
        </div>
      </div>
    </div>
  );
}
