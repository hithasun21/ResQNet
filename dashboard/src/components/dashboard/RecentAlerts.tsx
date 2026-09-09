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

export default function RecentAlerts() {
  const [alerts, setAlerts] = useState<Alert[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");



  useEffect(() => {
    let cancelled = false;

    const fetchAlerts = async () => {
      try {
        setLoading(true);
        setError("");

        const response = await fetch(`${getBackendUrl()}/alerts`, {
          cache: "no-store",
        });

        if (!response.ok) {
          throw new Error(
            `Backend returned status ${response.status}`
          );
        }

        const data: Alert[] = await response.json();

        console.log("SOS alerts received by dashboard:", data);

        if (!cancelled) {
          setAlerts(data);
        }
      } catch (err) {
        console.error("Recent alerts error:", err);

        if (!cancelled) {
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
  }, []);

  return (
    <div className="bg-white rounded-xl shadow p-6">
      <h2 className="text-2xl font-semibold mb-5">
        Recent SOS Alerts
      </h2>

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
                  Location
                </th>

                <th className="text-left py-3">
                  Severity &amp; Nearest Rescue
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
                      <span className={`px-2 py-0.5 rounded text-xs font-semibold ${
                        alert.priority <= 1 ? "bg-red-100 text-red-700" : "bg-yellow-100 text-yellow-800"
                      }`}>
                        P{alert.priority}
                      </span>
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
                        <span className="text-xs text-gray-400">Analyzing...</span>
                      )}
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
