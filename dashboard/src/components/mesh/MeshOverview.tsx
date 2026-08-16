import {
  Radio,
  Wifi,
  Activity,
  Server,
} from "lucide-react";

const stats = [
  {
    title: "Active Nodes",
    value: "127",
    description: "Devices currently participating",
    icon: Radio,
    color: "text-green-600",
  },
  {
    title: "Gateway Devices",
    value: "9",
    description: "Internet-connected gateways",
    icon: Server,
    color: "text-blue-600",
  },
  {
    title: "Network Health",
    value: "96%",
    description: "Overall mesh connectivity",
    icon: Activity,
    color: "text-purple-600",
  },
  {
    title: "Connected Peers",
    value: "342",
    description: "Active peer-to-peer links",
    icon: Wifi,
    color: "text-orange-600",
  },
];

export default function MeshOverview() {
  return (
    <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-6">
      {stats.map((stat) => {
        const Icon = stat.icon;

        return (
          <div
            key={stat.title}
            className="bg-white rounded-2xl shadow p-6"
          >
            <div className="flex items-center justify-between">
              <div>
                <p className="text-sm text-gray-500">
                  {stat.title}
                </p>

                <p className="text-3xl font-bold mt-2">
                  {stat.value}
                </p>
              </div>

              <Icon className={`w-8 h-8 ${stat.color}`} />
            </div>

            <p className="text-xs text-gray-400 mt-4">
              {stat.description}
            </p>
          </div>
        );
      })}
    </div>
  );
}