import React, { useEffect, useState } from 'react';
import { Plus } from 'lucide-react';
import { api, extractErrorMessage } from '../api/client';
import { Technician } from '../types';
import { Badge, EmptyState, ErrorBanner, LoadingState } from '../components/ui';

export function TechniciansPage() {
  const [techs, setTechs] = useState<Technician[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({ employeeCode: '', fullName: '', email: '', phone: '', specialization: 'GENERAL' });

  const load = async () => {
    setLoading(true);
    try {
      const res = await api.get<Technician[]>('/technicians');
      setTechs(res.data);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, []);

  const create = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    try {
      await api.post('/technicians', form);
      setShowForm(false);
      setForm({ employeeCode: '', fullName: '', email: '', phone: '', specialization: 'GENERAL' });
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Technicians</h1>
          <p className="text-sm text-slate-500">Manage service engineers and monitor active workload</p>
        </div>
        <button onClick={() => setShowForm(!showForm)} className="btn-primary"><Plus className="h-4 w-4" /> Add Technician</button>
      </div>

      <ErrorBanner message={error} />

      {showForm && (
        <form onSubmit={create} className="card p-5 grid grid-cols-1 md:grid-cols-3 gap-4">
          <div>
            <label className="label">Employee Code</label>
            <input required className="input" value={form.employeeCode} onChange={(e) => setForm({ ...form, employeeCode: e.target.value })} placeholder="TECH-001" />
          </div>
          <div>
            <label className="label">Full Name</label>
            <input required className="input" value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} />
          </div>
          <div>
            <label className="label">Email</label>
            <input type="email" required className="input" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
          </div>
          <div>
            <label className="label">Phone</label>
            <input className="input" value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} />
          </div>
          <div>
            <label className="label">Specialization</label>
            <input className="input" value={form.specialization} onChange={(e) => setForm({ ...form, specialization: e.target.value })} placeholder="BRAKES / ENGINE / EV" />
          </div>
          <div className="flex items-end justify-end gap-2">
            <button type="button" onClick={() => setShowForm(false)} className="btn-secondary">Cancel</button>
            <button type="submit" className="btn-primary">Save</button>
          </div>
        </form>
      )}

      {loading ? <LoadingState /> : techs.length === 0 ? (
        <EmptyState title="No technicians yet" description="Add technicians so you can assign them to triaged work orders." />
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
          {techs.map((t) => (
            <div key={t.id} className="card p-5 space-y-2">
              <div className="flex items-start justify-between">
                <div>
                  <h3 className="font-semibold text-slate-900">{t.fullName}</h3>
                  <div className="text-xs font-mono text-slate-500">{t.employeeCode} • {t.specialization}</div>
                </div>
                <Badge value={t.active ? 'ACTIVE' : 'DECOMMISSIONED'} />
              </div>
              <div className="text-xs text-slate-600">{t.email}{t.phone ? ` • ${t.phone}` : ''}</div>
              <div className="pt-2 border-t border-slate-100 text-xs flex items-center justify-between">
                <span className="text-slate-500">Active Work Orders</span>
                <span className="font-bold text-slate-900">{t.activeWorkOrderCount}</span>
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
