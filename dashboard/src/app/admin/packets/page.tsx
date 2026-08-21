import MainLayout from "@/components/layout/MainLayout";

const packets = [
  {
    id: "PKT-001",
    source: "NODE-01",
    destination: "GATEWAY-01",
    hops: 3,
    ttl: 42,
    status: "Relayed",
  },
  {
    id: "PKT-002",
    source: "NODE-04",
    destination: "NODE-07",
    hops: 2,
    ttl: 38,
    status: "Relayed",
  },
  {
    id: "PKT-003",
    source: "NODE-02",
    destination: "GATEWAY-01",
    hops: 4,
    ttl: 0,
    status: "Dropped",
  },
  {
    id: "PKT-004",
    source: "NODE-08",
    destination: "GATEWAY-01",
    hops: 3,
    ttl: 29,
    status: "Relayed",
  },
  {
    id: "PKT-005",
    source: "NODE-11",
    destination: "NODE-15",
    hops: 5,
    ttl: 21,
    status: "Dropped",
  },
];

export default function PacketHistoryPage() {
  return (
    <MainLayout>
      <div className="space-y-8">

        {/* Heading */}
        <div>
          <h1 className="text-4xl font-bold">
            Packet History
          </h1>

          <p className="text-gray-500 mt-2">
            Monitor packet transmission, relay activity and dropped packets.
          </p>
        </div>

        {/* Summary Cards */}
        <div className="grid grid-cols-1 md:grid-cols-3 gap-6">

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-gray-500">
              Total Packets
            </p>

            <p className="text-3xl font-bold mt-2">
              15,842
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-gray-500">
              Relayed
            </p>

            <p className="text-3xl font-bold mt-2 text-green-600">
              12,486
            </p>
          </div>

          <div className="bg-white rounded-2xl shadow p-6">
            <p className="text-gray-500">
              Dropped
            </p>

            <p className="text-3xl font-bold mt-2 text-red-600">
              426
            </p>
          </div>

        </div>

        {/* Packet Table */}
        <div className="bg-white rounded-2xl shadow overflow-hidden">

          <div className="p-6 border-b">
            <h2 className="text-xl font-semibold">
              Recent Packet Activity
            </h2>
          </div>

          <div className="overflow-x-auto">

            <table className="w-full text-left">

              <thead className="bg-slate-100">
                <tr>
                  <th className="px-6 py-4">Packet ID</th>
                  <th className="px-6 py-4">Source</th>
                  <th className="px-6 py-4">Destination</th>
                  <th className="px-6 py-4">Hops</th>
                  <th className="px-6 py-4">TTL</th>
                  <th className="px-6 py-4">Status</th>
                </tr>
              </thead>

              <tbody>

                {packets.map((packet) => (
                  <tr
                    key={packet.id}
                    className="border-t hover:bg-slate-50"
                  >
                    <td className="px-6 py-4 font-medium">
                      {packet.id}
                    </td>

                    <td className="px-6 py-4">
                      {packet.source}
                    </td>

                    <td className="px-6 py-4">
                      {packet.destination}
                    </td>

                    <td className="px-6 py-4">
                      {packet.hops}
                    </td>

                    <td className="px-6 py-4">
                      {packet.ttl}
                    </td>

                    <td className="px-6 py-4">
                      <span
                        className={`px-3 py-1 rounded-full text-sm font-medium ${
                          packet.status === "Relayed"
                            ? "bg-green-100 text-green-700"
                            : "bg-red-100 text-red-700"
                        }`}
                      >
                        {packet.status}
                      </span>
                    </td>
                  </tr>
                ))}

              </tbody>

            </table>

          </div>

        </div>

      </div>
    </MainLayout>
  );
}