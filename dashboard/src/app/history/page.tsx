import MainLayout from "@/components/layout/MainLayout";
import AlertTable from "@/components/history/AlertTable";

const summary = [
  {
    title: "Total Alerts",
    value: "156",
    color: "text-blue-600",
  },
  {
    title: "Critical Alerts",
    value: "24",
    color: "text-red-600",
  },
  {
    title: "Active Alerts",
    value: "18",
    color: "text-orange-600",
  },
  {
    title: "Resolved Alerts",
    value: "114",
    color: "text-green-600",
  },
];

export default function HistoryPage() {
  return (
    <MainLayout>
      <div className="space-y-8">

        {/* Header */}
        <div>
          <h1 className="text-4xl font-bold">
            SOS Alert History
          </h1>

          <p className="text-gray-500 mt-2">
            Review previous emergency alerts and their current status.
          </p>
        </div>

        {/* Summary */}
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-4 gap-6">

          {summary.map((item) => (
            <div
              key={item.title}
              className="bg-white rounded-2xl shadow p-6"
            >
              <p className="text-sm text-gray-500">
                {item.title}
              </p>

              <p className={`text-3xl font-bold mt-2 ${item.color}`}>
                {item.value}
              </p>
            </div>
          ))}

        </div>

        {/* Alert Table */}
        <AlertTable />

      </div>
    </MainLayout>
  );
}