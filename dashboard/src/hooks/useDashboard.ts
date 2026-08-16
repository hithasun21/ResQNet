"use client";

import { useEffect, useState } from "react";
import { getDashboardData } from "@/lib/api";
import { DashboardData } from "@/types/dashboard";

export function useDashboard() {

    const [data, setData] = useState<DashboardData | null>(null);

    useEffect(() => {

        async function loadData() {

            try {

                const result = await getDashboardData();

                setData(result);

            } catch (error) {

                console.log(error);

            }

        }

        loadData();

    }, []);

    return data;

}