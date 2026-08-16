const nodes = [
  {
    id: "NODE-001",
    type: "Gateway",
    status: "Online",
    battery: "94%",
    peers: 8,
  },
  {
    id: "NODE-002",
    type: "Mobile Node",
    status: "Online",
    battery: "81%",
    peers: 5,
  },
  {
    id: "NODE-003",
    type: "Mobile Node",
    status: "Online",
    battery: "67%",
    peers: 7,
  },
  {
    id: "NODE-004",
    type: "Gateway",
    status: "Online",
    battery: "89%",
    peers: 11,
  },
  {
    id: "NODE-005",
    type: "Mobile Node",
    status: "Offline",
    battery: "23%",
    peers: 0,
  },
];

export default function NodeTable() {
  return (
    <div className="bg-white rounded-2xl shadow p-6">
      <div className="mb-6">
        <h2 className="text-xl font-bold">
          Network Nodes
        </h2>

        <p className="text-sm text-gray-500 mt-1">
          Current status of devices participating in the mesh
        </p>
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
            {nodes.map((node) => (
              <tr
                key={node.id}
                className="border-b last:border-0"
              >
                <td className="py-4 font-medium">
                  {node.id}
                </td>

                <td className="py-4">
                  {node.type}
                </td>

                <td className="py-4">
                  <span
                    className={`px-3 py-1 rounded-full text-xs font-medium ${
                      node.status === "Online"
                        ? "bg-green-100 text-green-700"
                        : "bg-gray-100 text-gray-600"
                    }`}
                  >
                    {node.status}
                  </span>
                </td>

                <td className="py-4">
                  {node.battery}
                </td>

                <td className="py-4">
                  {node.peers}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}