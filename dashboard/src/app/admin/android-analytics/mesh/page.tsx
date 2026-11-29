"use client";

import Link from "next/link";
import MainLayout from "@/components/layout/MainLayout";
import {
  ArrowLeft,
  Wifi,
  Radio,
  Share2,
  AlertTriangle,
  ShieldCheck,
  Info,
} from "lucide-react";

export default function AndroidMeshNetworkViewPage() {

  return (
    <MainLayout>
      <div className="space-y-8">
        {/* Back navigation */}
        <div>
          <Link
            href="/admin/android-analytics"
            className="inline-flex items-center gap-2 text-sm text-gray-500 hover:text-gray-900 transition-colors"
          >
            <ArrowLeft className="w-4 h-4" />
            Back to Android App&apos;s Analytics
          </Link>
        </div>

        {/* Header */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <div className="w-12 h-12 rounded-xl bg-teal-50 flex items-center justify-center flex-shrink-0">
              <Wifi className="w-6 h-6 text-teal-600" />
            </div>
            <div>
              <h1 className="text-3xl font-bold text-gray-900">
                Android Mesh Network
              </h1>
              <p className="text-gray-500 mt-1">
                Handset mesh topology, Wi-Fi Direct peer discovery, and node reliability from the Android Mesh Network tab.
              </p>
            </div>
          </div>

          <span className="px-3 py-1 bg-amber-50 text-amber-700 border border-amber-200 rounded-full text-xs font-medium self-start sm:self-auto">
            Device-Local Only
          </span>
        </div>

        {/* Prominent Architectural Limitation Banner */}
        <div className="bg-amber-50 border border-amber-200 rounded-2xl p-5 flex items-start gap-4">
          <AlertTriangle className="w-5 h-5 text-amber-600 mt-0.5 flex-shrink-0" />
          <div className="text-sm text-amber-900 space-y-1.5">
            <p className="font-semibold text-amber-950">
              Device-Local Wi-Fi Direct Topology (Honest Architecture Notice)
            </p>
            <p className="text-amber-800 leading-relaxed text-xs">
              In the ResQNet mobile implementation, Wi-Fi Direct peer discovery (via Android&apos;s{" "}
              <code className="bg-amber-100/80 px-1 py-0.5 rounded font-mono text-[11px]">WifiP2pManager</code>), peer MAC addresses,
              signal strengths, and the active forwarder mesh state (<code className="bg-amber-100/80 px-1 py-0.5 rounded font-mono text-[11px]">ConnectionState</code>)
              are strictly managed <strong>on physical handset devices</strong>. Handsets discover and forward packets ad-hoc via store-and-forward DTN
              without requiring continuous cellular or internet connectivity.
            </p>
            <p className="text-amber-800 leading-relaxed text-xs">
              Because handsets operate in disaster-zone off-grid scenarios, continuous live telemetry of discovered peer names is stored in the handset&apos;s local Room SQLite database (
              <code className="bg-amber-100/80 px-1 py-0.5 rounded font-mono text-[11px]">node_devices</code>) rather than streamed in real time to the central cloud backend.
              To monitor live discovered peer nodes in real time, view the <strong>Mesh Network</strong> tab directly on an active Android handset.
            </p>
          </div>
        </div>

        {/* Handset Connection State Cards — Unavailable centrally */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-6">
          <div className="bg-white rounded-2xl shadow p-6 border border-gray-100">
            <div className="flex items-center gap-2 text-xs font-semibold text-gray-500 uppercase tracking-wider mb-2">
              <Radio className="w-4 h-4 text-teal-600" />
              Mesh Active State
            </div>
            <p className="text-xl font-bold text-gray-500">
              Unavailable (Device-Local)
            </p>
            <p className="text-xs text-gray-400 mt-1">
              Central backend does not collect handset <code className="font-mono text-[11px]">isMeshActive</code> telemetry
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6 border border-gray-100">
            <div className="flex items-center gap-2 text-xs font-semibold text-gray-500 uppercase tracking-wider mb-2">
              <ShieldCheck className="w-4 h-4 text-blue-600" />
              Gateway Role
            </div>
            <p className="text-xl font-bold text-gray-500">
              Unavailable (Device-Local)
            </p>
            <p className="text-xs text-gray-400 mt-1">
              Central backend does not collect handset <code className="font-mono text-[11px]">isGatewayNode</code> telemetry
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6 border border-gray-100">
            <div className="flex items-center gap-2 text-xs font-semibold text-gray-500 uppercase tracking-wider mb-2">
              <Share2 className="w-4 h-4 text-purple-600" />
              Active Handset Peers
            </div>
            <p className="text-xl font-bold text-gray-500">
              Unavailable (Device-Local)
            </p>
            <p className="text-xs text-gray-400 mt-1">
              Central backend does not collect handset <code className="font-mono text-[11px]">meshPeerCount</code> telemetry
            </p>
          </div>
        </div>

        {/* Discovered Wi-Fi Direct Nodes — unavailable centrally */}
        <div className="bg-white rounded-2xl shadow p-6 border border-gray-100">
          <div className="flex items-center justify-between mb-4">
            <div>
              <h2 className="text-lg font-semibold text-gray-900">
                Discovered Mesh Nodes (Handset <code className="text-xs bg-slate-100 px-1.5 py-0.5 rounded font-mono text-slate-700">node_devices</code>)
              </h2>
              <p className="text-xs text-gray-500 mt-0.5">
                Wi-Fi Direct peer handsets identified and scored by local Android mesh nodes
              </p>
            </div>
            <span className="text-xs text-amber-700 bg-amber-50 border border-amber-200 px-2.5 py-1 rounded-full font-medium">
              Device-Local Telemetry
            </span>
          </div>

          <div className="py-12 text-center text-gray-500 bg-slate-50/50 rounded-xl border border-dashed border-gray-200">
            <Wifi className="w-8 h-8 text-gray-400 mx-auto mb-2 opacity-60" />
            <p className="font-medium text-gray-700">No remote handset nodes reported to cloud</p>
            <p className="text-xs text-gray-400 mt-1 max-w-lg mx-auto leading-relaxed">
              Handsets store discovered peers in their local Room database (<code className="font-mono text-[11px]">node_devices</code>).
              Because handsets route via off-grid Wi-Fi Direct, peer heartbeats are not streamed to the central cloud.
              Physical peer discovery is visible on the Android handset in the <strong>Mesh Network</strong> tab.
            </p>
          </div>
        </div>

        {/* Technical Architecture Contract Reference */}
        <div className="bg-slate-50 rounded-2xl p-6 border border-slate-200">
          <div className="flex items-center gap-2 mb-3">
            <Info className="w-4 h-4 text-slate-600" />
            <h3 className="text-sm font-semibold text-slate-800">
              Android Mesh Implementation Architecture Contract
            </h3>
          </div>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4 text-xs text-slate-600">
            <div className="bg-white p-4 rounded-xl border border-slate-200/80">
              <p className="font-semibold text-slate-800 mb-1">Handset Entity: <code className="font-mono text-teal-700">NodeDeviceEntity</code></p>
              <ul className="list-disc pl-4 space-y-1 text-slate-600">
                <li><code className="font-mono">deviceId</code>, <code className="font-mono">deviceName</code>, <code className="font-mono">macAddress</code></li>
                <li><code className="font-mono">isGateway: Boolean</code> (designates node role)</li>
                <li><code className="font-mono">signalStrength: Int</code> (0–100%)</li>
                <li><code className="font-mono">reliabilityScore: Float</code> (delivery success weighting)</li>
                <li>Table: <code className="font-mono">node_devices</code> in handset Room SQLite</li>
              </ul>
            </div>
            <div className="bg-white p-4 rounded-xl border border-slate-200/80">
              <p className="font-semibold text-slate-800 mb-1">Runtime State: <code className="font-mono text-teal-700">ConnectionState</code></p>
              <ul className="list-disc pl-4 space-y-1 text-slate-600">
                <li><code className="font-mono">isMeshActive: Boolean</code> (Wi-Fi Direct P2P radio active)</li>
                <li><code className="font-mono">isGatewayNode: Boolean</code> (uplink bridge established)</li>
                <li><code className="font-mono">meshPeerCount: Int</code> (negotiated active P2P peers)</li>
                <li>Managed by: <code className="font-mono">MeshCommunicationService.kt</code></li>
              </ul>
            </div>
          </div>
        </div>
      </div>
    </MainLayout>
  );
}
