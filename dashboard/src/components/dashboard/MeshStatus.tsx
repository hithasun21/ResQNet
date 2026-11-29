"use client";

import { useEffect, useState } from "react";
import { getBackendUrl } from "@/lib/api";

interface PacketAnalytics {
  total_packets: number;
  delivered_packets: number;
  dropped_packets: number;
  packet_delivery_ratio: number;
}

export default function MeshStatus() {
  const [analytics, setAnalytics] = useState<PacketAnalytics | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;

    const fetchAnalytics = async () => {
      try {
        const res = await fetch(`${getBackendUrl()}/packet-analytics`, {
          cache: "no-store",
        });
        if (!res.ok) {
          throw new Error(`Packet analytics API returned HTTP ${res.status}`);
        }
        const data: PacketAnalytics = await res.json();
        if (!cancelled) {
          setAnalytics(data);
          setError("");
        }
      } catch (err) {
        console.error("MeshStatus fetch error:", err);
        if (!cancelled) {
          setAnalytics(null);
          setError("Unable to load mesh delivery health from backend.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    fetchAnalytics();
    const interval = setInterval(fetchAnalytics, 15000);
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
          <span>Connected Nodes</span>
          <span className="text-gray-400 font-medium">
            Not available
          </span>
        </div>

        <div className="flex justify-between items-center">
          <span>Gateway Devices</span>
          <span className="text-gray-400 font-medium">
            Not available
          </span>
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