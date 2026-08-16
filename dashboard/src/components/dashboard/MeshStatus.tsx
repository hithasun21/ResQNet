export default function MeshStatus() {
  return (
    <div className="bg-white rounded-2xl shadow p-6">

      <h2 className="text-2xl font-bold mb-6">
        Mesh Network Status
      </h2>

      <div className="space-y-4">

        <div className="flex justify-between">
          <span>Connected Nodes</span>
          <span className="font-bold text-green-600">
            127
          </span>
        </div>

        <div className="flex justify-between">
          <span>Gateway Devices</span>
          <span className="font-bold text-blue-600">
            9
          </span>
        </div>

        <div className="flex justify-between">
          <span>Packets Waiting</span>
          <span className="font-bold text-orange-500">
            34
          </span>
        </div>

        <div className="flex justify-between">
          <span>Network Health</span>
          <span className="font-bold text-green-600">
            Excellent
          </span>
        </div>

      </div>

    </div>
  );
}