"use client";

import { useEffect, useState } from "react";
import { getBackendUrl } from "@/lib/api";
import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  ResponsiveContainer,
  CartesianGrid,
} from "recharts";

interface PacketAnalytics {
  total_packets: number;
  delivered_packets: number;
  dropped_packets: number;
  packet_delivery_ratio: number;
  packet_drop_ratio: number;
}

export default function PacketChart() {
  const [analytics, setAnalytics] = useState<PacketAnalytics | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;

    const fetchPacketAnalytics = async () => {
      try {
        const response = await fetch(
          `${getBackendUrl()}/packet-analytics`,
          { cache: "no-store" }
        );

        if (!response.ok) {
          throw new Error(`Failed to fetch packet analytics (HTTP ${response.status})`);
        }

        const data: PacketAnalytics = await response.json();

        if (!cancelled) {
          setAnalytics(data);
          setError("");
        }
      } catch (err) {
        console.error("Packet analytics error:", err);
        if (!cancelled) {
          setAnalytics(null);
          setError("Unable to load packet analytics.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    fetchPacketAnalytics();
    const interval = setInterval(fetchPacketAnalytics, 15000);
    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, []);

  if (loading) {
    return (
      <div className="bg-white rounded-xl shadow-md p-6">
        <h2 className="text-xl font-semibold mb-4">
          Packet Activity
        </h2>

        <p className="text-gray-500">
          Loading packet analytics...
        </p>
      </div>
    );
  }

  if (error || !analytics) {
    return (
      <div className="bg-white rounded-xl shadow-md p-6">
        <h2 className="text-xl font-semibold mb-4">
          Packet Activity
        </h2>

        <p className="text-red-500">
          {error || "No analytics data available."}
        </p>
      </div>
    );
  }

  const chartData = [
    {
      name: "Total",
      packets: analytics.total_packets,
    },
    {
      name: "Delivered",
      packets: analytics.delivered_packets,
    },
    {
      name: "Dropped",
      packets: analytics.dropped_packets,
    },
  ];

  return (
    <div className="bg-white rounded-xl shadow-md p-6">

      <h2 className="text-xl font-semibold mb-1">
        Packet Activity
      </h2>
      <p className="text-xs text-gray-400 mb-6">
        Final delivery outcomes (SUCCESS + DROPPED) from{" "}
        <code className="bg-slate-100 px-1 rounded">GET /packet-analytics</code>
      </p>

      <ResponsiveContainer width="100%" height={300}>
        <BarChart data={chartData}>

          <CartesianGrid strokeDasharray="3 3" />

          <XAxis dataKey="name" />

          <YAxis />

          <Tooltip />

          <Bar
            dataKey="packets"
            fill="#2563eb"
            radius={[6, 6, 0, 0]}
          />

        </BarChart>
      </ResponsiveContainer>

      <div className="grid grid-cols-2 gap-4 mt-6">

        <div className="bg-slate-50 rounded-lg p-4">
          <p className="text-sm text-gray-500">
            Delivery Ratio
          </p>

          <p className="text-2xl font-bold text-green-600">
            {analytics.total_packets > 0
              ? (analytics.packet_delivery_ratio * 100).toFixed(2) + "%"
              : "No traffic"}
          </p>
        </div>

        <div className="bg-slate-50 rounded-lg p-4">
          <p className="text-sm text-gray-500">
            Drop Ratio
          </p>

          <p className="text-2xl font-bold text-red-600">
            {analytics.total_packets > 0
              ? (analytics.packet_drop_ratio * 100).toFixed(2) + "%"
              : "No traffic"}
          </p>
        </div>

      </div>

    </div>
  );
}