import MainLayout from "@/components/layout/MainLayout";
import SettingsPanel from "@/components/settings/SettingsPanel";

export default function SettingsPage() {
  return (
    <MainLayout>
      <div className="space-y-8">

        {/* Header */}
        <div>
          <h1 className="text-4xl font-bold">
            Settings
          </h1>

          <p className="text-gray-500 mt-2">
            Configure ResQNet dashboard monitoring and notification preferences.
          </p>
        </div>

        <SettingsPanel />

      </div>
    </MainLayout>
  );
}