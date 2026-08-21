import MainLayout from "@/components/layout/MainLayout";

export default function AnalyticsPage() {
  return (
    <MainLayout>
      <div className="space-y-8">
        <div>
          <h1 className="text-4xl font-bold">
            Analytics
          </h1>

          <p className="text-gray-500 mt-2">
            Analytics and network performance information is available in the Admin Dashboard.
          </p>
        </div>

        <div className="bg-white rounded-2xl shadow p-8">
          <h2 className="text-2xl font-semibold mb-3">
            Admin Access Required
          </h2>

          <p className="text-gray-600">
            Detailed packet analytics and network statistics are restricted
            to the ResQNet administrator.
          </p>
        </div>
      </div>
    </MainLayout>
  );
}