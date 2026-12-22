import React, { useEffect, useState } from 'react';
import { api, extractErrorMessage } from '../api/client';
import { OrgMember, OrganizationInfo, Role } from '../types';
import { useAuth } from '../context/AuthContext';
import { Badge, ErrorBanner, LoadingState } from '../components/ui';

export function SettingsPage() {
  const { user, hasRole } = useAuth();
  const [org, setOrg] = useState<OrganizationInfo | null>(null);
  const [members, setMembers] = useState<OrgMember[]>([]);
  const [orgForm, setOrgForm] = useState({ name: '', industry: '' });
  const [inviteForm, setInviteForm] = useState({ email: '', fullName: '', temporaryPassword: '', role: 'FLEET_MANAGER' as Role });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [savedMsg, setSavedMsg] = useState('');

  const canAdmin = hasRole('SUPER_ADMIN', 'FLEET_ADMIN');

  const load = async () => {
    setLoading(true);
    try {
      const orgRes = await api.get<OrganizationInfo>('/organization');
      setOrg(orgRes.data);
      setOrgForm({ name: orgRes.data.name, industry: orgRes.data.industry || '' });
      if (hasRole('SUPER_ADMIN', 'FLEET_ADMIN', 'FLEET_MANAGER')) {
        const memRes = await api.get<OrgMember[]>('/organization/members');
        setMembers(memRes.data);
      }
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, []);

  const saveOrg = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    setSavedMsg('');
    try {
      await api.put('/organization', orgForm);
      setSavedMsg('Organization details updated.');
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  const invite = async (e: React.FormEvent) => {
    e.preventDefault();
    setError('');
    try {
      await api.post('/organization/members', inviteForm);
      setInviteForm({ email: '', fullName: '', temporaryPassword: '', role: 'FLEET_MANAGER' });
      await load();
    } catch (err) {
      setError(extractErrorMessage(err));
    }
  };

  if (loading) return <LoadingState />;

  return (
    <div className="space-y-6 max-w-4xl">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Organization & Settings</h1>
        <p className="text-sm text-slate-500">Manage tenant profile, members, and role-based access</p>
      </div>

      <ErrorBanner message={error} />
      {savedMsg && <div className="rounded-lg border border-emerald-200 bg-emerald-50 px-4 py-2.5 text-sm text-emerald-700">{savedMsg}</div>}

      <div className="card p-5 space-y-4">
        <h2 className="text-sm font-semibold text-slate-900">Your Profile</h2>
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 text-sm">
          <div><div className="label">Name</div><div>{user?.fullName}</div></div>
          <div><div className="label">Email</div><div>{user?.email}</div></div>
          <div><div className="label">Role</div><Badge value={user?.role || ''} /></div>
        </div>
      </div>

      {org && (
        <form onSubmit={saveOrg} className="card p-5 space-y-4">
          <h2 className="text-sm font-semibold text-slate-900">Organization Profile (Tenant ID: <span className="font-mono text-xs text-slate-500">{org.id}</span>)</h2>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="label">Organization Name</label>
              <input disabled={!canAdmin} className="input" value={orgForm.name} onChange={(e) => setOrgForm({ ...orgForm, name: e.target.value })} />
            </div>
            <div>
              <label className="label">Industry</label>
              <input disabled={!canAdmin} className="input" value={orgForm.industry} onChange={(e) => setOrgForm({ ...orgForm, industry: e.target.value })} />
            </div>
          </div>
          {canAdmin && <button type="submit" className="btn-primary">Save Organization</button>}
        </form>
      )}

      {members.length > 0 && (
        <div className="card p-5 space-y-4">
          <h2 className="text-sm font-semibold text-slate-900">Members</h2>
          <table className="w-full text-sm">
            <thead className="text-left text-xs uppercase text-slate-500 border-b border-slate-100">
              <tr><th className="py-2">Name</th><th className="py-2">Email</th><th className="py-2">Role</th><th className="py-2">Status</th></tr>
            </thead>
            <tbody className="divide-y divide-slate-100">
              {members.map((m) => (
                <tr key={m.membershipId}>
                  <td className="py-2 font-medium">{m.fullName}</td>
                  <td className="py-2 text-slate-600">{m.email}</td>
                  <td className="py-2"><Badge value={m.role} /></td>
                  <td className="py-2"><Badge value={m.active ? 'ACTIVE' : 'DECOMMISSIONED'} /></td>
                </tr>
              ))}
            </tbody>
          </table>

          {canAdmin && (
            <form onSubmit={invite} className="pt-4 border-t border-slate-100 grid grid-cols-1 sm:grid-cols-5 gap-3 items-end">
              <div><label className="label">Full Name</label><input required className="input" value={inviteForm.fullName} onChange={(e) => setInviteForm({ ...inviteForm, fullName: e.target.value })} /></div>
              <div><label className="label">Email</label><input type="email" required className="input" value={inviteForm.email} onChange={(e) => setInviteForm({ ...inviteForm, email: e.target.value })} /></div>
              <div><label className="label">Temp Password</label><input type="password" required minLength={8} className="input" value={inviteForm.temporaryPassword} onChange={(e) => setInviteForm({ ...inviteForm, temporaryPassword: e.target.value })} /></div>
              <div>
                <label className="label">Role</label>
                <select className="input" value={inviteForm.role} onChange={(e) => setInviteForm({ ...inviteForm, role: e.target.value as Role })}>
                  <option value="FLEET_ADMIN">Fleet Admin</option>
                  <option value="FLEET_MANAGER">Fleet Manager</option>
                  <option value="TECHNICIAN">Technician</option>
                </select>
              </div>
              <button type="submit" className="btn-primary">Add Member</button>
            </form>
          )}
        </div>
      )}
    </div>
  );
}
