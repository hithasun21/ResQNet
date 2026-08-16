import {
  AlertTriangle,
  Radio,
  Wifi,
  Send,
} from "lucide-react";

import StatusCard from "./StatusCard";

export default function DashboardGrid() {
  return (
    <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-6">

      <StatusCard
        title="Active SOS"
        value="18"
        color="text-red-600"
      />

      <StatusCard
        title="Mesh Nodes"
        value="127"
        color="text-green-600"
      />

      <StatusCard
        title="Gateway Devices"
        value="9"
        color="text-blue-600"
      />

      <StatusCard
        title="Packets Relayed"
        value="12,486"
        color="text-purple-600"
      />

    </div>
  );
}