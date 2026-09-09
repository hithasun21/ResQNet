import Link from "next/link";
import { ShieldCheck } from "lucide-react";
import MainLayout from "@/components/layout/MainLayout";

export default function HistoryPage() {
  return (
    <MainLayout>
      <div className="space-y-8">
        <div>
          <h1 className="text-4xl font-bold">
            SOS Alert History
          </h1>

          <p className="text-gray-500 mt-2">
            Historical incident records and alert archives are restricted to the Admin section.
          </p>
        </div>

        <div className="bg-white rounded-2xl shadow p-8">
          <div className="w-12 h-12 rounded-xl bg-blue-50 flex items-center justify-center mb-4">
            <ShieldCheck className="w-6 h-6 text-blue-600" />
          </div>

          <h2 className="text-2xl font-semibold mb-3">
            Admin Access Required
          </h2>

          <p className="text-gray-600 mb-6">
            Detailed historical alerts, incident records, and resolution history
            are restricted to the ResQNet administrator.
          </p>

          <Link
            href="/admin/history"
            className="inline-flex items-center gap-2 px-5 py-2.5 rounded-lg font-medium bg-blue-600 text-white hover:bg-blue-700 transition"
          >
            Go to Admin SOS History
          </Link>
        </div>
      </div>
    </MainLayout>
  );
}