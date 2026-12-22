import { useEffect, useState } from 'react';
import { BarChart, Bar, XAxis, YAxis, Tooltip, ResponsiveContainer, CartesianGrid } from 'recharts';
import { Truck, CheckCircle2, AlertTriangle, ClipboardList, RefreshCw, Database } from 'lucide-react';
import { api, extractErrorMessage } from '../api/client';
import { DashboardData } from '../types';
import { ErrorBanner, LoadingState } from '../components/ui';

export function DashboardPage() {
  const [data, setData] = useState<DashboardData | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = async () => {
    setLoading(true);
    setError('');
    try {
      const res = await api.get<DashboardData>('/analytics/dashboard');
      setData(res.data);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, []);

  if (loading && !data) return <LoadingState label="Loading fleet analytics..." />;

  const kpis = data ? [
    { label: 'Total Vehicles', value: data.totalVehicles, icon: Truck, color: 'text-slate-900 bg-slate-100' },
    { label: 'Active Vehicles', value: data.activeVehicles, icon: CheckCircle2, color: 'text-emerald-700 bg-emerald-50' },
    { label: 'Requiring Maintenance', value: data.vehiclesRequiringMaintenance, icon: AlertTriangle, color: 'text-amber-700 bg-amber-50' },
    { label: 'Overdue Plans', value: data.overdueMaintenanceCount, icon: AlertTriangle, color: 'text-red-700 bg-red-50' },
    { label: 'Open Work Orders', value: data.openWorkOrders, icon: ClipboardList, color: 'text-sky-700 bg-sky-50' },
    { label: 'Completed Work Orders', value: data.completedWorkOrders, icon: CheckCircle2, color: 'text-indigo-700 bg-indigo-50' },
  ] : [];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Fleet Dashboard</h1>
          <p className="text-sm text-slate-500">Real-time operational overview powered by PostgreSQL + Redis caching</p>
        </div>
        <div className="flex items-center gap-2">
          {data && (
            <span className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-medium border ${data.cacheHit ? 'bg-emerald-50 text-emerald-700 border-emerald-200' : 'bg-slate-100 text-slate-600 border-slate-200'}`}>
              <Database className="h-3.5 w-3.5" />
              {data.cacheHit ? 'Redis Cache HIT' : 'Live DB Query'}
            </span>
          )}
          <button onClick={load} className="btn-secondary">
            <RefreshCw className="h-4 w-4" /> Refresh
          </button>
        </div>
      </div>

      <ErrorBanner message={error} />

      <div className="grid grid-cols-2 md:grid-cols-3 xl:grid-cols-6 gap-4">
        {kpis.map(({ label, value, icon: Icon, color }) => (
          <div key={label} className="card p-4">
            <div className={`h-8 w-8 rounded-lg flex items-center justify-center mb-3 ${color}`}>
              <Icon className="h-4 w-4" />
            </div>
            <div className="text-2xl font-bold text-slate-900">{value}</div>
            <div className="text-xs text-slate-500 mt-0.5">{label}</div>
          </div>
        ))}
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="card p-5">
          <h2 className="text-sm font-semibold text-slate-900 mb-4">Monthly Maintenance Activity</h2>
          {data && data.monthlyActivity.length > 0 ? (
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.monthlyActivity}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="month" tick={{ fontSize: 12 }} />
                  <YAxis allowDecimals={false} tick={{ fontSize: 12 }} />
                  <Tooltip />
                  <Bar dataKey="completedServices" name="Completed Services" fill="#0ea5e9" radius={[6, 6, 0, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          ) : (
            <div className="h-64 flex items-center justify-center text-sm text-slate-400">
              Complete a work order to populate monthly maintenance activity.
            </div>
          )}
        </div>

        <div className="card p-5">
          <h2 className="text-sm font-semibold text-slate-900 mb-4">Technician Workload</h2>
          {data && data.technicianWorkload.length > 0 ? (
            <div className="h-64">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.technicianWorkload} layout="vertical">
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis type="number" allowDecimals={false} tick={{ fontSize: 12 }} />
                  <YAxis type="category" dataKey="name" width={120} tick={{ fontSize: 12 }} />
                  <Tooltip />
                  <Bar dataKey="activeWorkOrders" name="Active Work Orders" fill="#0f172a" radius={[0, 6, 6, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          ) : (
            <div className="h-64 flex items-center justify-center text-sm text-slate-400">
              Add technicians and assign work orders to track workload.
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
