import React, { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, Gauge, Edit3 } from 'lucide-react';
import { api, extractErrorMessage } from '../api/client';
import { MaintenanceRecord, OdometerReading, PageResponse, Vehicle } from '../types';
import { Badge, ErrorBanner, LoadingState } from '../components/ui';

export function VehicleDetailPage() {
  const { id } = useParams();
  const [vehicle, setVehicle] = useState<Vehicle | null>(null);
  const [readings, setReadings] = useState<OdometerReading[]>([]);
  const [history, setHistory] = useState<MaintenanceRecord[]>([]);
  const [newReading, setNewReading] = useState('');
  const [notes, setNotes] = useState('');
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [saving, setSaving] = useState(false);

  const load = async () => {
    if (!id) return;
    setLoading(true);
    setError('');
    try {
      const [v, odo, hist] = await Promise.all([
        api.get<Vehicle>(`/vehicles/${id}`),
        api.get<PageResponse<OdometerReading>>(`/vehicles/${id}/odometer?size=15`),
        api.get<PageResponse<MaintenanceRecord>>(`/work-orders/maintenance-history?vehicleId=${id}&size=15`),
      ]);
      setVehicle(v.data);
      setReadings(odo.data.content);
      setHistory(hist.data.content);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, [id]);

  const submitOdometer = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!id) return;
    setSaving(true);
    setError('');
    try {
      await api.post(`/vehicles/${id}/odometer`, { readingKm: Number(newReading), source: 'MANUAL', notes });
      setNewReading('');
      setNotes('');
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  if (loading && !vehicle) return <LoadingState />;
  if (!vehicle) return <ErrorBanner message={error || 'Vehicle not found'} />;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <Link to="/vehicles" className="inline-flex items-center gap-1 text-xs text-slate-500 hover:text-slate-900 mb-1">
            <ArrowLeft className="h-3.5 w-3.5" /> Back to Vehicles
          </Link>
          <div className="flex items-center gap-3">
            <h1 className="text-2xl font-bold text-slate-900">{vehicle.registrationNumber}</h1>
            <Badge value={vehicle.status} />
          </div>
          <p className="text-sm text-slate-500">{vehicle.make} {vehicle.model} • {vehicle.manufacturingYear} • {vehicle.fuelType} • VIN: {vehicle.vin}</p>
        </div>
        <Link to={`/vehicles/${vehicle.id}/edit`} className="btn-secondary"><Edit3 className="h-4 w-4" /> Edit</Link>
      </div>

      <ErrorBanner message={error} />

      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="card p-5 space-y-3">
          <div className="flex items-center gap-2 text-sm font-semibold text-slate-900">
            <Gauge className="h-4 w-4 text-sky-600" /> Record Odometer Reading
          </div>
          <div className="text-2xl font-bold font-mono text-slate-900">{Number(vehicle.currentOdometerKm).toLocaleString()} km</div>
          <p className="text-xs text-slate-500">Readings must be monotonically increasing (locked transaction).</p>
          <form onSubmit={submitOdometer} className="space-y-3 pt-2">
            <div>
              <label className="label">New Reading (km)</label>
              <input type="number" step="0.01" required className="input" value={newReading} onChange={(e) => setNewReading(e.target.value)} />
            </div>
            <div>
              <label className="label">Notes</label>
              <input className="input" value={notes} onChange={(e) => setNotes(e.target.value)} placeholder="Monthly audit" />
            </div>
            <button type="submit" disabled={saving} className="btn-primary w-full">Record Reading</button>
          </form>
        </div>

        <div className="card p-5 lg:col-span-2">
          <h2 className="text-sm font-semibold text-slate-900 mb-3">Odometer History</h2>
          {readings.length === 0 ? (
            <p className="text-sm text-slate-400">No odometer readings recorded yet.</p>
          ) : (
            <div className="overflow-x-auto">
              <table className="w-full text-sm">
                <thead className="text-left text-xs uppercase text-slate-500 border-b border-slate-100">
                  <tr>
                    <th className="py-2">Recorded</th>
                    <th className="py-2">Reading (km)</th>
                    <th className="py-2">Source</th>
                    <th className="py-2">Notes</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {readings.map((r) => (
                    <tr key={r.id}>
                      <td className="py-2 text-slate-600">{new Date(r.recordedAt).toLocaleString()}</td>
                      <td className="py-2 font-mono font-semibold">{Number(r.readingKm).toLocaleString()}</td>
                      <td className="py-2 text-xs">{r.source}</td>
                      <td className="py-2 text-slate-500">{r.notes || '-'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </div>

      <div className="card p-5">
        <h2 className="text-sm font-semibold text-slate-900 mb-3">Maintenance History</h2>
        {history.length === 0 ? (
          <p className="text-sm text-slate-400">No completed maintenance records for this vehicle yet.</p>
        ) : (
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="text-left text-xs uppercase text-slate-500 border-b border-slate-100">
                <tr>
                  <th className="py-2">Service Date</th>
                  <th className="py-2">Odometer</th>
                  <th className="py-2">Summary</th>
                  <th className="py-2 text-right">Total Cost</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {history.map((m) => (
                  <tr key={m.id}>
                    <td className="py-2">{m.serviceDate}</td>
                    <td className="py-2 font-mono">{Number(m.odometerKm).toLocaleString()} km</td>
                    <td className="py-2">{m.summary}</td>
                    <td className="py-2 text-right font-mono">${Number(m.totalCost).toFixed(2)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </div>
  );
}
