"use client";

import { useCallback, useEffect, useState } from "react";

import MainLayout from "@/components/layout/MainLayout";
import StatusCard from "@/components/dashboard/StatusCard";
import RecentAlerts from "@/components/dashboard/RecentAlerts";
import LiveMap from "@/components/map/LiveMap";
import { getDashboardData } from "@/lib/api";

interface DashboardData {
  active_sos: number;
  total_sos: number;
  packets_relayed: number;
  packets_delivered: number;
  packets_dropped: number;
  packet_loss: number;
}

export default function Home() {
  const [dashboardData, setDashboardData] =
    useState<DashboardData | null>(null);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const fetchDashboardData = useCallback(async () => {
    try {
      setError("");

      const data = await getDashboardData();

      setDashboardData(data);
    } catch (err) {
      console.error("Dashboard API error:", err);

      setError(
        "Unable to connect to the ResQNet backend. Check the backend URL in Settings."
      );
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchDashboardData();

    const interval = setInterval(() => {
      fetchDashboardData();
    }, 10000);

    return () => {
      clearInterval(interval);
    };
  }, [fetchDashboardData]);

  return (
    <MainLayout>
      <div className="space-y-8">

        {/* Header */}
        <div>
          <h1 className="text-4xl font-bold">
            Disaster Response Dashboard
          </h1>

          <p className="text-gray-500 mt-2">
            Live monitoring of the ResQNet Emergency Network
          </p>
        </div>

        {/* Backend Error */}
        {error && (
          <div className="bg-red-50 border border-red-200 rounded-xl p-4">
            <p className="text-red-600 font-medium">
              Backend Connection Error
            </p>

            <p className="text-red-500 text-sm mt-1">
              {error}
            </p>
          </div>
        )}

        {/* Emergency Statistics */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">

          <StatusCard
            title="Active SOS"
            value={
              loading
                ? "..."
                : dashboardData
                ? dashboardData.active_sos.toString()
                : "0"
            }
            color="text-red-600"
          />

          <StatusCard
            title="Packets Relayed"
            value={
              loading
                ? "..."
                : dashboardData
                ? dashboardData.packets_relayed.toLocaleString()
                : "0"
            }
            color="text-purple-600"
          />

        </div>

        {/* Live Disaster Map */}
        <LiveMap />

        {/* Recent Emergency Alerts */}
        <div>
          <RecentAlerts />
        </div>

      </div>
    </MainLayout>
  );
}
