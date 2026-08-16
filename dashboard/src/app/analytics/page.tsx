import MainLayout from "@/components/layout/MainLayout";
import PacketChart from "@/components/charts/PacketChart";

const metrics = [
  {
    title: "Packets Received",
    value: "15,842",
    description: "Total packets received by the network",
    color: "text-blue-600",
  },
  {
    title: "Packets Relayed",
    value: "12,486",
    description: "Packets successfully forwarded",
    color: "text-purple-600",
  },
  {
    title: "Packets Dropped",
    value: "426",
    description: "Packets that failed to reach the next node",
    color: "text-red-600",
  },
  {
    title: "Delivery Rate",
    value: "96.8%",
    description: "Overall packet delivery success",
    color: "text-green-600",
  },
];

const networkMetrics = [
  {
    title: "Average Hop Count",
    value: "3.2",
    description: "Average number of nodes traversed",
  },
  {
    title: "Average Relay Time",
    value: "1.8s",
    description: "Average packet forwarding delay",
  },
  {
    title: "Active Routes",
    value: "64",
    description: "Currently available mesh routes",
  },
  {
    title: "Network Uptime",
    value: "99.2%",
    description: "Mesh availability during monitoring",
  },
];

export default function AnalyticsPage() {
  return (
    <MainLayout>
      <div className="space-y-8">

        {/* Header */}
        <div>
          <h1 className="text-4xl font-bold">
            Network Analytics
          </h1>

          <p className="text-gray-500 mt-2">
            Monitor packet transmission, relay performance,
            and overall ResQNet network efficiency.
          </p>
        </div>

        {/* Main Statistics */}
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-6">
          {metrics.map((metric) => (
            <div
              key={metric.title}
              className="bg-white rounded-2xl shadow p-6"
            >
              <p className="text-sm text-gray-500">
                {metric.title}
              </p>

              <p className={`text-3xl font-bold mt-2 ${metric.color}`}>
                {metric.value}
              </p>

              <p className="text-xs text-gray-400 mt-4">
                {metric.description}
              </p>
            </div>
          ))}
        </div>

        {/* Packet Chart */}
        <PacketChart />

        {/* Network Performance */}
        <div>
          <h2 className="text-2xl font-bold mb-4">
            Network Performance
          </h2>

          <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-6">
            {networkMetrics.map((metric) => (
              <div
                key={metric.title}
                className="bg-white rounded-2xl shadow p-6"
              >
                <p className="text-sm text-gray-500">
                  {metric.title}
                </p>

                <p className="text-2xl font-bold mt-2">
                  {metric.value}
                </p>

                <p className="text-xs text-gray-400 mt-4">
                  {metric.description}
                </p>
              </div>
            ))}
          </div>
        </div>

        {/* Relay Information */}
        <div className="bg-white rounded-2xl shadow p-6">
          <h2 className="text-xl font-bold">
            Packet Relay Summary
          </h2>

          <p className="text-sm text-gray-500 mt-1">
            Current status of packet forwarding across the mesh.
          </p>

          <div className="mt-6 space-y-5">

            <div>
              <div className="flex justify-between text-sm mb-2">
                <span>Successful Delivery</span>
                <span className="font-medium">96.8%</span>
              </div>

              <div className="w-full bg-gray-200 rounded-full h-3">
                <div
                  className="bg-green-500 h-3 rounded-full"
                  style={{ width: "96.8%" }}
                />
              </div>
            </div>

            <div>
              <div className="flex justify-between text-sm mb-2">
                <span>Packets Relayed</span>
                <span className="font-medium">78.8%</span>
              </div>

              <div className="w-full bg-gray-200 rounded-full h-3">
                <div
                  className="bg-blue-500 h-3 rounded-full"
                  style={{ width: "78.8%" }}
                />
              </div>
            </div>

            <div>
              <div className="flex justify-between text-sm mb-2">
                <span>Packet Loss</span>
                <span className="font-medium">2.7%</span>
              </div>

              <div className="w-full bg-gray-200 rounded-full h-3">
                <div
                  className="bg-red-500 h-3 rounded-full"
                  style={{ width: "2.7%" }}
                />
              </div>
            </div>

          </div>
        </div>

      </div>
    </MainLayout>
  );
}