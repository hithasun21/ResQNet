"use client";

import Sidebar from "./Sidebar";
import Topbar from "./Topbar";

export default function MainLayout({

    children,

}:{

    children: React.ReactNode

}){

    return(

        <div className="flex">

            <Sidebar/>

            <div className="flex-1">

                <Topbar/>

                <main className="p-8 bg-slate-100 min-h-screen">

                    {children}

                </main>

            </div>

        </div>

    );

}