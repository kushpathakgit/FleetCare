import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Plus, Search } from 'lucide-react';
import { api, extractErrorMessage } from '../api/client';
import { PageResponse, Vehicle } from '../types';
import { Badge, EmptyState, ErrorBanner, LoadingState } from '../components/ui';
import { useAuth } from '../context/AuthContext';

export function VehicleListPage() {
  const { hasRole } = useAuth();
  const [data, setData] = useState<PageResponse<Vehicle> | null>(null);
  const [query, setQuery] = useState('');
  const [status, setStatus] = useState('');
  const [fuelType, setFuelType] = useState('');
  const [sortBy, setSortBy] = useState('createdAt');
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = async () => {
    setLoading(true);
    setError('');
    try {
      const params: Record<string, string | number> = { page, size: 10, sortBy, sortDir: 'desc' };
      if (query) params.query = query;
      if (status) params.status = status;
      if (fuelType) params.fuelType = fuelType;
      const res = await api.get<PageResponse<Vehicle>>('/vehicles', { params });
      setData(res.data);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, [page, status, fuelType, sortBy]);

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Vehicles</h1>
          <p className="text-sm text-slate-500">Manage fleet assets, mileage, and service status</p>
        </div>
        {hasRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER') && (
          <Link to="/vehicles/new" className="btn-primary"><Plus className="h-4 w-4" /> Add Vehicle</Link>
        )}
      </div>

      <div className="card p-4 grid grid-cols-1 md:grid-cols-4 gap-3">
        <div className="relative md:col-span-2 flex gap-2">
          <div className="relative flex-1">
            <Search className="h-4 w-4 absolute left-3 top-2.5 text-slate-400" />
            <input className="input pl-9" placeholder="Search VIN, reg no, make, model..." value={query}
              onChange={(e) => setQuery(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && (setPage(0), load())} />
          </div>
          <button onClick={() => { setPage(0); load(); }} className="btn-secondary">Search</button>
        </div>
        <select className="input" value={status} onChange={(e) => { setPage(0); setStatus(e.target.value); }}>
          <option value="">All statuses</option>
          <option value="ACTIVE">Active</option>
          <option value="IN_MAINTENANCE">In Maintenance</option>
          <option value="OUT_OF_SERVICE">Out of Service</option>
          <option value="DECOMMISSIONED">Decommissioned</option>
        </select>
        <div className="flex gap-2">
          <select className="input" value={fuelType} onChange={(e) => { setPage(0); setFuelType(e.target.value); }}>
            <option value="">All fuel</option>
            <option value="DIESEL">Diesel</option>
            <option value="PETROL">Petrol</option>
            <option value="ELECTRIC">Electric</option>
            <option value="HYBRID">Hybrid</option>
            <option value="CNG">CNG</option>
          </select>
          <select className="input" value={sortBy} onChange={(e) => setSortBy(e.target.value)}>
            <option value="createdAt">Newest</option>
            <option value="currentOdometerKm">Odometer</option>
            <option value="manufacturingYear">Year</option>
          </select>
        </div>
      </div>

      <ErrorBanner message={error} />

      {loading ? <LoadingState /> : !data || data.content.length === 0 ? (
        <EmptyState title="No vehicles found" description="Register your first vehicle to begin tracking odometer readings and maintenance schedules." />
      ) : (
        <div className="card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">
                <tr>
                  <th className="px-4 py-3">Registration</th>
                  <th className="px-4 py-3">Vehicle</th>
                  <th className="px-4 py-3">VIN</th>
                  <th className="px-4 py-3">Fuel</th>
                  <th className="px-4 py-3 text-right">Odometer (km)</th>
                  <th className="px-4 py-3">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data.content.map((v) => (
                  <tr key={v.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-semibold text-sky-700">
                      <Link to={`/vehicles/${v.id}`} className="hover:underline">{v.registrationNumber}</Link>
                    </td>
                    <td className="px-4 py-3">{v.make} {v.model} ({v.manufacturingYear})</td>
                    <td className="px-4 py-3 font-mono text-xs text-slate-500">{v.vin}</td>
                    <td className="px-4 py-3">{v.fuelType}</td>
                    <td className="px-4 py-3 text-right font-mono">{Number(v.currentOdometerKm).toLocaleString()}</td>
                    <td className="px-4 py-3"><Badge value={v.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="flex items-center justify-between px-4 py-3 border-t border-slate-100 text-xs text-slate-500">
            <span>Page {data.page + 1} of {Math.max(data.totalPages, 1)} ({data.totalElements} vehicles)</span>
            <div className="flex gap-2">
              <button disabled={data.first} onClick={() => setPage(page - 1)} className="btn-secondary py-1 px-3 text-xs">Prev</button>
              <button disabled={data.last} onClick={() => setPage(page + 1)} className="btn-secondary py-1 px-3 text-xs">Next</button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
