"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import {
  LayoutDashboard,
  Map,
  ShieldCheck,
} from "lucide-react";

export default function Topbar() {
  const pathname = usePathname();

  const isDashboard = pathname === "/";
  const isMap = pathname.startsWith("/map");
  const isAdmin = pathname.startsWith("/admin");

  return (
    <header className="h-20 bg-slate-900 border-b border-slate-700 flex items-center px-8 sticky top-0 z-[1000]">

      {/* Brand */}
      <div className="flex items-center gap-3 mr-12">

        <div className="w-10 h-10 rounded-xl bg-slate-700 flex items-center justify-center">
          <ShieldCheck className="w-6 h-6 text-white" />
        </div>

        <div>
          <h1 className="text-xl font-bold text-white">
            ResQNet
          </h1>

          <p className="text-xs text-slate-400">
            Emergency Response
          </p>
        </div>

      </div>

      {/* Main Navigation */}
      <nav className="flex items-center gap-2">

        {/* Dashboard */}
        <Link
          href="/"
          className={`flex items-center gap-2 px-4 py-2.5 rounded-lg font-medium transition ${
            isDashboard
              ? "bg-slate-700 text-white"
              : "text-slate-300 hover:bg-slate-800 hover:text-white"
          }`}
        >
          <LayoutDashboard size={18} />
          Dashboard
        </Link>

        {/* Live Map */}
        <Link
          href="/map"
          className={`flex items-center gap-2 px-4 py-2.5 rounded-lg font-medium transition ${
            isMap
              ? "bg-slate-700 text-white"
              : "text-slate-300 hover:bg-slate-800 hover:text-white"
          }`}
        >
          <Map size={18} />
          Live Map
        </Link>

      </nav>

      {/* Admin */}
      <div className="ml-auto">

        <Link
          href="/admin"
          className={`flex items-center gap-2 px-4 py-2.5 rounded-lg font-medium transition ${
            isAdmin
              ? "bg-blue-600 text-white"
              : "text-slate-300 hover:bg-slate-800 hover:text-white"
          }`}
        >
          <ShieldCheck size={18} />
          Admin
        </Link>

      </div>

    </header>
  );
}