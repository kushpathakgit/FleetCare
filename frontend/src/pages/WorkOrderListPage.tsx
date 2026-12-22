import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { Plus, Search } from 'lucide-react';
import { api, extractErrorMessage } from '../api/client';
import { PageResponse, Vehicle, WorkOrder, WorkOrderPriority } from '../types';
import { Badge, EmptyState, ErrorBanner, LoadingState } from '../components/ui';

export function WorkOrderListPage() {
  const [data, setData] = useState<PageResponse<WorkOrder> | null>(null);
  const [vehicles, setVehicles] = useState<Vehicle[]>([]);
  const [status, setStatus] = useState('');
  const [priority, setPriority] = useState('');
  const [query, setQuery] = useState('');
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [showCreate, setShowCreate] = useState(false);
  const [form, setForm] = useState({ vehicleId: '', title: '', description: '', priority: 'MEDIUM' as WorkOrderPriority, dueDate: '' });

  const load = async () => {
    setLoading(true);
    setError('');
    try {
      const params: Record<string, string | number> = { page, size: 15 };
      if (status) params.status = status;
      if (priority) params.priority = priority;
      if (query) params.query = query;
      const res = await api.get<PageResponse<WorkOrder>>('/work-orders', { params });
      setData(res.data);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, [page, status, priority]);

  const openCreate = async () => {
    setShowCreate(true);
    if (vehicles.length === 0) {
      const res = await api.get<PageResponse<Vehicle>>('/vehicles?size=100');
      setVehicles(res.data.content);
    }
  };

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    try {
      await api.post('/work-orders', {
        vehicleId: form.vehicleId,
        title: form.title,
        description: form.description,
        priority: form.priority,
        dueDate: form.dueDate || null,
      });
      setShowCreate(false);
      setForm({ vehicleId: '', title: '', description: '', priority: 'MEDIUM', dueDate: '' });
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Work Orders</h1>
          <p className="text-sm text-slate-500">Tracked maintenance state machine with optimistic locking & outbox events</p>
        </div>
        <button onClick={openCreate} className="btn-primary"><Plus className="h-4 w-4" /> Create Work Order</button>
      </div>

      <ErrorBanner message={error} />

      {showCreate && (
        <form onSubmit={handleCreate} className="card p-5 space-y-4">
          <h2 className="text-sm font-semibold text-slate-900">New Work Order</h2>
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
            <div>
              <label className="label">Vehicle</label>
              <select required className="input" value={form.vehicleId} onChange={(e) => setForm({ ...form, vehicleId: e.target.value })}>
                <option value="">Select vehicle...</option>
                {vehicles.map((v) => <option key={v.id} value={v.id}>{v.registrationNumber} — {v.make} {v.model}</option>)}
              </select>
            </div>
            <div>
              <label className="label">Priority</label>
              <select className="input" value={form.priority} onChange={(e) => setForm({ ...form, priority: e.target.value as WorkOrderPriority })}>
                <option value="LOW">Low</option>
                <option value="MEDIUM">Medium</option>
                <option value="HIGH">High</option>
                <option value="CRITICAL">Critical</option>
              </select>
            </div>
            <div>
              <label className="label">Title</label>
              <input required className="input" value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} placeholder="Replace front brake pads" />
            </div>
            <div>
              <label className="label">Due Date</label>
              <input type="date" className="input" value={form.dueDate} onChange={(e) => setForm({ ...form, dueDate: e.target.value })} />
            </div>
            <div className="md:col-span-2">
              <label className="label">Description</label>
              <textarea className="input" rows={2} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
            </div>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setShowCreate(false)} className="btn-secondary">Cancel</button>
            <button type="submit" className="btn-primary">Create</button>
          </div>
        </form>
      )}

      <div className="card p-4 grid grid-cols-1 md:grid-cols-4 gap-3">
        <div className="relative md:col-span-2 flex gap-2">
          <div className="relative flex-1">
            <Search className="h-4 w-4 absolute left-3 top-2.5 text-slate-400" />
            <input className="input pl-9" placeholder="Search WO number or title..." value={query}
              onChange={(e) => setQuery(e.target.value)}
              onKeyDown={(e) => e.key === 'Enter' && (setPage(0), load())} />
          </div>
          <button onClick={() => { setPage(0); load(); }} className="btn-secondary">Search</button>
        </div>
        <select className="input" value={status} onChange={(e) => { setPage(0); setStatus(e.target.value); }}>
          <option value="">All statuses</option>
          {['CREATED', 'TRIAGED', 'ASSIGNED', 'IN_PROGRESS', 'WAITING_FOR_PARTS', 'COMPLETED', 'CANCELLED'].map((s) => (
            <option key={s} value={s}>{s.replace(/_/g, ' ')}</option>
          ))}
        </select>
        <select className="input" value={priority} onChange={(e) => { setPage(0); setPriority(e.target.value); }}>
          <option value="">All priorities</option>
          {['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'].map((p) => <option key={p} value={p}>{p}</option>)}
        </select>
      </div>

      {loading ? <LoadingState /> : !data || data.content.length === 0 ? (
        <EmptyState title="No work orders found" description="Create a work order manually or run preventive maintenance checks." />
      ) : (
        <div className="card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Number</th>
                  <th className="px-4 py-3">Title</th>
                  <th className="px-4 py-3">Vehicle</th>
                  <th className="px-4 py-3">Technician</th>
                  <th className="px-4 py-3">Priority</th>
                  <th className="px-4 py-3">Status</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {data.content.map((w) => (
                  <tr key={w.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3 font-mono text-xs font-semibold text-sky-700">
                      <Link to={`/work-orders/${w.id}`} className="hover:underline">{w.workOrderNumber}</Link>
                    </td>
                    <td className="px-4 py-3 font-medium">{w.title}</td>
                    <td className="px-4 py-3">{w.vehicleRegistration}</td>
                    <td className="px-4 py-3 text-slate-500">{w.assignedTechnicianName || 'Unassigned'}</td>
                    <td className="px-4 py-3"><Badge value={w.priority} /></td>
                    <td className="px-4 py-3"><Badge value={w.status} /></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <div className="flex items-center justify-between px-4 py-3 border-t border-slate-100 text-xs text-slate-500">
            <span>Page {data.page + 1} of {Math.max(data.totalPages, 1)} ({data.totalElements} work orders)</span>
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
