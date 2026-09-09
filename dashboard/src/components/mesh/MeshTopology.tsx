export default function MeshTopology() {
  return (
    <div className="bg-white rounded-2xl shadow p-6">
      <div className="mb-6">
        <h2 className="text-xl font-bold">
          Mesh Network Topology
        </h2>

        <p className="text-sm text-gray-500 mt-1">
          Connected nodes and gateway devices
        </p>
      </div>

      <div className="min-h-[220px] bg-gray-50 rounded-xl p-8 flex flex-col items-center justify-center text-center">
        <div className="w-12 h-12 rounded-full bg-slate-200 flex items-center justify-center text-slate-500 font-bold mb-3">
          N/A
        </div>

        <p className="text-base font-semibold text-gray-700">
          Topology Telemetry Not Available
        </p>

        <p className="text-sm text-gray-500 mt-1 max-w-md">
          Live device-to-device peer links operate locally via Wi-Fi Direct on Android handsets without reporting full network graphs to the central cloud backend.
        </p>

        <div className="mt-4 px-3 py-1 bg-slate-100 rounded-full text-xs font-medium text-slate-600">
          Mesh peer discovery managed on local handsets
        </div>
      </div>
    </div>
  );
}