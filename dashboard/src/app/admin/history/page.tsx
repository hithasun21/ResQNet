"use client";

import { useEffect, useState } from "react";
import MainLayout from "@/components/layout/MainLayout";
import AlertTable from "@/components/history/AlertTable";
import { getBackendUrl } from "@/lib/api";

interface Alert {
  message_id: string;
  priority: number;
  context?: {
    risk_level: string;
  };
}

interface SummaryItem {
  title: string;
  value: string;
  color: string;
}

export default function HistoryPage() {
  const [summary, setSummary] = useState<SummaryItem[]>([
    { title: "Total Alerts", value: "...", color: "text-blue-600" },
    { title: "Critical Alerts", value: "...", color: "text-red-600" },
    { title: "High Priority", value: "...", color: "text-orange-600" },
    { title: "Voice Distress", value: "...", color: "text-purple-600" },
  ]);
  const [error, setError] = useState("");

  useEffect(() => {
    let cancelled = false;

    const fetchSummary = async () => {
      try {
        const response = await fetch(`${getBackendUrl()}/alerts`, {
          cache: "no-store",
        });

        if (!response.ok) {
          throw new Error(`Alerts API returned HTTP ${response.status}`);
        }

        const data: (Alert & { voice_detected: boolean })[] = await response.json();

        const total = data.length;

        // Phase 4 Step 1 corrected sender-priority semantics (LOW=1 <
        // MEDIUM=2 < HIGH=3): sender HIGH (3) counts toward "High Priority";
        // LOW/MEDIUM never inflate Critical/High counts.
        const critical = data.filter(
          (a) => a.context?.risk_level === "CRITICAL"
        ).length;
        const high = data.filter(
          (a) =>
            a.context?.risk_level === "HIGH" || a.priority >= 3
        ).length;
        const voice = data.filter((a) => a.voice_detected).length;

        if (!cancelled) {
          setSummary([
            {
              title: "Total Alerts",
              value: total.toLocaleString(),
              color: "text-blue-600",
            },
            {
              title: "Critical Alerts",
              value: critical.toLocaleString(),
              color: "text-red-600",
            },
            {
              title: "High Priority",
              value: high.toLocaleString(),
              color: "text-orange-600",
            },
            {
              title: "Voice Distress",
              value: voice.toLocaleString(),
              color: "text-purple-600",
            },
          ]);
          setError("");
        }
      } catch (err) {
        console.error("History summary fetch error:", err);
        if (!cancelled) {
          setSummary([
            { title: "Total Alerts", value: "—", color: "text-blue-600" },
            { title: "Critical Alerts", value: "—", color: "text-red-600" },
            { title: "High Priority", value: "—", color: "text-orange-600" },
            { title: "Voice Distress", value: "—", color: "text-purple-600" },
          ]);
          setError("Unable to load alert summary from backend.");
        }
      }
    };

    fetchSummary();
    const interval = setInterval(fetchSummary, 15000);
    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, []);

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

        {error && (
          <div className="bg-red-50 border border-red-200 rounded-xl p-4">
            <p className="text-red-600 text-sm font-medium">{error}</p>
          </div>
        )}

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