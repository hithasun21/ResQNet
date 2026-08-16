export default function GatewayStatus() {

    return (

        <div className="bg-white rounded-2xl shadow p-6">

            <h2 className="text-2xl font-bold mb-6">

                Gateway Status

            </h2>

            <div className="space-y-5">

                <div className="flex justify-between">

                    <span>Cloud Connected</span>

                    <span className="text-green-600 font-bold">
                        Online
                    </span>

                </div>

                <div className="flex justify-between">

                    <span>Internet Speed</span>

                    <span>
                        46 Mbps
                    </span>

                </div>

                <div className="flex justify-between">

                    <span>Last Sync</span>

                    <span>
                        8 sec ago
                    </span>

                </div>

                <div className="flex justify-between">

                    <span>Gateway ID</span>

                    <span>
                        GW-003
                    </span>

                </div>

            </div>

        </div>

    )

}