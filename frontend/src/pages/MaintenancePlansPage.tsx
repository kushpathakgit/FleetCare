import React, { useEffect, useState } from 'react';
import { Play, Plus } from 'lucide-react';
import { api, extractErrorMessage } from '../api/client';
import { MaintenancePlan, WorkOrderPriority } from '../types';
import { Badge, EmptyState, ErrorBanner, LoadingState } from '../components/ui';

export function MaintenancePlansPage() {
  const [plans, setPlans] = useState<MaintenancePlan[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [checkResult, setCheckResult] = useState<string>('');
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({
    name: '', description: '', category: 'GENERAL', intervalKm: '10000', intervalMonths: '6', priority: 'MEDIUM' as WorkOrderPriority
  });

  const load = async () => {
    setLoading(true);
    try {
      const res = await api.get<MaintenancePlan[]>('/maintenance/plans');
      setPlans(res.data);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, []);

  const createPlan = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    try {
      await api.post('/maintenance/plans', {
        name: form.name, description: form.description, category: form.category,
        intervalKm: form.intervalKm ? Number(form.intervalKm) : null,
        intervalMonths: form.intervalMonths ? Number(form.intervalMonths) : null,
        priority: form.priority,
      });
      setShowForm(false);
      setForm({ name: '', description: '', category: 'GENERAL', intervalKm: '10000', intervalMonths: '6', priority: 'MEDIUM' });
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  const runCheck = async () => {
    setError('');
    setCheckResult('');
    try {
      const res = await api.post('/maintenance/check');
      const s = res.data;
      setCheckResult(`Evaluated ${s.evaluatedPairs} pairs • Due: ${s.dueCount} • Overdue: ${s.overdueCount} • Work orders created: ${s.workOrdersCreated} • Duplicates skipped: ${s.duplicateWorkOrdersSkipped}`);
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Maintenance Plans</h1>
          <p className="text-sm text-slate-500">Time and mileage interval rules ("whichever comes first")</p>
        </div>
        <div className="flex gap-2">
          <button onClick={runCheck} className="btn-secondary"><Play className="h-4 w-4" /> Run Due Check</button>
          <button onClick={() => setShowForm(!showForm)} className="btn-primary"><Plus className="h-4 w-4" /> New Plan</button>
        </div>
      </div>

      <ErrorBanner message={error} />
      {checkResult && (
        <div className="rounded-lg border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800">{checkResult}</div>
      )}

      {showForm && (
        <form onSubmit={createPlan} className="card p-5 space-y-4">
          <h2 className="text-sm font-semibold text-slate-900">Create Preventive Maintenance Plan</h2>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            <div className="md:col-span-2">
              <label className="label">Plan Name</label>
              <input required className="input" value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} placeholder="Standard 10,000 km / 6-month service" />
            </div>
            <div>
              <label className="label">Category</label>
              <input className="input" value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })} placeholder="GENERAL / TRUCK" />
            </div>
            <div>
              <label className="label">Interval (km)</label>
              <input type="number" min={1} className="input" value={form.intervalKm} onChange={(e) => setForm({ ...form, intervalKm: e.target.value })} />
            </div>
            <div>
              <label className="label">Interval (months)</label>
              <input type="number" min={1} className="input" value={form.intervalMonths} onChange={(e) => setForm({ ...form, intervalMonths: e.target.value })} />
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
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setShowForm(false)} className="btn-secondary">Cancel</button>
            <button type="submit" className="btn-primary">Save Plan</button>
          </div>
        </form>
      )}

      {loading ? <LoadingState /> : plans.length === 0 ? (
        <EmptyState title="No maintenance plans yet" description="Create a preventive maintenance plan based on mileage and/or months." />
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {plans.map((p) => (
            <div key={p.id} className="card p-5 space-y-2">
              <div className="flex items-start justify-between gap-2">
                <div>
                  <h3 className="font-semibold text-slate-900">{p.name}</h3>
                  <p className="text-xs text-slate-500">Category: {p.category}</p>
                </div>
                <Badge value={p.priority} />
              </div>
              {p.description && <p className="text-sm text-slate-600">{p.description}</p>}
              <div className="flex gap-4 pt-2 text-xs font-medium text-slate-700">
                {p.intervalKm && <span>Every {Number(p.intervalKm).toLocaleString()} km</span>}
                {p.intervalMonths && <span>Every {p.intervalMonths} months</span>}
              </div>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
