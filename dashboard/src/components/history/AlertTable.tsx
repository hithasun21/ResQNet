"use client";

import { useEffect, useState } from "react";
import { getBackendUrl } from "@/lib/api";

interface AlertLocation {
  latitude: number;
  longitude: number;
}

interface RescueContext {
  risk_level: string;
  risk_score: number;
  nearest_rescue_team?: {
    name: string;
    distance_km: number;
    eta_minutes: number;
  };
  recommended_action?: string;
}

interface Alert {
  message_id: string;
  disaster_type: string;
  priority: number;
  timestamp: number;
  voice_detected: boolean;
  ttl: number;
  hop_count: number;
  location: AlertLocation;
  context?: RescueContext;
}

function formatTimestamp(ts: number): { time: string; date: string } {
  // Backend /alerts returns Android epoch milliseconds (stored verbatim
  // from the device). Tolerate seconds-based legacy values defensively.
  const tsMs = ts > 1e11 ? ts : ts * 1000;
  const d = new Date(tsMs);
  const time = d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  const date = d.toLocaleDateString([], {
    day: "2-digit",
    month: "short",
    year: "numeric",
  });
  return { time, date };
}

function getSeverity(context?: RescueContext, priority?: number): string {
  if (context?.risk_level) {
    if (context.risk_level === "CRITICAL") return "Critical";
    if (context.risk_level === "HIGH") return "High";
    return "Medium";
  }
  // Phase 4 Step 1 corrected sender-priority semantics:
  // LOW = 1 < MEDIUM = 2 < HIGH = 3. Sender priority is an input
  // assertion, never a substitute for derived operational risk.
  if (priority !== undefined && priority >= 3) return "High";
  if (priority === 2) return "Medium";
  return "Low";
}

function priorityLabel(priority?: number): string {
  if (priority === undefined || priority === null) return "—";
  if (priority >= 3) return "P3 · High";
  if (priority === 2) return "P2 · Med";
  if (priority === 1) return "P1 · Low";
  return `P${priority}`;
}

export default function AlertTable() {
  const [alerts, setAlerts] = useState<Alert[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("All");
  const [severityFilter, setSeverityFilter] = useState("All");

  useEffect(() => {
    let cancelled = false;

    const fetchAlerts = async () => {
      try {
        const response = await fetch(`${getBackendUrl()}/alerts`, {
          cache: "no-store",
        });

        if (!response.ok) {
          throw new Error(`Backend returned status ${response.status}`);
        }

        const data: Alert[] = await response.json();
        const ordered = [...data].sort(
          (a, b) => (b.timestamp ?? 0) - (a.timestamp ?? 0)
        );

        if (!cancelled) {
          setAlerts(ordered);
          setError("");
        }
      } catch (err) {
        console.error("AlertTable fetch error:", err);
        if (!cancelled) {
          setAlerts([]);
          setError("Unable to load SOS alert history.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    fetchAlerts();
    const interval = setInterval(fetchAlerts, 15000);

    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, []);

  const filteredAlerts = alerts.filter((alert) => {
    const severity = getSeverity(alert.context, alert.priority);
    const { time, date } = formatTimestamp(alert.timestamp);

    const matchesSearch =
      alert.message_id.toLowerCase().includes(search.toLowerCase()) ||
      alert.disaster_type.toLowerCase().includes(search.toLowerCase()) ||
      `${alert.location?.latitude?.toFixed(4)}, ${alert.location?.longitude?.toFixed(4)}`
        .includes(search);

    const matchesSeverity =
      severityFilter === "All" || severity === severityFilter;

    // All stored alerts are "Received" status; filter is kept for extensibility
    const matchesStatus = statusFilter === "All" || statusFilter === "Received";

    return matchesSearch && matchesSeverity && matchesStatus;
  });

  return (
    <div className="bg-white rounded-2xl shadow p-6">

      {/* Filters */}
      <div className="flex flex-col md:flex-row gap-4 mb-6">

        <input
          type="text"
          placeholder="Search ID, disaster type or location..."
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className="flex-1 border rounded-lg px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-blue-500"
        />

        <select
          value={severityFilter}
          onChange={(e) => setSeverityFilter(e.target.value)}
          className="border rounded-lg px-4 py-2 text-sm"
        >
          <option value="All">All Severity</option>
          <option value="Critical">Critical</option>
          <option value="High">High</option>
          <option value="Medium">Medium</option>
        </select>

        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="border rounded-lg px-4 py-2 text-sm"
        >
          <option value="All">All Status</option>
          <option value="Received">Received</option>
        </select>

      </div>

      {/* Loading / Error */}
      {loading && (
        <p className="text-gray-500 text-sm">Loading SOS alert history...</p>
      )}
      {error && (
        <p className="text-red-500 text-sm">{error}</p>
      )}

      {/* Table */}
      {!loading && !error && (
        <div className="overflow-x-auto">

          <table className="w-full text-sm">

            <thead>
              <tr className="border-b text-left text-gray-500">
                <th className="pb-3">SOS ID</th>
                <th className="pb-3">Disaster</th>
                <th className="pb-3">Location</th>
                <th className="pb-3">Priority</th>
                <th className="pb-3">Severity</th>
                <th className="pb-3">Status</th>
                <th className="pb-3">Hops</th>
                <th className="pb-3">Time</th>
                <th className="pb-3">Date</th>
              </tr>
            </thead>

            <tbody>

              {filteredAlerts.map((alert, index) => {
                const severity = getSeverity(alert.context, alert.priority);
                const { time, date } = formatTimestamp(alert.timestamp);
                const lat = alert.location?.latitude;
                const lng = alert.location?.longitude;
                const locationStr =
                  Number.isFinite(lat) && Number.isFinite(lng)
                    ? `${lat.toFixed(4)}, ${lng.toFixed(4)}`
                    : "—";

                return (
                  <tr
                    key={`${alert.message_id}-${index}`}
                    className="border-b last:border-0 hover:bg-gray-50"
                  >

                    <td className="py-4 font-mono text-xs font-medium text-gray-700">
                      {alert.message_id.slice(0, 8)}...
                    </td>

                    <td className="py-4 font-medium">
                      {alert.disaster_type}
                      {alert.voice_detected && (
                        <span className="ml-1 text-[10px] text-red-600">🔊</span>
                      )}
                    </td>

                    <td className="py-4 text-xs text-gray-600">
                      {locationStr}
                    </td>

                    <td className="py-4 text-xs font-semibold text-gray-700">
                      {priorityLabel(alert.priority)}
                    </td>

                    <td className="py-4">
                      <span
                        className={`px-3 py-1 rounded-full text-xs font-medium ${
                          severity === "Critical"
                            ? "bg-red-100 text-red-700"
                            : severity === "High"
                            ? "bg-orange-100 text-orange-700"
                            : "bg-yellow-100 text-yellow-700"
                        }`}
                      >
                        {severity}
                      </span>
                    </td>

                    <td className="py-4">
                      <span className="px-3 py-1 rounded-full text-xs font-medium bg-blue-100 text-blue-700">
                        Received
                      </span>
                    </td>

                    <td className="py-4 text-gray-700">
                      {alert.hop_count}
                    </td>

                    <td className="py-4">
                      {time}
                    </td>

                    <td className="py-4 text-gray-500">
                      {date}
                    </td>

                  </tr>
                );
              })}

            </tbody>

          </table>

          {filteredAlerts.length === 0 && (
            <div className="text-center py-10 text-gray-500">
              {alerts.length === 0
                ? "No SOS alerts have been recorded yet."
                : "No alerts match your current filters."}
            </div>
          )}

        </div>
      )}

    </div>
  );
}