import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { api, extractErrorMessage } from '../api/client';
import { MaintenanceSchedule } from '../types';
import { Badge, EmptyState, ErrorBanner, LoadingState } from '../components/ui';

export function MaintenanceCalendarPage() {
  const [schedules, setSchedules] = useState<MaintenanceSchedule[]>([]);
  const [statusFilter, setStatusFilter] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  useEffect(() => {
    setLoading(true);
    api.get<MaintenanceSchedule[]>('/maintenance/schedules', {
      params: statusFilter ? { status: statusFilter } : undefined
    }).then((res) => setSchedules(res.data))
      .catch((err) => setError(extractErrorMessage(err)))
      .finally(() => setLoading(false));
  }, [statusFilter]);

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Maintenance Calendar</h1>
          <p className="text-sm text-slate-500">Upcoming, due, and overdue preventive maintenance across the fleet</p>
        </div>
        <select className="input w-48" value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)}>
          <option value="">All statuses</option>
          <option value="OVERDUE">Overdue</option>
          <option value="DUE">Due</option>
          <option value="UPCOMING">Upcoming</option>
          <option value="OK">OK</option>
        </select>
      </div>

      <ErrorBanner message={error} />

      {loading ? <LoadingState /> : schedules.length === 0 ? (
        <EmptyState title="No scheduled items" description="Create a maintenance plan and click 'Run Due Check' on the Plans page to compute schedules." />
      ) : (
        <div className="card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Vehicle</th>
                  <th className="px-4 py-3">Plan</th>
                  <th className="px-4 py-3">Next Due Date</th>
                  <th className="px-4 py-3 text-right">Next Due (km)</th>
                  <th className="px-4 py-3 text-right">Current Odo</th>
                  <th className="px-4 py-3">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {schedules.map((s) => (
                  <tr key={s.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-medium">
                      <Link to={`/vehicles/${s.vehicleId}`} className="text-sky-700 hover:underline">{s.vehicleRegistration}</Link>
                      <div className="text-xs text-slate-500">{s.vehicleLabel}</div>
                    </td>
                    <td className="px-4 py-3">{s.planName}</td>
                    <td className="px-4 py-3">{s.nextDueDate || '-'}</td>
                    <td className="px-4 py-3 text-right font-mono">{s.nextDueKm ? Number(s.nextDueKm).toLocaleString() : '-'}</td>
                    <td className="px-4 py-3 text-right font-mono">{Number(s.currentOdometerKm).toLocaleString()}</td>
                    <td className="px-4 py-3"><Badge value={s.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
