const nodes = [
  { id: "NODE-001", type: "Gateway" },
  { id: "NODE-002", type: "Node" },
  { id: "NODE-003", type: "Node" },
  { id: "NODE-004", type: "Gateway" },
  { id: "NODE-005", type: "Node" },
];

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

      <div className="relative min-h-[280px] bg-gray-50 rounded-xl p-8">
        <div className="flex flex-wrap items-center justify-center gap-8">
          {nodes.map((node) => (
            <div
              key={node.id}
              className="flex flex-col items-center"
            >
              <div
                className={`w-16 h-16 rounded-full flex items-center justify-center text-white font-bold shadow ${
                  node.type === "Gateway"
                    ? "bg-blue-600"
                    : "bg-green-600"
                }`}
              >
                {node.type === "Gateway" ? "GW" : "N"}
              </div>

              <p className="text-sm font-medium mt-2">
                {node.id}
              </p>

              <p className="text-xs text-gray-500">
                {node.type}
              </p>
            </div>
          ))}
        </div>

        <div className="mt-8 text-center text-xs text-gray-400">
          Nodes communicate through peer-to-peer mesh links
        </div>
      </div>
    </div>
  );
}