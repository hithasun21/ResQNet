"use client";

import Link from "next/link";
import {
  LayoutDashboard,
  Map,
  Radio,
  Activity,
  History,
  Settings
} from "lucide-react";

const menu = [
  {
    title: "Dashboard",
    icon: LayoutDashboard,
    href: "/"
  },
  {
    title: "Live Map",
    icon: Map,
    href: "/map"
  },
  {
    title: "Mesh Network",
    icon: Radio,
    href: "/mesh"
  },
  {
    title: "Analytics",
    icon: Activity,
    href: "/analytics"
  },
  {
    title: "History",
    icon: History,
    href: "/history"
  },
  {
    title: "Settings",
    icon: Settings,
    href: "/settings"
  }
];

export default function Sidebar() {
  return (
    <aside className="w-64 bg-slate-900 text-white h-screen flex flex-col">

      <div className="text-3xl font-bold p-6 border-b border-slate-700">
         ResQNet
      </div>

      <nav className="flex-1 mt-4">

        {menu.map((item) => {

          const Icon = item.icon;

          return (

            <Link
              key={item.title}
              href={item.href}
              className="flex items-center gap-3 px-6 py-4 hover:bg-slate-800 transition"
            >
              <Icon size={20}/>
              {item.title}
            </Link>

          );

        })}

      </nav>

    </aside>
  );
}