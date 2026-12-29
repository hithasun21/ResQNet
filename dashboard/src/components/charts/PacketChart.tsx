"use client";

import { useEffect, useState } from "react";
import { getBackendUrl } from "@/lib/api";
import {
  LineChart,
  Line,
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

interface DeliverySeriesPoint {
  bucket: string;
  label: string;
  timestamp_ms: number;
  delivered_packets: number;
}

interface PacketDeliverySeriesResponse {
  granularity: "hour" | "day";
  total_delivered: number;
  series: DeliverySeriesPoint[];
}

export default function PacketChart() {
  const [analytics, setAnalytics] = useState<PacketAnalytics | null>(null);
  const [series, setSeries] = useState<DeliverySeriesPoint[]>([]);
  const [granularity, setGranularity] = useState<"hour" | "day">("day");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;

    const fetchPacketAnalytics = async () => {
      try {
        const backendUrl = getBackendUrl();
        const [analyticsRes, seriesRes] = await Promise.all([
          fetch(`${backendUrl}/packet-analytics`, { cache: "no-store" }),
          fetch(`${backendUrl}/packet-delivery-series`, { cache: "no-store" }),
        ]);

        if (!analyticsRes.ok) {
          throw new Error(`Failed to fetch packet analytics (HTTP ${analyticsRes.status})`);
        }
        if (!seriesRes.ok) {
          throw new Error(`Failed to fetch delivery series (HTTP ${seriesRes.status})`);
        }

        const data: PacketAnalytics = await analyticsRes.json();
        const seriesData: PacketDeliverySeriesResponse = await seriesRes.json();

        if (!cancelled) {
          setAnalytics(data);
          setSeries(seriesData.series ?? []);
          setGranularity(seriesData.granularity ?? "day");
          setError("");
        }
      } catch (err) {
        console.error("Packet analytics error:", err);
        if (!cancelled) {
          setAnalytics(null);
          setSeries([]);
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
          Delivered Packets Over Time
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
          Delivered Packets Over Time
        </h2>

        <p className="text-red-500">
          {error || "No analytics data available."}
        </p>
      </div>
    );
  }

  return (
    <div className="bg-white rounded-xl shadow-md p-6">

      <h2 className="text-xl font-semibold mb-1">
        Delivered Packets Over Time
      </h2>
      <p className="text-xs text-gray-400 mb-6">
        Genuine delivered packets (<code className="bg-slate-100 px-1 rounded">status = SUCCESS</code>, excluding simulated rows) aggregated by {granularity === "hour" ? "hour" : "day"}
      </p>

      {series.length === 0 ? (
        <div className="h-[300px] flex items-center justify-center bg-slate-50 rounded-lg text-gray-500 text-sm">
          No delivered packet records available yet.
        </div>
      ) : (
        <ResponsiveContainer width="100%" height={300}>
          <LineChart data={series} margin={{ top: 10, right: 20, left: 0, bottom: 10 }}>

            <CartesianGrid strokeDasharray="3 3" />

            <XAxis
              dataKey="label"
              tick={{ fontSize: 12 }}
              minTickGap={20}
            />

            <YAxis
              allowDecimals={false}
              tick={{ fontSize: 12 }}
              label={{
                value: "Delivered Packets",
                angle: -90,
                position: "insideLeft",
                style: { fontSize: 12, fill: "#6b7280" },
              }}
            />

            <Tooltip
              formatter={(value) => [value, "Delivered Packets"]}
              labelFormatter={(label) => `Time: ${label}`}
            />

            <Line
              type="monotone"
              dataKey="delivered_packets"
              name="Delivered Packets"
              stroke="#16a34a"
              strokeWidth={2.5}
              dot={{ r: 4, fill: "#16a34a" }}
              activeDot={{ r: 6 }}
            />

          </LineChart>
        </ResponsiveContainer>
      )}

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
