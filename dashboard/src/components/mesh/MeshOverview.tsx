"use client";

import { useEffect, useState } from "react";
import { getBackendUrl } from "@/lib/api";
import {
  Send,
  CheckCircle,
  XCircle,
  Activity,
} from "lucide-react";

interface LivePacketStats {
  sent: number;
  delivered: number;
  dropped: number;
  packet_loss: number;
}

export default function MeshOverview() {
  const [stats, setStats] = useState<LivePacketStats | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;

    const fetchLivePackets = async () => {
      try {
        const response = await fetch(
          `${getBackendUrl()}/live-packets`,
          { cache: "no-store" }
        );

        if (!response.ok) {
          throw new Error(`Failed to fetch live packet statistics (HTTP ${response.status})`);
        }

        const data: LivePacketStats = await response.json();

        if (!cancelled) {
          setStats(data);
          setError("");
        }
      } catch (err) {
        console.error("Live packet error:", err);
        if (!cancelled) {
          setStats(null);
          setError("Unable to load mesh network statistics.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    fetchLivePackets();
    const interval = setInterval(fetchLivePackets, 15000);
    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, []);

  if (loading) {
    return (
      <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-6">
        {[1, 2, 3, 4].map((item) => (
          <div
            key={item}
            className="bg-white rounded-2xl shadow p-6"
          >
            <p className="text-gray-500">
              Loading...
            </p>
          </div>
        ))}
      </div>
    );
  }

  if (error || !stats) {
    return (
      <div className="bg-white rounded-2xl shadow p-6">
        <p className="text-red-500">
          {error || "No mesh statistics available."}
        </p>
      </div>
    );
  }

  const deliveryHealth =
    stats.sent > 0 ? `${(100 - stats.packet_loss).toFixed(1)}%` : "No traffic";

  const cards = [
    {
      title: "Packets Sent",
      value: stats.sent.toLocaleString(),
      description: "Packets recorded in network metrics",
      icon: Send,
      color: "text-blue-600",
    },
    {
      title: "Packets Delivered",
      value: stats.delivered.toLocaleString(),
      description: "Packets successfully delivered",
      icon: CheckCircle,
      color: "text-green-600",
    },
    {
      title: "Packets Dropped",
      value: stats.dropped.toLocaleString(),
      description: "Packets dropped or expired",
      icon: XCircle,
      color: "text-red-600",
    },
    {
      title: "Delivery Health",
      value: deliveryHealth,
      description: "Based on recorded packet delivery ratio",
      icon: Activity,
      color: "text-purple-600",
    },
  ];

  return (
    <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-6">
      {cards.map((card) => {
        const Icon = card.icon;

        return (
          <div
            key={card.title}
            className="bg-white rounded-2xl shadow p-6"
          >
            <div className="flex items-center justify-between">

              <div>
                <p className="text-sm text-gray-500">
                  {card.title}
                </p>

                <p className="text-3xl font-bold mt-2">
                  {card.value}
                </p>
              </div>

              <Icon
                className={`w-8 h-8 ${card.color}`}
              />

            </div>

            <p className="text-xs text-gray-400 mt-4">
              {card.description}
            </p>
          </div>
        );
      })}
    </div>
  );
}