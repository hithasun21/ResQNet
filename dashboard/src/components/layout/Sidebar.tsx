"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import {
  LayoutDashboard,
  Map,
  Radio,
  Activity,
  History,
  Settings,
} from "lucide-react";

const menu = [
  {
    title: "Dashboard",
    icon: LayoutDashboard,
    href: "/",
  },
  {
    title: "Live Map",
    icon: Map,
    href: "/map",
  },
  {
    title: "Mesh Network",
    icon: Radio,
    href: "/mesh",
  },
  {
    title: "Analytics",
    icon: Activity,
    href: "/analytics",
  },
  {
    title: "History",
    icon: History,
    href: "/history",
  },
  {
    title: "Settings",
    icon: Settings,
    href: "/settings",
  },
];

export default function Sidebar() {
  const pathname = usePathname();

  return (
    <aside className="w-64 bg-slate-900 text-white h-screen flex flex-col shrink-0">

      {/* Logo */}
      <div className="text-3xl font-bold p-6 border-b border-slate-700">
        ResQNet
      </div>

      {/* Navigation */}
      <nav className="flex-1 mt-4 overflow-y-auto">

        {menu.map((item) => {
          const Icon = item.icon;

          const isActive =
            item.href === "/"
              ? pathname === "/"
              : pathname.startsWith(item.href);

          return (
            <Link
              key={item.title}
              href={item.href}
              className={`flex items-center gap-3 px-6 py-4 transition ${
                isActive
                  ? "bg-slate-700 text-white border-r-4 border-blue-500"
                  : "text-white hover:bg-slate-800"
              }`}
            >
              <Icon size={20} />
              <span>{item.title}</span>
            </Link>
          );
        })}

      </nav>

    </aside>
  );
}