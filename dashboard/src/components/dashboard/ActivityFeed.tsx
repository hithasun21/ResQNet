"use client";

import { useCallback, useEffect, useState } from "react";
import { getBackendUrl } from "@/lib/api";

interface AlertItem {
  message_id: string;
  disaster_type: string;
  hop_count: number;
  timestamp: number;
}

interface PacketItem {
  id: number;
  packet_id: string;
  status: string;
  hop_count: number;
}

interface ActivityEntry {
  key: string;
  icon: string;
  text: string;
  meta: string;
  borderClass: string;
}

function formatAlertTime(ts: number): string {
  if (!Number.isFinite(ts)) return "Unknown time";
  const tsMs = ts > 1e11 ? ts : ts * 1000;
  const d = new Date(tsMs);
  if (Number.isNaN(d.getTime())) return "Unknown time";
  return d.toLocaleString([], {
    month: "short",
    day: "numeric",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
  });
}

export default function ActivityFeed() {
  const [entries, setEntries] = useState<ActivityEntry[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const fetchActivity = useCallback(async () => {
    try {
      const backendUrl = getBackendUrl();
      const [alertsRes, packetsRes] = await Promise.all([
        fetch(`${backendUrl}/alerts`, { cache: "no-store" }),
        fetch(`${backendUrl}/packets?limit=10`, { cache: "no-store" }),
      ]);

      if (!alertsRes.ok || !packetsRes.ok) {
        throw new Error("Backend returned an error response");
      }

      const alerts: AlertItem[] = await alertsRes.json();
      const packets: PacketItem[] = await packetsRes.json();

      const alertEntries: ActivityEntry[] = [...alerts]
        .sort((a, b) => (b.timestamp ?? 0) - (a.timestamp ?? 0))
        .slice(0, 5)
        .map((a) => ({
          key: `alert-${a.message_id}`,
          icon: "🆘",
          text: `${a.disaster_type} SOS (${(a.message_id || "").slice(0, 8)} • Hop ${a.hop_count})`,
          meta: formatAlertTime(a.timestamp),
          borderClass: "border-red-500",
        }));

      const packetEntries: ActivityEntry[] = packets.slice(0, 5).map((p) => ({
        key: `pkt-${p.id}`,
        icon: "📦",
        text: `Packet ${(p.packet_id || "").slice(0, 8)} — ${p.status}`,
        meta: `Record #${p.id} • Hop ${p.hop_count}`,
        borderClass: "border-blue-500",
      }));

      setEntries([...alertEntries, ...packetEntries]);
      setError("");
    } catch (err) {
      console.error("ActivityFeed fetch error:", err);
      setEntries([]);
      setError("Unable to load live activity from backend.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchActivity();
    const interval = setInterval(fetchActivity, 15000);
    return () => clearInterval(interval);
  }, [fetchActivity]);

  return (
    <div className="bg-white rounded-2xl shadow p-6">
      <h2 className="text-2xl font-bold mb-6">Live Activity Feed</h2>

      {loading && entries.length === 0 ? (
        <p className="text-gray-500">Loading activity...</p>
      ) : error ? (
        <div className="bg-red-50 border border-red-200 rounded-xl p-4">
          <p className="text-red-600 text-sm font-medium">{error}</p>
        </div>
      ) : entries.length === 0 ? (
        <p className="text-gray-500">No activity recorded yet.</p>
      ) : (
        <div className="space-y-4">
          {entries.map((event) => (
            <div
              key={event.key}
              className={`border-l-4 ${event.borderClass} pl-4`}
            >
              <p className="font-semibold">
                {event.icon} {event.text}
              </p>
              <p className="text-sm text-gray-500">{event.meta}</p>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}