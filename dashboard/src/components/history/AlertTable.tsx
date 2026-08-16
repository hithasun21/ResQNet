"use client";

import { useState } from "react";

const alerts = [
  {
    id: "SOS-001",
    location: "Bengaluru Central",
    severity: "Critical",
    status: "Active",
    time: "10:32 AM",
    date: "16 Aug 2026",
  },
  {
    id: "SOS-002",
    location: "Indiranagar",
    severity: "High",
    status: "Relayed",
    time: "10:18 AM",
    date: "16 Aug 2026",
  },
  {
    id: "SOS-003",
    location: "Jayanagar",
    severity: "Medium",
    status: "Resolved",
    time: "09:54 AM",
    date: "16 Aug 2026",
  },
  {
    id: "SOS-004",
    location: "Whitefield",
    severity: "Critical",
    status: "Active",
    time: "09:41 AM",
    date: "16 Aug 2026",
  },
  {
    id: "SOS-005",
    location: "Malleshwaram",
    severity: "High",
    status: "Resolved",
    time: "09:27 AM",
    date: "16 Aug 2026",
  },
  {
    id: "SOS-006",
    location: "Electronic City",
    severity: "Medium",
    status: "Relayed",
    time: "09:11 AM",
    date: "16 Aug 2026",
  },
];

export default function AlertTable() {
  const [search, setSearch] = useState("");
  const [statusFilter, setStatusFilter] = useState("All");

  const filteredAlerts = alerts.filter((alert) => {
    const matchesSearch =
      alert.id.toLowerCase().includes(search.toLowerCase()) ||
      alert.location.toLowerCase().includes(search.toLowerCase());

    const matchesStatus =
      statusFilter === "All" ||
      alert.status === statusFilter;

    return matchesSearch && matchesStatus;
  });

  return (
    <div className="bg-white rounded-2xl shadow p-6">

      {/* Filters */}
      <div className="flex flex-col md:flex-row gap-4 mb-6">

        <input
          type="text"
          placeholder="Search SOS ID or location..."
          value={search}
          onChange={(e) => setSearch(e.target.value)}
          className="flex-1 border rounded-lg px-4 py-2 text-sm outline-none focus:ring-2 focus:ring-blue-500"
        />

        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="border rounded-lg px-4 py-2 text-sm"
        >
          <option value="All">All Status</option>
          <option value="Active">Active</option>
          <option value="Relayed">Relayed</option>
          <option value="Resolved">Resolved</option>
        </select>

      </div>

      {/* Table */}
      <div className="overflow-x-auto">

        <table className="w-full text-sm">

          <thead>
            <tr className="border-b text-left text-gray-500">
              <th className="pb-3">SOS ID</th>
              <th className="pb-3">Location</th>
              <th className="pb-3">Severity</th>
              <th className="pb-3">Status</th>
              <th className="pb-3">Time</th>
              <th className="pb-3">Date</th>
            </tr>
          </thead>

          <tbody>

            {filteredAlerts.map((alert) => (

              <tr
                key={alert.id}
                className="border-b last:border-0 hover:bg-gray-50"
              >

                <td className="py-4 font-medium">
                  {alert.id}
                </td>

                <td className="py-4">
                  {alert.location}
                </td>

                <td className="py-4">
                  <span
                    className={`px-3 py-1 rounded-full text-xs font-medium ${
                      alert.severity === "Critical"
                        ? "bg-red-100 text-red-700"
                        : alert.severity === "High"
                        ? "bg-orange-100 text-orange-700"
                        : "bg-yellow-100 text-yellow-700"
                    }`}
                  >
                    {alert.severity}
                  </span>
                </td>

                <td className="py-4">
                  <span
                    className={`px-3 py-1 rounded-full text-xs font-medium ${
                      alert.status === "Active"
                        ? "bg-red-100 text-red-700"
                        : alert.status === "Relayed"
                        ? "bg-blue-100 text-blue-700"
                        : "bg-green-100 text-green-700"
                    }`}
                  >
                    {alert.status}
                  </span>
                </td>

                <td className="py-4">
                  {alert.time}
                </td>

                <td className="py-4 text-gray-500">
                  {alert.date}
                </td>

              </tr>

            ))}

          </tbody>

        </table>

        {filteredAlerts.length === 0 && (
          <div className="text-center py-10 text-gray-500">
            No alerts found.
          </div>
        )}

      </div>

    </div>
  );
}