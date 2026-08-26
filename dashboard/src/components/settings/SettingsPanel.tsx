"use client";

import { useEffect, useState } from "react";

const DEFAULT_API_URL = "http://localhost:8000";

export default function SettingsPanel() {
  const [backendUrl, setBackendUrl] = useState(DEFAULT_API_URL);
  const [savedUrl, setSavedUrl] = useState(DEFAULT_API_URL);
  const [saveMessage, setSaveMessage] = useState("");

  const [autoRefresh, setAutoRefresh] = useState(true);
  const [sosNotifications, setSosNotifications] = useState(true);
  const [criticalNotifications, setCriticalNotifications] = useState(true);
  const [networkNotifications, setNetworkNotifications] = useState(true);

  const [refreshInterval, setRefreshInterval] = useState("10");

  useEffect(() => {
    const storedUrl = localStorage.getItem("resqnet_backend_url");

    if (storedUrl) {
      setBackendUrl(storedUrl);
      setSavedUrl(storedUrl);
    }
  }, []);

  const handleSaveBackendUrl = () => {
    const trimmedUrl = backendUrl.trim();

    if (!trimmedUrl) {
      setSaveMessage("Please enter a backend API URL.");
      return;
    }

    try {
      const parsedUrl = new URL(trimmedUrl);

      if (parsedUrl.protocol !== "http:" && parsedUrl.protocol !== "https:") {
        setSaveMessage("URL must start with http:// or https://");
        return;
      }

      const normalizedUrl = trimmedUrl.replace(/\/+$/, "");

      localStorage.setItem(
        "resqnet_backend_url",
        normalizedUrl
      );

      setBackendUrl(normalizedUrl);
      setSavedUrl(normalizedUrl);
      setSaveMessage("Backend URL saved successfully.");

      setTimeout(() => {
        setSaveMessage("");
      }, 3000);
    } catch {
      setSaveMessage("Please enter a valid backend URL.");
    }
  };

  return (
    <div className="space-y-6">

      {/* Dashboard Configuration */}
      <div className="bg-white rounded-2xl shadow p-6">
        <h2 className="text-xl font-bold">
          Dashboard Configuration
        </h2>

        <p className="text-sm text-gray-500 mt-1">
          Configure how the ResQNet dashboard communicates with
          the monitoring system.
        </p>

        <div className="mt-6 space-y-6">

          {/* Backend URL */}
          <div>
            <label
              htmlFor="backend-url"
              className="block text-sm font-medium mb-2"
            >
              Backend API URL
            </label>

            <div className="flex flex-col sm:flex-row gap-3">
              <input
                id="backend-url"
                type="text"
                value={backendUrl}
                onChange={(e) => {
                  setBackendUrl(e.target.value);
                  setSaveMessage("");
                }}
                placeholder="http://192.168.1.100:8000"
                className="flex-1 border rounded-lg px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-blue-500"
              />

              <button
                type="button"
                onClick={handleSaveBackendUrl}
                className="px-6 py-2 rounded-lg bg-blue-600 text-white text-sm font-medium hover:bg-blue-700 transition"
              >
                Save URL
              </button>
            </div>

            <p className="text-xs text-gray-400 mt-2">
              URL used by the dashboard to communicate with the
              ResQNet backend.
            </p>

            {saveMessage && (
              <p
                className={`text-sm mt-2 ${
                  saveMessage.includes("successfully")
                    ? "text-green-600"
                    : "text-red-500"
                }`}
              >
                {saveMessage}
              </p>
            )}

            {savedUrl && (
              <p className="text-xs text-gray-400 mt-2">
                Current saved URL:{" "}
                <span className="font-medium text-gray-600">
                  {savedUrl}
                </span>
              </p>
            )}
          </div>

          {/* Refresh Interval */}
          <div>
            <label className="block text-sm font-medium mb-2">
              Dashboard Refresh Interval
            </label>

            <select
              value={refreshInterval}
              onChange={(e) => setRefreshInterval(e.target.value)}
              className="border rounded-lg px-4 py-2 text-sm"
            >
              <option value="5">5 seconds</option>
              <option value="10">10 seconds</option>
              <option value="30">30 seconds</option>
              <option value="60">60 seconds</option>
            </select>
          </div>

          {/* Auto Refresh */}
          <ToggleRow
            title="Auto Refresh"
            description="Automatically update dashboard information."
            enabled={autoRefresh}
            onToggle={() => setAutoRefresh(!autoRefresh)}
          />

        </div>
      </div>

      {/* Notifications */}
      <div className="bg-white rounded-2xl shadow p-6">
        <h2 className="text-xl font-bold">
          Notifications
        </h2>

        <p className="text-sm text-gray-500 mt-1">
          Configure which events should generate dashboard alerts.
        </p>

        <div className="mt-6 space-y-5">

          <ToggleRow
            title="SOS Alerts"
            description="Notify when a new SOS request is received."
            enabled={sosNotifications}
            onToggle={() =>
              setSosNotifications(!sosNotifications)
            }
          />

          <ToggleRow
            title="Critical Alerts"
            description="Notify when a critical emergency is detected."
            enabled={criticalNotifications}
            onToggle={() =>
              setCriticalNotifications(!criticalNotifications)
            }
          />

          <ToggleRow
            title="Network Warnings"
            description="Notify when mesh connectivity or gateways become unavailable."
            enabled={networkNotifications}
            onToggle={() =>
              setNetworkNotifications(!networkNotifications)
            }
          />

        </div>
      </div>

      {/* System Information */}
      <div className="bg-white rounded-2xl shadow p-6">
        <h2 className="text-xl font-bold">
          System Information
        </h2>

        <div className="mt-6 grid grid-cols-1 md:grid-cols-2 gap-4">

          <InfoItem
            label="Application"
            value="ResQNet Dashboard"
          />

          <InfoItem
            label="Version"
            value="1.0.0"
          />

          <InfoItem
            label="Network Architecture"
            value="Wi-Fi Direct / MANET"
          />

          <InfoItem
            label="System Status"
            value="Operational"
          />

        </div>
      </div>

    </div>
  );
}

function ToggleRow({
  title,
  description,
  enabled,
  onToggle,
}: {
  title: string;
  description: string;
  enabled: boolean;
  onToggle: () => void;
}) {
  return (
    <div className="flex items-center justify-between gap-6">

      <div>
        <p className="font-medium">
          {title}
        </p>

        <p className="text-sm text-gray-500 mt-1">
          {description}
        </p>
      </div>

      <button
        type="button"
        onClick={onToggle}
        aria-label={`Toggle ${title}`}
        className={`relative w-12 h-6 rounded-full transition ${
          enabled ? "bg-blue-600" : "bg-gray-300"
        }`}
      >
        <span
          className={`absolute top-1 w-4 h-4 bg-white rounded-full shadow transition ${
            enabled ? "left-7" : "left-1"
          }`}
        />
      </button>

    </div>
  );
}

function InfoItem({
  label,
  value,
}: {
  label: string;
  value: string;
}) {
  return (
    <div className="border rounded-xl p-4">
      <p className="text-xs text-gray-500">
        {label}
      </p>

      <p className="font-medium mt-1">
        {value}
      </p>
    </div>
  );
}
