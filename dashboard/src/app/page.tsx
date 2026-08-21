import MainLayout from "@/components/layout/MainLayout";
import StatusCard from "@/components/dashboard/StatusCard";
import RecentAlerts from "@/components/dashboard/RecentAlerts";
import LiveMap from "@/components/map/LiveMap";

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
            Live monitoring of the ResQNet Emergency Network
          </p>
        </div>

        {/* Emergency Statistics */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">

          <StatusCard
            title="Active SOS"
            value="18"
            color="text-red-600"
          />

          <StatusCard
            title="Packets Relayed"
            value="12,486"
            color="text-purple-600"
          />

        </div>

        {/* Live Disaster Map */}
        <LiveMap />

        {/* Recent Emergency Alerts */}
        <div>
          <RecentAlerts />
        </div>

      </div>
    </MainLayout>
  );
}