"use client";

import Link from "next/link";
import MainLayout from "@/components/layout/MainLayout";
import {
  ArrowLeft,
  PackageSearch,
  History,
  Wifi,
  Smartphone,
  ArrowRight,
} from "lucide-react";

export default function AndroidAnalyticsHubPage() {
  return (
    <MainLayout>
      <div className="space-y-8">
        {/* Back navigation */}
        <div>
          <Link
            href="/admin"
            className="inline-flex items-center gap-2 text-sm text-gray-500 hover:text-gray-900 transition-colors"
          >
            <ArrowLeft className="w-4 h-4" />
            Back to Administration
          </Link>
        </div>

        {/* Page Header */}
        <div className="flex items-center gap-4">
          <div className="w-12 h-12 rounded-2xl bg-emerald-50 flex items-center justify-center flex-shrink-0">
            <Smartphone className="w-6 h-6 text-emerald-600" />
          </div>
          <div>
            <h1 className="text-3xl font-bold text-gray-900">
              Android App&apos;s Analytics
            </h1>
            <p className="text-gray-500 mt-1">
              Handset-level operational telemetry and ad-hoc communication diagnostics migrated from the Android application.
            </p>
          </div>
        </div>

        {/* Three Drill-Down Cards */}
        <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
          {/* Card 1: Packet Logs */}
          <Link
            href="/admin/android-analytics/logs"
            className="group bg-white rounded-2xl shadow p-6 hover:shadow-lg hover:-translate-y-1 transition-all border border-gray-100 hover:border-blue-200 flex flex-col justify-between"
          >
            <div>
              <div className="w-12 h-12 rounded-xl bg-blue-50 flex items-center justify-center mb-4 group-hover:bg-blue-100 transition-colors">
                <PackageSearch className="w-6 h-6 text-blue-600" />
              </div>

              <h2 className="text-xl font-bold text-gray-900 group-hover:text-blue-600 transition-colors">
                Packet Logs
              </h2>

              <p className="text-sm text-gray-500 mt-2 leading-relaxed">
                Inspect relayed, delivered, and dropped packet metrics captured during store-and-forward transmissions from handset analytics.
              </p>
            </div>

            <div className="mt-6 pt-4 border-t border-gray-50 flex items-center justify-between text-sm font-semibold text-blue-600">
              <span>View Packet Logs</span>
              <ArrowRight className="w-4 h-4 group-hover:translate-x-1 transition-transform" />
            </div>
          </Link>

          {/* Card 2: Packet History */}
          <Link
            href="/admin/android-analytics/history"
            className="group bg-white rounded-2xl shadow p-6 hover:shadow-lg hover:-translate-y-1 transition-all border border-gray-100 hover:border-purple-200 flex flex-col justify-between"
          >
            <div>
              <div className="w-12 h-12 rounded-xl bg-purple-50 flex items-center justify-center mb-4 group-hover:bg-purple-100 transition-colors">
                <History className="w-6 h-6 text-purple-600" />
              </div>

              <h2 className="text-xl font-bold text-gray-900 group-hover:text-purple-600 transition-colors">
                Packet History
              </h2>

              <p className="text-sm text-gray-500 mt-2 leading-relaxed">
                Review emergency SOS alerts dispatched by handsets, including risk scores, priority tiers, acoustic voice triggers, and GPS coordinates.
              </p>
            </div>

            <div className="mt-6 pt-4 border-t border-gray-50 flex items-center justify-between text-sm font-semibold text-purple-600">
              <span>View Packet History</span>
              <ArrowRight className="w-4 h-4 group-hover:translate-x-1 transition-transform" />
            </div>
          </Link>

          {/* Card 3: Android Mesh Network */}
          <Link
            href="/admin/android-analytics/mesh"
            className="group bg-white rounded-2xl shadow p-6 hover:shadow-lg hover:-translate-y-1 transition-all border border-gray-100 hover:border-teal-200 flex flex-col justify-between"
          >
            <div>
              <div className="w-12 h-12 rounded-xl bg-teal-50 flex items-center justify-center mb-4 group-hover:bg-teal-100 transition-colors">
                <Wifi className="w-6 h-6 text-teal-600" />
              </div>

              <h2 className="text-xl font-bold text-gray-900 group-hover:text-teal-600 transition-colors">
                Android Mesh Network
              </h2>

              <p className="text-sm text-gray-500 mt-2 leading-relaxed">
                Inspect handset mesh state, Wi-Fi Direct peer discovery, gateway designation, and discovered peer nodes from the Android Mesh tab.
              </p>
            </div>

            <div className="mt-6 pt-4 border-t border-gray-50 flex items-center justify-between text-sm font-semibold text-teal-600">
              <span>View Android Mesh</span>
              <ArrowRight className="w-4 h-4 group-hover:translate-x-1 transition-transform" />
            </div>
          </Link>
        </div>
      </div>
    </MainLayout>
  );
}
