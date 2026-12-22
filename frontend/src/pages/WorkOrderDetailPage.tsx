import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, CheckCircle2, UserPlus } from 'lucide-react';
import { api, extractErrorMessage } from '../api/client';
import { Technician, WorkOrder, WorkOrderPart } from '../types';
import { Badge, ErrorBanner, LoadingState } from '../components/ui';

export function WorkOrderDetailPage() {
  const { id } = useParams();
  const [wo, setWo] = useState<WorkOrder | null>(null);
  const [parts, setParts] = useState<WorkOrderPart[]>([]);
  const [technicians, setTechnicians] = useState<Technician[]>([]);
  const [selectedTech, setSelectedTech] = useState('');
  const [partForm, setPartForm] = useState({ partName: '', partNumber: '', quantity: 1, unitCost: 0 });
  const [completeForm, setCompleteForm] = useState({ repairNotes: '', odometerKm: '', actualCost: '' });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const load = async () => {
    if (!id) return;
    setLoading(true);
    setError('');
    try {
      const [detail, techs] = await Promise.all([
        api.get<{ workOrder: WorkOrder; parts: WorkOrderPart[] }>(`/work-orders/${id}`),
        api.get<Technician[]>('/technicians'),
      ]);
      setWo(detail.data.workOrder);
      setParts(detail.data.parts);
      setTechnicians(techs.data.filter((t) => t.active));
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, [id]);

  const transition = async (targetStatus: string) => {
    if (!wo) return;
    setError('');
    try {
      await api.post(`/work-orders/${wo.id}/transition`, { targetStatus, version: wo.version });
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  const assign = async () => {
    if (!wo || !selectedTech) return;
    setError('');
    try {
      await api.post(`/work-orders/${wo.id}/assign`, { technicianId: selectedTech, version: wo.version });
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  const addPart = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wo) return;
    setError('');
    try {
      await api.post(`/work-orders/${wo.id}/parts`, {
        partName: partForm.partName, partNumber: partForm.partNumber,
        quantity: Number(partForm.quantity), unitCost: Number(partForm.unitCost)
      });
      setPartForm({ partName: '', partNumber: '', quantity: 1, unitCost: 0 });
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  const complete = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!wo) return;
    setError('');
    try {
      await api.post(`/work-orders/${wo.id}/complete`, {
        repairNotes: completeForm.repairNotes,
        odometerKm: completeForm.odometerKm ? Number(completeForm.odometerKm) : null,
        actualCost: completeForm.actualCost ? Number(completeForm.actualCost) : null,
        version: wo.version,
      });
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  if (loading && !wo) return <LoadingState />;
  if (!wo) return <ErrorBanner message={error || 'Work order not found'} />;

  const partsTotal = parts.reduce((acc, p) => acc + Number(p.lineTotal), 0);

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <Link to="/work-orders" className="inline-flex items-center gap-1 text-xs text-slate-500 hover:text-slate-900 mb-1">
            <ArrowLeft className="h-3.5 w-3.5" /> Back to Work Orders
          </Link>
          <div className="flex flex-wrap items-center gap-2.5">
            <h1 className="text-2xl font-bold text-slate-900">{wo.workOrderNumber}</h1>
            <Badge value={wo.status} />
            <Badge value={wo.priority} />
          </div>
          <p className="text-sm text-slate-600 mt-1">{wo.title} • {wo.vehicleRegistration} ({wo.vehicleLabel})</p>
        </div>
        <div className="flex flex-wrap gap-2">
          {wo.allowedNextStatuses
            .filter((s) => s !== 'COMPLETED' && s !== 'ASSIGNED')
            .map((next) => (
              <button key={next} onClick={() => transition(next)} className={next === 'CANCELLED' ? 'btn-danger' : 'btn-secondary'}>
                Move to {next.replace(/_/g, ' ')}
              </button>
            ))}
        </div>
      </div>

      <ErrorBanner message={error} />

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="card p-5 space-y-4 lg:col-span-2">
          <h2 className="text-sm font-semibold text-slate-900">Details</h2>
          <p className="text-sm text-slate-700">{wo.description || 'No description provided.'}</p>
          {wo.repairNotes && (
            <div className="rounded-lg bg-slate-50 p-3 text-sm whitespace-pre-wrap text-slate-700 border border-slate-200">
              <div className="text-xs font-semibold uppercase text-slate-500 mb-1">Repair Notes</div>
              {wo.repairNotes}
            </div>
          )}

          <div className="pt-2">
            <h3 className="text-sm font-semibold text-slate-900 mb-2">Parts & Materials (Total: ${partsTotal.toFixed(2)})</h3>
            {parts.length > 0 && (
              <table className="w-full text-sm mb-4">
                <thead className="text-left text-xs uppercase text-slate-500 border-b border-slate-100">
                  <tr>
                    <th className="py-1.5">Part</th>
                    <th className="py-1.5">Qty</th>
                    <th className="py-1.5 text-right">Unit Cost</th>
                    <th className="py-1.5 text-right">Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {parts.map((p) => (
                    <tr key={p.id}>
                      <td className="py-1.5">{p.partName} <span className="text-xs text-slate-400">{p.partNumber}</span></td>
                      <td className="py-1.5">{p.quantity}</td>
                      <td className="py-1.5 text-right font-mono">${Number(p.unitCost).toFixed(2)}</td>
                      <td className="py-1.5 text-right font-mono">${Number(p.lineTotal).toFixed(2)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
            {wo.status !== 'COMPLETED' && wo.status !== 'CANCELLED' && (
              <form onSubmit={addPart} className="grid grid-cols-1 sm:grid-cols-5 gap-2">
                <input required className="input sm:col-span-2" placeholder="Part name" value={partForm.partName} onChange={(e) => setPartForm({ ...partForm, partName: e.target.value })} />
                <input className="input" placeholder="Part #" value={partForm.partNumber} onChange={(e) => setPartForm({ ...partForm, partNumber: e.target.value })} />
                <input type="number" min={1} className="input" placeholder="Qty" value={partForm.quantity} onChange={(e) => setPartForm({ ...partForm, quantity: Number(e.target.value) })} />
                <div className="flex gap-2">
                  <input type="number" min={0} step="0.01" className="input" placeholder="Cost" value={partForm.unitCost} onChange={(e) => setPartForm({ ...partForm, unitCost: Number(e.target.value) })} />
                  <button type="submit" className="btn-secondary shrink-0">Add</button>
                </div>
              </form>
            )}
          </div>
        </div>

        <div className="space-y-6">
          <div className="card p-5 space-y-3">
            <h2 className="text-sm font-semibold text-slate-900 flex items-center gap-2"><UserPlus className="h-4 w-4" /> Technician Assignment</h2>
            <div className="text-sm">Current: <span className="font-semibold">{wo.assignedTechnicianName || 'Unassigned'}</span></div>
            {wo.status !== 'COMPLETED' && wo.status !== 'CANCELLED' && (
              <>
                <select className="input" value={selectedTech} onChange={(e) => setSelectedTech(e.target.value)}>
                  <option value="">Select technician...</option>
                  {technicians.map((t) => (
                    <option key={t.id} value={t.id}>{t.fullName} ({t.activeWorkOrderCount} active)</option>
                  ))}
                </select>
                <button disabled={!selectedTech} onClick={assign} className="btn-secondary w-full">Assign Technician</button>
                <p className="text-[11px] text-slate-500">Work order must be TRIAGED before assigning.</p>
              </>
            )}
          </div>

          {wo.status === 'IN_PROGRESS' && (
            <form onSubmit={complete} className="card p-5 space-y-3 border-emerald-200 bg-emerald-50/40">
              <h2 className="text-sm font-semibold text-emerald-900 flex items-center gap-2">
                <CheckCircle2 className="h-4 w-4" /> Complete Work Order
              </h2>
              <div>
                <label className="label">Repair Notes</label>
                <textarea className="input" rows={2} value={completeForm.repairNotes} onChange={(e) => setCompleteForm({ ...completeForm, repairNotes: e.target.value })} placeholder="Replaced pads and tested braking..." />
              </div>
              <div>
                <label className="label">Odometer at Completion (km)</label>
                <input type="number" step="0.01" className="input" value={completeForm.odometerKm} onChange={(e) => setCompleteForm({ ...completeForm, odometerKm: e.target.value })} placeholder="Leave blank for current" />
              </div>
              <div>
                <label className="label">Final Cost ($)</label>
                <input type="number" step="0.01" className="input" value={completeForm.actualCost} onChange={(e) => setCompleteForm({ ...completeForm, actualCost: e.target.value })} placeholder={`Default: $${partsTotal.toFixed(2)}`} />
              </div>
              <button type="submit" className="btn-primary w-full bg-emerald-700 hover:bg-emerald-800">Complete Atomically</button>
            </form>
          )}
        </div>
      </div>
    </div>
  );
}
