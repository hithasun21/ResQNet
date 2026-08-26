"use client";

import { useEffect, useState } from "react";

interface AlertLocation {
  latitude: number;
  longitude: number;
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
}

export default function RecentAlerts() {
  const [alerts, setAlerts] = useState<Alert[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const API_URL =
    process.env.NEXT_PUBLIC_API_URL ||
    "http://localhost:8000";

  useEffect(() => {
    let cancelled = false;

    const fetchAlerts = async () => {
      try {
        setLoading(true);
        setError("");

        const response = await fetch(`${API_URL}/alerts`, {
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

    return () => {
      cancelled = true;
    };
  }, [API_URL]);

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
                    <td className="py-4">
                      {alert.message_id}
                    </td>

                    <td>
                      {alert.disaster_type}
                    </td>

                    <td>
                      {alert.priority}
                    </td>

                    <td>
                      {Number.isFinite(latitude) &&
                      Number.isFinite(longitude)
                        ? `${latitude.toFixed(
                            4
                          )}, ${longitude.toFixed(4)}`
                        : "Invalid location"}
                    </td>

                    <td className="text-green-600 font-medium">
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
