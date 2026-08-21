"use client";

import Topbar from "./Topbar";

export default function MainLayout({
  children,
}: {
  children: React.ReactNode;
}) {
  return (
    <div className="min-h-screen bg-slate-100">
      
      <Topbar />

      <main className="p-8">
        {children}
      </main>

    </div>
  );
}