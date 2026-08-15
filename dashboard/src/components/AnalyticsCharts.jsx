import {
  Chart as ChartJS,
  ArcElement,
  CategoryScale,
  LinearScale,
  PointElement,
  LineElement,
  BarElement,
  Tooltip,
  Legend,
} from 'chart.js';
import { Pie, Line, Bar } from 'react-chartjs-2';

ChartJS.register(
  ArcElement,
  CategoryScale,
  LinearScale,
  PointElement,
  LineElement,
  BarElement,
  Tooltip,
  Legend
);

const chartOptions = {
  responsive: true,
  maintainAspectRatio: false,
  plugins: { legend: { labels: { color: '#f0f6fc' } } },
  scales: {
    x: { ticks: { color: '#8b949e' }, grid: { color: '#30363d' } },
    y: { ticks: { color: '#8b949e' }, grid: { color: '#30363d' } },
  },
};

const pieOptions = {
  responsive: true,
  maintainAspectRatio: false,
  plugins: { legend: { labels: { color: '#f0f6fc' } } },
};

const COLORS = ['#ff3b30', '#3fb950', '#d29922', '#58a6ff', '#a371f7', '#f778ba'];

export default function AnalyticsCharts({ events, timeline, hops, stats }) {
  const eventData = events && {
    labels: events.labels,
    datasets: [{ ...events.datasets[0], backgroundColor: COLORS, borderWidth: 0 }],
  };

  const timelineData = timeline && {
    labels: timeline.labels,
    datasets: timeline.datasets.map((ds) => ({
      ...ds,
      tension: 0.3,
      backgroundColor: 'rgba(255, 59, 48, 0.15)',
    })),
  };

  const hopData = hops && {
    labels: hops.labels,
    datasets: [{ ...hops.datasets[0], backgroundColor: '#58a6ff' }],
  };

  const priorityData = stats && {
    labels: Object.keys(stats.priority_breakdown),
    datasets: [
      {
        label: 'SOS by Priority',
        data: Object.values(stats.priority_breakdown),
        backgroundColor: ['#ff3b30', '#d29922', '#58a6ff'],
      },
    ],
  };

  return (
    <div className="charts-grid">
      <div className="chart-card">
        <h3>Event Types</h3>
        <div className="chart-wrap">{eventData && <Pie data={eventData} options={pieOptions} />}</div>
      </div>
      <div className="chart-card">
        <h3>Mesh Timeline</h3>
        <div className="chart-wrap">
          {timelineData && <Line data={timelineData} options={chartOptions} />}
        </div>
      </div>
      <div className="chart-card">
        <h3>Hop Distribution</h3>
        <div className="chart-wrap">{hopData && <Bar data={hopData} options={chartOptions} />}</div>
      </div>
      <div className="chart-card">
        <h3>Priority Breakdown</h3>
        <div className="chart-wrap">
          {priorityData && <Bar data={priorityData} options={chartOptions} />}
        </div>
      </div>
    </div>
  );
}
