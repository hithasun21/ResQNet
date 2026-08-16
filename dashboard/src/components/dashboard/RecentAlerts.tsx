export default function RecentAlerts() {

    const alerts = [
        {
            id: "SOS-001",
            location: "Bangalore",
            status: "Pending",
            priority: "High"
        },
        {
            id: "SOS-002",
            location: "Mysore",
            status: "Relayed",
            priority: "Medium"
        },
        {
            id: "SOS-003",
            location: "Mangalore",
            status: "Delivered",
            priority: "Critical"
        },
        {
            id: "SOS-004",
            location: "Hubli",
            status: "Queued",
            priority: "Low"
        }
    ];

    return (

        <div className="bg-white rounded-xl shadow p-6">

            <h2 className="text-2xl font-semibold mb-5">
                Recent SOS Alerts
            </h2>

            <table className="w-full">

                <thead>

                    <tr className="border-b">

                        <th className="text-left py-3">ID</th>
                        <th className="text-left py-3">Location</th>
                        <th className="text-left py-3">Priority</th>
                        <th className="text-left py-3">Status</th>

                    </tr>

                </thead>

                <tbody>

                    {alerts.map(alert => (

                        <tr
                            key={alert.id}
                            className="border-b hover:bg-gray-50"
                        >

                            <td className="py-4">{alert.id}</td>

                            <td>{alert.location}</td>

                            <td>{alert.priority}</td>

                            <td>{alert.status}</td>

                        </tr>

                    ))}

                </tbody>

            </table>

        </div>

    );

}