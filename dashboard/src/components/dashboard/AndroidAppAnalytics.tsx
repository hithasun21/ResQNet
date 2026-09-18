"use client";

import Link from "next/link";
import { Smartphone, ArrowRight } from "lucide-react";

export default function AndroidAppAnalytics() {
  return (
    <Link
      href="/admin/android-analytics"
      className="group bg-white rounded-2xl shadow p-6 hover:shadow-lg hover:-translate-y-1 transition-all block border border-gray-100 hover:border-emerald-200"
    >
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="flex items-start sm:items-center gap-4">
          <div className="w-12 h-12 rounded-xl bg-emerald-50 flex items-center justify-center group-hover:bg-emerald-100 transition-colors flex-shrink-0">
            <Smartphone className="w-6 h-6 text-emerald-600" />
          </div>
          <div>
            <div className="flex items-center gap-2">
              <h3 className="text-lg font-semibold text-gray-900 group-hover:text-emerald-700 transition-colors">
                Android App&apos;s Analytics
              </h3>
              <span className="px-2.5 py-0.5 rounded-full text-xs font-medium bg-emerald-50 text-emerald-700 border border-emerald-200">
                Mobile Telemetry
              </span>
            </div>
            <p className="text-sm text-gray-500 mt-1 max-w-2xl">
              Operational diagnostics and network telemetry migrated from the Android handset — drill down into Packet Logs, SOS Packet History, and Android Mesh Network state.
            </p>
          </div>
        </div>

        <div className="flex items-center gap-2 text-sm font-semibold text-emerald-600 group-hover:text-emerald-700 sm:self-center self-end">
          <span>Open Analytics</span>
          <ArrowRight className="w-4 h-4 group-hover:translate-x-1 transition-transform" />
        </div>
      </div>
    </Link>
  );
}
