import React, { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft } from 'lucide-react';
import { api, extractErrorMessage } from '../api/client';
import { FuelType, Vehicle, VehicleStatus } from '../types';
import { ErrorBanner, LoadingState } from '../components/ui';

export function VehicleFormPage() {
  const { id } = useParams();
  const isEdit = !!id;
  const navigate = useNavigate();

  const [form, setForm] = useState({
    vin: '', registrationNumber: '', make: '', model: '', category: 'TRUCK',
    manufacturingYear: new Date().getFullYear(), fuelType: 'DIESEL' as FuelType,
    currentOdometerKm: 0, status: 'ACTIVE' as VehicleStatus, version: 0
  });
  const [loading, setLoading] = useState(isEdit);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!isEdit) return;
    api.get<Vehicle>(`/vehicles/${id}`).then((res) => {
      const v = res.data;
      setForm({
        vin: v.vin, registrationNumber: v.registrationNumber, make: v.make, model: v.model,
        category: v.category, manufacturingYear: v.manufacturingYear, fuelType: v.fuelType,
        currentOdometerKm: v.currentOdometerKm, status: v.status, version: v.version
      });
    }).catch((err) => setError(extractErrorMessage(err))).finally(() => setLoading(false));
  }, [id, isEdit]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setSaving(true);
    setError('');
    try {
      if (isEdit) {
        await api.put(`/vehicles/${id}`, {
          registrationNumber: form.registrationNumber, make: form.make, model: form.model,
          category: form.category, manufacturingYear: Number(form.manufacturingYear),
          fuelType: form.fuelType, status: form.status, version: form.version
        });
        navigate(`/vehicles/${id}`);
      } else {
        const res = await api.post<Vehicle>('/vehicles', {
          vin: form.vin, registrationNumber: form.registrationNumber, make: form.make, model: form.model,
          category: form.category, manufacturingYear: Number(form.manufacturingYear),
          fuelType: form.fuelType, currentOdometerKm: Number(form.currentOdometerKm)
        });
        navigate(`/vehicles/${res.data.id}`);
      }
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setSaving(false);
    }
  };

  if (loading) return <LoadingState />;

  return (
    <div className="max-w-2xl space-y-5">
      <div>
        <Link to="/vehicles" className="inline-flex items-center gap-1 text-xs text-slate-500 hover:text-slate-900 mb-1">
          <ArrowLeft className="h-3.5 w-3.5" /> Back to Vehicles
        </Link>
        <h1 className="text-2xl font-bold text-slate-900">{isEdit ? 'Edit Vehicle' : 'Register Vehicle'}</h1>
      </div>

      <ErrorBanner message={error} />

      <form onSubmit={handleSubmit} className="card p-6 space-y-4">
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="label">VIN</label>
            <input required disabled={isEdit} className="input disabled:bg-slate-100" value={form.vin} onChange={(e) => setForm({ ...form, vin: e.target.value })} placeholder="1HGCM82633A004352" />
          </div>
          <div>
            <label className="label">Registration Number</label>
            <input required className="input" value={form.registrationNumber} onChange={(e) => setForm({ ...form, registrationNumber: e.target.value })} placeholder="MH-12-AB-1234" />
          </div>
          <div>
            <label className="label">Make</label>
            <input required className="input" value={form.make} onChange={(e) => setForm({ ...form, make: e.target.value })} placeholder="Tata" />
          </div>
          <div>
            <label className="label">Model</label>
            <input required className="input" value={form.model} onChange={(e) => setForm({ ...form, model: e.target.value })} placeholder="Prima 5530.S" />
          </div>
          <div>
            <label className="label">Category</label>
            <input className="input" value={form.category} onChange={(e) => setForm({ ...form, category: e.target.value })} placeholder="TRUCK / VAN / SEDAN" />
          </div>
          <div>
            <label className="label">Manufacturing Year</label>
            <input type="number" required min={1980} max={2100} className="input" value={form.manufacturingYear} onChange={(e) => setForm({ ...form, manufacturingYear: Number(e.target.value) })} />
          </div>
          <div>
            <label className="label">Fuel Type</label>
            <select className="input" value={form.fuelType} onChange={(e) => setForm({ ...form, fuelType: e.target.value as FuelType })}>
              <option value="DIESEL">Diesel</option>
              <option value="PETROL">Petrol</option>
              <option value="ELECTRIC">Electric</option>
              <option value="HYBRID">Hybrid</option>
              <option value="CNG">CNG</option>
            </select>
          </div>
          {isEdit ? (
            <div>
              <label className="label">Status</label>
              <select className="input" value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value as VehicleStatus })}>
                <option value="ACTIVE">Active</option>
                <option value="IN_MAINTENANCE">In Maintenance</option>
                <option value="OUT_OF_SERVICE">Out of Service</option>
                <option value="DECOMMISSIONED">Decommissioned</option>
              </select>
            </div>
          ) : (
            <div>
              <label className="label">Current Odometer (km)</label>
              <input type="number" min={0} step="0.01" required className="input" value={form.currentOdometerKm} onChange={(e) => setForm({ ...form, currentOdometerKm: Number(e.target.value) })} />
            </div>
          )}
        </div>
        <div className="flex justify-end gap-2 pt-2">
          <Link to="/vehicles" className="btn-secondary">Cancel</Link>
          <button type="submit" disabled={saving} className="btn-primary">{saving ? 'Saving...' : isEdit ? 'Save Changes' : 'Register Vehicle'}</button>
        </div>
      </form>
    </div>
  );
}
