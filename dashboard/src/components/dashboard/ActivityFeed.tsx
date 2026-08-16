const events = [
  {
    time: "14:30:18",
    icon: "🆘",
    text: "SOS triggered from Device A91F",
  },
  {
    time: "14:30:24",
    icon: "📦",
    text: "Packet relayed (Hop 3)",
  },
  {
    time: "14:30:30",
    icon: "🌐",
    text: "Gateway synchronized",
  },
  {
    time: "14:30:37",
    icon: "📍",
    text: "New mesh node joined",
  },
  {
    time: "14:30:45",
    icon: "🚑",
    text: "Rescue team accepted SOS",
  },
];

export default function ActivityFeed() {
  return (
    <div className="bg-white rounded-2xl shadow p-6">

      <h2 className="text-2xl font-bold mb-6">
        Live Activity Feed
      </h2>

      <div className="space-y-4">

        {events.map((event, index) => (

          <div
            key={index}
            className="border-l-4 border-red-500 pl-4"
          >

            <p className="font-semibold">
              {event.icon} {event.text}
            </p>

            <p className="text-sm text-gray-500">
              {event.time}
            </p>

          </div>

        ))}

      </div>

    </div>
  );
}