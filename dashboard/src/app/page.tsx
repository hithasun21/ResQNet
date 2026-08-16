import MainLayout from "@/components/layout/MainLayout";
import StatusCard from "@/components/dashboard/StatusCard";
import PacketChart from "@/components/charts/PacketChart";
import RecentAlerts from "@/components/dashboard/RecentAlerts";
import LiveMap from "@/components/map/LiveMap";
import MeshStatus from "@/components/dashboard/MeshStatus";
import GatewayStatus from "@/components/dashboard/GatewayStatus";
import ActivityFeed from "@/components/dashboard/ActivityFeed";

export default function Home() {
  return (
  <MainLayout>
    <div className="space-y-8">

      {/* Heading */}
      <div>
        <h1 className="text-4xl font-bold">
          Disaster Response Dashboard
        </h1>

        <p className="text-gray-500 mt-2">
          Live monitoring of the ResQNet Mesh Network
        </p>
      </div>

      {/* Statistics */}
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

      {/* Chart */}
      <PacketChart />

      {/* Live Map */}
      <LiveMap />

      {/* Bottom Section */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">

        <div className="lg:col-span-2">
          <RecentAlerts />
        </div>

        <div className="space-y-6">
          <MeshStatus />
          <GatewayStatus />
        </div>

      </div>

    </div>
  </MainLayout>
);
}