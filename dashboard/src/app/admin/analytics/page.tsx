import MainLayout from "@/components/layout/MainLayout";
import PacketChart from "@/components/charts/PacketChart";

export default function AdminAnalyticsPage() {
  return (
    <MainLayout>
      <div className="space-y-8">

        <div>
          <h1 className="text-4xl font-bold">
            Packet Analytics
          </h1>

          <p className="text-gray-500 mt-2">
            Network and packet performance monitoring.
          </p>
        </div>

        <PacketChart />

      </div>
    </MainLayout>
  );
}