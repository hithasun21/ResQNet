export default function NodeTable() {
  return (
    <div className="bg-white rounded-2xl shadow p-6">
      <div className="mb-6 flex justify-between items-center">
        <div>
          <h2 className="text-xl font-bold">
            Network Nodes
          </h2>

          <p className="text-sm text-gray-500 mt-1">
            Status of devices participating in the mesh
          </p>
        </div>

        <span className="px-3 py-1 bg-amber-50 text-amber-700 border border-amber-200 rounded-full text-xs font-medium">
          Central Registry: Not available
        </span>
      </div>

      <div className="overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="border-b text-left text-gray-500">
              <th className="pb-3">Node ID</th>
              <th className="pb-3">Type</th>
              <th className="pb-3">Status</th>
              <th className="pb-3">Battery</th>
              <th className="pb-3">Peers</th>
            </tr>
          </thead>

          <tbody>
            <tr>
              <td colSpan={5} className="py-8 text-center text-gray-500">
                <p className="font-medium text-gray-600">No central node records registered</p>
                <p className="text-xs text-gray-400 mt-1">
                  Individual handsets participate in ad-hoc P2P forwarding. Continuous heartbeat telemetry is not collected by the central backend.
                </p>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  );
}