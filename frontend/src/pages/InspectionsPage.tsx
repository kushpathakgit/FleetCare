import React, { useEffect, useState } from 'react';
import { Plus, Sparkles, CheckCircle2, AlertTriangle } from 'lucide-react';
import { api, extractErrorMessage } from '../api/client';
import { AiSummaryResult, Inspection, PageResponse, Vehicle } from '../types';
import { Badge, EmptyState, ErrorBanner, LoadingState } from '../components/ui';

export function InspectionsPage() {
  const [inspections, setInspections] = useState<Inspection[]>([]);
  const [vehicles, setVehicles] = useState<Vehicle[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({
    vehicleId: '', overallCondition: 'NEEDS_ATTENTION', observations: '', odometerKm: '',
    defectComponent: '', defectSeverity: 'MEDIUM', defectDescription: ''
  });
  const [aiResult, setAiResult] = useState<Record<string, AiSummaryResult>>({});
  const [aiBusyId, setAiBusyId] = useState<string | null>(null);

  const load = async () => {
    setLoading(true);
    try {
      const [ins, veh] = await Promise.all([
        api.get<PageResponse<Inspection>>('/inspections?size=25'),
        api.get<PageResponse<Vehicle>>('/vehicles?size=100'),
      ]);
      setInspections(ins.data.content);
      setVehicles(veh.data.content);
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
      const defects = form.defectComponent
        ? [{ component: form.defectComponent, severity: form.defectSeverity, description: form.defectDescription || form.observations }]
        : [];
      await api.post('/inspections', {
        vehicleId: form.vehicleId,
        overallCondition: form.overallCondition,
        observations: form.observations,
        odometerKm: form.odometerKm ? Number(form.odometerKm) : null,
        defects,
      });
      setShowForm(false);
      setForm({ vehicleId: '', overallCondition: 'NEEDS_ATTENTION', observations: '', odometerKm: '', defectComponent: '', defectSeverity: 'MEDIUM', defectDescription: '' });
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  const submitInspection = async (id: string, createFollowUpWorkOrder: boolean) => {
    setError('');
    try {
      await api.post(`/inspections/${id}/submit`, { createFollowUpWorkOrder });
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  const summarizeWithAi = async (ins: Inspection) => {
    setError('');
    setAiBusyId(ins.id);
    try {
      const res = await api.post<AiSummaryResult>('/ai/inspections/summarize', {
        observations: ins.observations,
        inspectionId: ins.id,
      });
      setAiResult((prev) => ({ ...prev, [ins.id]: res.data }));
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setAiBusyId(null);
    }
  };

  return (
    <div className="space-y-5">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Inspections</h1>
          <p className="text-sm text-slate-500">Record vehicle condition, defects, follow-up work orders, and AI triage summaries</p>
        </div>
        <button onClick={() => setShowForm(!showForm)} className="btn-primary"><Plus className="h-4 w-4" /> New Inspection</button>
      </div>

      <ErrorBanner message={error} />

      {showForm && (
        <form onSubmit={create} className="card p-5 space-y-4">
          <h2 className="text-sm font-semibold text-slate-900">Create Inspection Report</h2>
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            <div>
              <label className="label">Vehicle</label>
              <select required className="input" value={form.vehicleId} onChange={(e) => setForm({ ...form, vehicleId: e.target.value })}>
                <option value="">Select vehicle...</option>
                {vehicles.map((v) => <option key={v.id} value={v.id}>{v.registrationNumber} — {v.make} {v.model}</option>)}
              </select>
            </div>
            <div>
              <label className="label">Condition</label>
              <select className="input" value={form.overallCondition} onChange={(e) => setForm({ ...form, overallCondition: e.target.value })}>
                <option value="GOOD">Good</option>
                <option value="NEEDS_ATTENTION">Needs Attention</option>
                <option value="CRITICAL">Critical</option>
              </select>
            </div>
            <div>
              <label className="label">Odometer (km)</label>
              <input type="number" step="0.01" className="input" value={form.odometerKm} onChange={(e) => setForm({ ...form, odometerKm: e.target.value })} />
            </div>
            <div className="md:col-span-3">
              <label className="label">Observations</label>
              <textarea required rows={3} className="input" value={form.observations} onChange={(e) => setForm({ ...form, observations: e.target.value })} placeholder="Vehicle makes unusual noise while braking. Brake pads appear worn. Steering feels slightly unstable." />
            </div>
            <div>
              <label className="label">Defect Component (optional)</label>
              <input className="input" value={form.defectComponent} onChange={(e) => setForm({ ...form, defectComponent: e.target.value })} placeholder="Brake Pads" />
            </div>
            <div>
              <label className="label">Defect Severity</label>
              <select className="input" value={form.defectSeverity} onChange={(e) => setForm({ ...form, defectSeverity: e.target.value })}>
                <option value="LOW">Low</option>
                <option value="MEDIUM">Medium</option>
                <option value="HIGH">High</option>
                <option value="CRITICAL">Critical</option>
              </select>
            </div>
            <div>
              <label className="label">Defect Detail</label>
              <input className="input" value={form.defectDescription} onChange={(e) => setForm({ ...form, defectDescription: e.target.value })} placeholder="Front left pad below 3mm" />
            </div>
          </div>
          <div className="flex justify-end gap-2">
            <button type="button" onClick={() => setShowForm(false)} className="btn-secondary">Cancel</button>
            <button type="submit" className="btn-primary">Save Draft</button>
          </div>
        </form>
      )}

      {loading ? <LoadingState /> : inspections.length === 0 ? (
        <EmptyState title="No inspections yet" description="Create an inspection report to log observations and defects." />
      ) : (
        <div className="space-y-4">
          {inspections.map((ins) => {
            const parsedStored: AiSummaryResult | null = aiResult[ins.id] || (ins.aiSummaryJson ? (() => {
              try { return JSON.parse(ins.aiSummaryJson); } catch { return null; }
            })() : null);

            return (
              <div key={ins.id} className="card p-5 space-y-3">
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div>
                    <div className="flex items-center gap-2">
                      <span className="font-semibold text-slate-900">{ins.vehicleRegistration}</span>
                      <Badge value={ins.overallCondition} />
                      <Badge value={ins.status} />
                    </div>
                    <p className="text-xs text-slate-500 mt-0.5">{ins.vehicleLabel} • {new Date(ins.createdAt).toLocaleString()}</p>
                  </div>
                  <div className="flex flex-wrap gap-2">
                    <button onClick={() => summarizeWithAi(ins)} disabled={aiBusyId === ins.id} className="btn-secondary text-xs py-1.5">
                      <Sparkles className="h-3.5 w-3.5 text-sky-600" />
                      {aiBusyId === ins.id ? 'Summarizing...' : 'AI Summarize'}
                    </button>
                    {ins.status === 'DRAFT' && (
                      <button onClick={() => submitInspection(ins.id, ins.overallCondition !== 'GOOD')} className="btn-primary text-xs py-1.5">
                        <CheckCircle2 className="h-3.5 w-3.5" />
                        {ins.overallCondition !== 'GOOD' ? 'Submit + Create WO' : 'Submit Inspection'}
                      </button>
                    )}
                  </div>
                </div>

                <p className="text-sm text-slate-700">{ins.observations}</p>

                {ins.defects.length > 0 && (
                  <div className="flex flex-wrap gap-2">
                    {ins.defects.map((d, i) => (
                      <span key={d.id || i} className="text-xs rounded-md bg-slate-100 px-2.5 py-1 text-slate-700">
                        <strong>{d.component}</strong> ({d.severity}): {d.description}
                      </span>
                    ))}
                  </div>
                )}

                {parsedStored && (
                  <div className="rounded-lg border border-sky-200 bg-sky-50/70 p-4 text-sm space-y-2">
                    <div className="flex items-center justify-between gap-2">
                      <span className="font-semibold text-sky-900 flex items-center gap-1.5"><Sparkles className="h-4 w-4" /> AI Triage Suggestion</span>
                      <span className="inline-flex items-center gap-1 text-xs font-medium text-amber-800 bg-amber-100 px-2 py-0.5 rounded-full">
                        <AlertTriangle className="h-3 w-3" /> Technician Review Required
                      </span>
                    </div>
                    <p className="text-slate-800">{parsedStored.summary}</p>
                    <div className="flex flex-wrap gap-3 text-xs text-slate-700">
                      <span>Category: <strong>{parsedStored.suggestedMaintenanceCategory}</strong></span>
                      <span>Suggested Priority: <strong>{parsedStored.prioritySuggestion}</strong></span>
                    </div>
                  </div>
                )}
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
