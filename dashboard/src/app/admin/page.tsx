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

export default function AdminPage() {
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

        {/* Admin Statistics */}
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-6">

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-sm text-gray-500">
              Packets Received
            </p>

            <p className="text-3xl font-bold mt-2 text-blue-600">
              15,842
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-sm text-gray-500">
              Packets Relayed
            </p>

            <p className="text-3xl font-bold mt-2 text-purple-600">
              12,486
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-sm text-gray-500">
              Packets Dropped
            </p>

            <p className="text-3xl font-bold mt-2 text-red-600">
              426
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-sm text-gray-500">
              Delivery Rate
            </p>

            <p className="text-3xl font-bold mt-2 text-green-600">
              96.8%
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
        </div>

      </div>
    </MainLayout>
  );
}