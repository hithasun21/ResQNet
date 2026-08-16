type StatusCardProps = {
  title: string;
  value: string;
  color: string;
};

export default function StatusCard({
  title,
  value,
  color,
}: StatusCardProps) {
  return (
    <div className="bg-white rounded-xl shadow-md p-6">
      <p className="text-gray-500 text-sm">{title}</p>

      <h2 className={`text-3xl font-bold mt-2 ${color}`}>
        {value}
      </h2>
    </div>
  );
}