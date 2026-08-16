import MainLayout from "@/components/layout/MainLayout";
import LiveMap from "@/components/map/LiveMap";

export default function MapPage() {
  return (
    <MainLayout>
      <div className="space-y-8">

        {/* Page Header */}
        <div>
          <h1 className="text-4xl font-bold">
            Live Disaster Map
          </h1>

          <p className="text-gray-500 mt-2">
            Real-time visualization of SOS alerts across the disaster zone
          </p>
        </div>

        {/* Map */}
        <LiveMap />

      </div>
    </MainLayout>
  );
}