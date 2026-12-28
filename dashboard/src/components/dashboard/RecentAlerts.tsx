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
  scoring_factors?: string[];
  nearest_rescue_team?: {
    name: string;
    distance_km: number;
    eta_minutes: number;
  };
  nearest_safe_zone?: {
    name: string;
    distance_km: number;
  };
  recommended_action?: string;
}

// Phase 4 Step 1 additive backend field. Defensive: older backend
// responses may not contain triage, so every access must tolerate
// undefined without breaking the existing alert list.
interface AssistiveTriage {
  rank: number;
  band: string;
  factors: string[];
  explanation: string;
  ml_agreement?: string;
}

interface ModelledContext {
  severity_level?: string;
  available?: boolean;
  model_note?: string;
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
  ml_context?: ModelledContext;
  triage?: AssistiveTriage;
}

type AlertSortMode = "default" | "triage-desc" | "triage-asc";

function alertsUrl(sortMode: AlertSortMode): string {
  const base = `${getBackendUrl()}/alerts`;

  if (sortMode === "triage-desc") {
    return `${base}?sort=triage&order=desc`;
  }

  if (sortMode === "triage-asc") {
    return `${base}?sort=triage&order=asc`;
  }

  return base;
}

// Sender priority semantics (verified Phase 4 Step 1):
// LOW = 1, MEDIUM = 2, HIGH = 3. Sender priority is an input
// assertion, not the final rescue decision.
function priorityStyle(priority: number): string {
  if (priority >= 3) {
    return "bg-red-100 text-red-700";
  }

  if (priority === 2) {
    return "bg-yellow-100 text-yellow-800";
  }

  return "bg-gray-100 text-gray-700";
}

function priorityLabel(priority: number): string {
  if (priority >= 3) {
    return "P3 · High";
  }

  if (priority === 2) {
    return "P2 · Med";
  }

  if (priority === 1) {
    return "P1 · Low";
  }

  return `P${priority}`;
}

// Assistive operator prioritization badge. Reuses the existing
// severity/risk palette (red/orange/blue/gray).
function triageBadge(band: string): string {
  switch ((band || "").toUpperCase()) {
    case "CRITICAL":
      return "bg-red-600 text-white";

    case "HIGH":
      return "bg-orange-500 text-white";

    case "MEDIUM":
      return "bg-blue-600 text-white";

    case "LOW":
      return "bg-gray-200 text-gray-700";

    default:
      return "bg-gray-100 text-gray-500";
  }
}

function formatRank(rank: unknown): string {
  if (typeof rank === "number" && Number.isFinite(rank)) {
    return rank.toFixed(2);
  }

  return "—";
}

function formatTimestamp(ts?: number | null): string {
  if (ts === undefined || ts === null || !Number.isFinite(ts)) return "N/A";
  const tsMs = ts > 1e11 ? ts : ts * 1000;
  const d = new Date(tsMs);
  return Number.isNaN(d.getTime())
    ? "N/A"
    : d.toLocaleString([], {
        month: "short",
        day: "numeric",
        hour: "2-digit",
        minute: "2-digit",
      });
}

// ml_agreement is informational only and never affects sorting or rank.
function mlAgreementLabel(agreement?: string): string | null {
  switch ((agreement || "").toLowerCase()) {
    case "corroborates":
      return "Model corroborates";

    case "diverges":
      return "Model diverges";

    case "neutral":
      return "Model neutral";

    default:
      return null;
  }
}

export default function RecentAlerts() {
  const [alerts, setAlerts] = useState<Alert[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [sortMode, setSortMode] = useState<AlertSortMode>("default");

  // Triage queue numbers are only meaningful when the backend has
  // explicitly returned the list in triage order.
  const isTriageSorted = sortMode !== "default";



  useEffect(() => {
    let cancelled = false;

    const fetchAlerts = async () => {
      try {
        // Default ordering is newest-first; triage ordering is only requested
        // explicitly via the backend ?sort=triage endpoint (no client-side
        // re-ranking — the displayed order is exactly the backend order).
        let response = await fetch(alertsUrl(sortMode), {
          cache: "no-store",
        });

        if (!response.ok && sortMode !== "default") {
          // Triage sorting unavailable: fall back to the existing list
          // behavior instead of crashing or showing an empty dashboard.
          response = await fetch(alertsUrl("default"), {
            cache: "no-store",
          });
        }

        if (!response.ok) {
          throw new Error(
            `Backend returned status ${response.status}`
          );
        }

        const data: Alert[] = await response.json();
        const ordered =
          sortMode === "default"
            ? [...data].sort((a, b) => (b.timestamp ?? 0) - (a.timestamp ?? 0))
            : data;

        if (!cancelled) {
          setAlerts(ordered.slice(0, 10));
          setError("");
        }
      } catch (err) {
        console.error("Recent alerts error:", err);

        if (!cancelled) {
          setAlerts([]);
          setError("Unable to load recent SOS alerts.");
        }
      } finally {
        if (!cancelled) {
          setLoading(false);
        }
      }
    };

    fetchAlerts();

    const interval = setInterval(fetchAlerts, 10000);

    return () => {
      cancelled = true;
      clearInterval(interval);
    };
  }, [sortMode]);

  return (
    <div className="bg-white rounded-xl shadow p-6">
      <div className="flex flex-wrap items-center justify-between gap-3 mb-1">
        <h2 className="text-2xl font-semibold">
          Recent SOS Alerts
        </h2>

        <div className="flex items-center gap-2">
          <label
            htmlFor="recent-alerts-sort"
            className="text-xs text-gray-500"
          >
            Sort
          </label>

          <select
            id="recent-alerts-sort"
            value={sortMode}
            onChange={(e) => setSortMode(e.target.value as AlertSortMode)}
            className="text-xs border border-gray-300 rounded-lg px-2 py-1.5 bg-white text-gray-700"
          >
            <option value="default">Default order</option>
            <option value="triage-desc">Triage: highest first</option>
            <option value="triage-asc">Triage: lowest first</option>
          </select>
        </div>
      </div>

      <p className="text-xs text-gray-400 mb-5">
        Assistive triage helps order the queue — it is not a confirmed
        severity. Modelled estimates stay separate.
      </p>

      {loading && (
        <p className="text-gray-500">
          Loading alerts...
        </p>
      )}

      {error && (
        <p className="text-red-500">
          {error}
        </p>
      )}

      {!loading && !error && alerts.length === 0 && (
        <p className="text-gray-500">
          No SOS alerts available.
        </p>
      )}

      {!loading && !error && alerts.length > 0 && (
        <div className="overflow-x-auto">
          <table className="w-full">
            <thead>
              <tr className="border-b">
                <th className="text-left py-3">
                  Message ID
                </th>

                <th className="text-left py-3">
                  Disaster
                </th>

                <th className="text-left py-3">
                  Priority
                </th>

                <th className="text-left py-3">
                  Assistive triage
                </th>

                <th className="text-left py-3">
                  Location
                </th>

                <th className="text-left py-3">
                  Severity &amp; Nearest Rescue
                </th>

                <th className="text-left py-3">
                  Timestamp
                </th>

                <th className="text-left py-3">
                  Status
                </th>
              </tr>
            </thead>

            <tbody>
              {alerts.map((alert, index) => {
                const latitude = alert.location?.latitude;
                const longitude = alert.location?.longitude;
                const agreement = alert.triage
                  ? mlAgreementLabel(alert.triage.ml_agreement)
                  : null;
                const hasTriageDetail = Boolean(
                  alert.triage &&
                    (alert.triage.explanation ||
                      (Array.isArray(alert.triage.factors) &&
                        alert.triage.factors.length > 0))
                );

                return (
                  <tr
                    key={`${alert.message_id}-${index}`}
                    className="border-b hover:bg-gray-50"
                  >
                    <td className="py-4 font-mono text-xs text-gray-700">
                      {alert.message_id.slice(0, 8)}...
                    </td>

                    <td className="font-semibold text-gray-900">
                      {alert.disaster_type}
                      {alert.voice_detected && (
                        <span className="ml-2 inline-block px-1.5 py-0.5 text-[10px] bg-red-100 text-red-700 rounded font-normal">
                          🔊 Voice
                        </span>
                      )}
                    </td>

                    <td>
                      <span className={`px-2 py-0.5 rounded text-xs font-semibold ${priorityStyle(alert.priority)}`}>
                        {priorityLabel(alert.priority)}
                      </span>
                    </td>

                    <td>
                      {alert.triage ? (
                        <div className="text-xs">
                          <span
                            className={`inline-block px-1.5 py-0.5 rounded text-[10px] font-bold mr-1 ${triageBadge(alert.triage.band)}`}
                          >
                            {alert.triage.band || "—"}
                          </span>

                          <span className="text-gray-700 font-medium">
                            {formatRank(alert.triage.rank)}
                          </span>

                          {isTriageSorted && (
                            <span className="block text-[11px] text-gray-500 font-medium">
                              Triage #{index + 1}
                            </span>
                          )}

                          {agreement && (
                            <span className="block text-[11px] text-gray-400">
                              {agreement}
                            </span>
                          )}

                          {hasTriageDetail && (
                            <details className="mt-1 text-[11px] text-gray-500">
                              <summary className="cursor-pointer text-blue-600">
                                Why?
                              </summary>

                              {alert.triage.explanation && (
                                <p className="mt-1 text-gray-600">
                                  {alert.triage.explanation}
                                </p>
                              )}

                              {Array.isArray(alert.triage.factors) &&
                                alert.triage.factors.length > 0 && (
                                  <ul className="mt-1 list-disc pl-4 space-y-0.5">
                                    {alert.triage.factors.map(
                                      (factor, factorIndex) => (
                                        <li
                                          key={`${alert.message_id}-factor-${factorIndex}`}
                                        >
                                          {factor}
                                        </li>
                                      )
                                    )}
                                  </ul>
                                )}
                            </details>
                          )}
                        </div>
                      ) : (
                        <span className="text-xs text-gray-400">—</span>
                      )}
                    </td>

                    <td className="text-xs text-gray-600">
                      {Number.isFinite(latitude) &&
                      Number.isFinite(longitude)
                        ? `${latitude.toFixed(
                            4
                          )}, ${longitude.toFixed(4)}`
                        : "Invalid location"}
                    </td>

                    <td>
                      {alert.context ? (
                        <div className="text-xs">
                          <span
                            className={`inline-block px-1.5 py-0.5 rounded text-[10px] font-bold text-white mr-2 ${
                              alert.context.risk_level === "CRITICAL"
                                ? "bg-red-600"
                                : alert.context.risk_level === "HIGH"
                                ? "bg-orange-500"
                                : "bg-blue-600"
                            }`}
                          >
                            {alert.context.risk_level}
                          </span>
                          <span className="text-gray-700 font-medium">
                            {alert.context.nearest_rescue_team?.name || "Assigned"}
                          </span>
                          {alert.context.nearest_rescue_team && (
                            <span className="text-gray-500 text-[11px] block">
                              {alert.context.nearest_rescue_team.distance_km} km away (~{alert.context.nearest_rescue_team.eta_minutes}m)
                            </span>
                          )}
                        </div>
                      ) : (
                        <span className="text-xs text-gray-400">Not available</span>
                      )}
                    </td>

                    <td className="text-xs text-gray-600 whitespace-nowrap">
                      {formatTimestamp(alert.timestamp)}
                    </td>

                    <td className="text-green-600 font-medium text-xs">
                      Received
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
