"use client";

import { useEffect, useState, useCallback } from "react";
import Link from "next/link";
import {
  Network,
  BarChart3,
  PackageSearch,
  History,
  Settings,
} from "lucide-react";

import MainLayout from "@/components/layout/MainLayout";
import MeshStatus from "@/components/dashboard/MeshStatus";
import GatewayStatus from "@/components/dashboard/GatewayStatus";
import AndroidAppAnalytics from "@/components/dashboard/AndroidAppAnalytics";
import { getBackendUrl } from "@/lib/api";

interface DashboardStats {
  total_sos: number;
  active_sos: number;
  packets_relayed: number;
  packets_delivered: number;
  packets_dropped: number;
  packet_loss: number;
}

interface PacketAnalytics {
  total_packets: number;
  delivered_packets: number;
  dropped_packets: number;
  packet_delivery_ratio: number;
  packet_drop_ratio: number;
}

export default function AdminPage() {
  const [dashStats, setDashStats] = useState<DashboardStats | null>(null);
  const [packetStats, setPacketStats] = useState<PacketAnalytics | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const fetchStats = useCallback(async () => {
    try {
      const [dashRes, packetRes] = await Promise.all([
        fetch(`${getBackendUrl()}/dashboard`, { cache: "no-store" }),
        fetch(`${getBackendUrl()}/packet-analytics`, { cache: "no-store" }),
      ]);

      const errors: string[] = [];

      if (dashRes.ok) {
        const d: DashboardStats = await dashRes.json();
        setDashStats(d);
      } else {
        setDashStats(null);
        errors.push(`dashboard HTTP ${dashRes.status}`);
      }

      if (packetRes.ok) {
        const p: PacketAnalytics = await packetRes.json();
        setPacketStats(p);
      } else {
        setPacketStats(null);
        errors.push(`packet-analytics HTTP ${packetRes.status}`);
      }

      if (errors.length > 0) {
        setError(`Unable to load some admin statistics (${errors.join(", ")}).`);
      } else {
        setError("");
      }
    } catch (err) {
      console.error("Admin stats fetch error:", err);
      setDashStats(null);
      setPacketStats(null);
      setError("Unable to load admin statistics from backend.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchStats();
    const interval = setInterval(fetchStats, 15000);
    return () => clearInterval(interval);
  }, [fetchStats]);

  const fmt = (n: number | undefined) =>
    n !== undefined ? n.toLocaleString() : "—";

  const deliveryRate =
    packetStats && packetStats.total_packets > 0
      ? ((packetStats.packet_delivery_ratio ?? 0) * 100).toFixed(1) + "%"
      : dashStats && dashStats.packets_relayed > 0
      ? (
          ((dashStats.packets_relayed - dashStats.packets_dropped) /
            dashStats.packets_relayed) *
          100
        ).toFixed(1) + "%"
      : "—";

  return (
    <MainLayout>
      <div className="space-y-8">

        {/* Heading */}
        <div>
          <h1 className="text-4xl font-bold">
            ResQNet Admin Dashboard
          </h1>

          <p className="text-gray-500 mt-2">
            System monitoring, network analytics and administration.
          </p>
        </div>

        {error && (
          <div className="bg-red-50 border border-red-200 rounded-xl p-4">
            <p className="text-red-600 text-sm font-medium">{error}</p>
          </div>
        )}

        {/* Admin Statistics */}
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-6">

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-sm text-gray-500">
              Packets Received
            </p>
            <p className="text-3xl font-bold mt-2 text-blue-600">
              {loading ? "..." : fmt(packetStats?.total_packets ?? dashStats?.packets_relayed)}
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-sm text-gray-500">
              Packets Delivered
            </p>
            <p className="text-3xl font-bold mt-2 text-purple-600">
              {loading ? "..." : fmt(packetStats?.delivered_packets ?? dashStats?.packets_delivered)}
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-sm text-gray-500">
              Packets Dropped
            </p>
            <p className="text-3xl font-bold mt-2 text-red-600">
              {loading ? "..." : fmt(packetStats?.dropped_packets ?? dashStats?.packets_dropped)}
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-sm text-gray-500">
              Delivery Rate
            </p>
            <p className="text-3xl font-bold mt-2 text-green-600">
              {loading ? "..." : deliveryRate}
            </p>
          </div>

        </div>

        {/* Network Status */}
        <div>
          <h2 className="text-2xl font-bold mb-4">
            Network Status
          </h2>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <MeshStatus />
            <GatewayStatus />
          </div>
        </div>

        {/* Administration */}
        <div>
          <h2 className="text-2xl font-bold mb-4">
            Administration
          </h2>

          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-5 gap-6">

            {/* Mesh Network */}
            <Link
              href="/admin/mesh"
              className="group bg-white rounded-2xl shadow p-6 hover:shadow-lg hover:-translate-y-1 transition-all"
            >
              <div className="w-12 h-12 rounded-xl bg-blue-50 flex items-center justify-center mb-4">
                <Network className="w-6 h-6 text-blue-600" />
              </div>

              <h3 className="text-lg font-semibold">
                Mesh Network
              </h3>

              <p className="text-sm text-gray-500 mt-2">
                Monitor mesh nodes, topology and peer connections.
              </p>
            </Link>

            {/* Analytics */}
            <Link
              href="/admin/analytics"
              className="group bg-white rounded-2xl shadow p-6 hover:shadow-lg hover:-translate-y-1 transition-all"
            >
              <div className="w-12 h-12 rounded-xl bg-purple-50 flex items-center justify-center mb-4">
                <BarChart3 className="w-6 h-6 text-purple-600" />
              </div>

              <h3 className="text-lg font-semibold">
                Analytics
              </h3>

              <p className="text-sm text-gray-500 mt-2">
                View packet and network performance analytics.
              </p>
            </Link>

            {/* Packet History */}
            <Link
              href="/admin/packets"
              className="group bg-white rounded-2xl shadow p-6 hover:shadow-lg hover:-translate-y-1 transition-all"
            >
              <div className="w-12 h-12 rounded-xl bg-orange-50 flex items-center justify-center mb-4">
                <PackageSearch className="w-6 h-6 text-orange-600" />
              </div>

              <h3 className="text-lg font-semibold">
                Packet History
              </h3>

              <p className="text-sm text-gray-500 mt-2">
                Monitor relayed and dropped packets.
              </p>
            </Link>

            {/* SOS History */}
            <Link
              href="/admin/history"
              className="group bg-white rounded-2xl shadow p-6 hover:shadow-lg hover:-translate-y-1 transition-all"
            >
              <div className="w-12 h-12 rounded-xl bg-red-50 flex items-center justify-center mb-4">
                <History className="w-6 h-6 text-red-600" />
              </div>

              <h3 className="text-lg font-semibold">
                SOS History
              </h3>

              <p className="text-sm text-gray-500 mt-2">
                Review previous emergency alerts.
              </p>
            </Link>

            {/* Settings */}
            <Link
              href="/settings"
              className="group bg-white rounded-2xl shadow p-6 hover:shadow-lg hover:-translate-y-1 transition-all"
            >
              <div className="w-12 h-12 rounded-xl bg-slate-100 flex items-center justify-center mb-4">
                <Settings className="w-6 h-6 text-slate-700" />
              </div>

              <h3 className="text-lg font-semibold">
                Settings
              </h3>

              <p className="text-sm text-gray-500 mt-2">
                Configure dashboard and system preferences.
              </p>
            </Link>

          </div>

          {/* Android App's Analytics - Distinct card inside the Administration section */}
          <div className="mt-6">
            <AndroidAppAnalytics />
          </div>
        </div>

      </div>
    </MainLayout>
  );
}