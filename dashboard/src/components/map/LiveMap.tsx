"use client";

import dynamic from "next/dynamic";

const MapView = dynamic(
  () => import("./MapView"),
  {
    ssr: false,
  }
);

export default function LiveMap() {
  return (
    <div className="relative z-0 bg-white rounded-2xl shadow p-6">
      <h2 className="text-2xl font-bold mb-4">
        Live Disaster Map
      </h2>

      <MapView />
    </div>
  );
}