import React, { useEffect, useState } from 'react';
import { Upload, Trash2, Download } from 'lucide-react';
import { api, extractErrorMessage } from '../api/client';
import { DocumentCategory, FleetDocument, PageResponse } from '../types';
import { Badge, EmptyState, ErrorBanner, LoadingState } from '../components/ui';

export function DocumentsPage() {
  const [docs, setDocs] = useState<FleetDocument[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [title, setTitle] = useState('');
  const [category, setCategory] = useState<DocumentCategory>('MANUAL');
  const [uploading, setUploading] = useState(false);

  const load = async () => {
    setLoading(true);
    try {
      const res = await api.get<PageResponse<FleetDocument>>('/documents?size=50');
      setDocs(res.data.content);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => { load(); }, []);

  const upload = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!file) return;
    setUploading(true);
    setError('');
    try {
      const formData = new FormData();
      formData.append('file', file);
      const res = await api.post(`/documents?category=${category}&title=${encodeURIComponent(title || file.name)}`, formData, {
        headers: { 'Content-Type': 'multipart/form-data' },
      });
      if (res.status === 201) {
        setFile(null);
        setTitle('');
        await load();
      }
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setUploading(false);
    }
  };

  const remove = async (id: string) => {
    await api.delete(`/documents/${id}`);
    await load();
  };

  const download = async (doc: FleetDocument) => {
    const res = await api.get(`/documents/${doc.id}/download`, { responseType: 'blob' });
    const url = window.URL.createObjectURL(res.data);
    const a = document.createElement('a');
    a.href = url;
    a.download = doc.originalFilename;
    a.click();
    window.URL.revokeObjectURL(url);
  };

  return (
    <div className="space-y-5">
      <div>
        <h1 className="text-2xl font-bold text-slate-900">Documents & Manuals</h1>
        <p className="text-sm text-slate-500">PDF manuals uploaded here trigger Kafka → pgvector ingestion for the RAG assistant</p>
      </div>

      <ErrorBanner message={error} />

      <form onSubmit={upload} className="card p-5 grid grid-cols-1 md:grid-cols-4 gap-4 items-end">
        <div>
          <label className="label">Document Title</label>
          <input className="input" value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Brake System Manual" />
        </div>
        <div>
          <label className="label">Category</label>
          <select className="input" value={category} onChange={(e) => setCategory(e.target.value as DocumentCategory)}>
            <option value="MANUAL">Maintenance Manual (RAG)</option>
            <option value="INSPECTION_REPORT">Inspection Report</option>
            <option value="INVOICE">Invoice</option>
            <option value="REGISTRATION">Registration</option>
            <option value="OTHER">Other</option>
          </select>
        </div>
        <div>
          <label className="label">File (PDF / PNG / JPG / TXT)</label>
          <input type="file" required accept=".pdf,.png,.jpg,.jpeg,.txt" className="input py-1.5" onChange={(e) => setFile(e.target.files?.[0] || null)} />
        </div>
        <button type="submit" disabled={uploading || !file} className="btn-primary">
          <Upload className="h-4 w-4" /> {uploading ? 'Uploading...' : 'Upload Document'}
        </button>
      </form>

      {loading ? <LoadingState /> : docs.length === 0 ? (
        <EmptyState title="No documents uploaded" description="Upload a PDF maintenance manual to make it searchable in the AI Assistant." />
      ) : (
        <div className="card overflow-hidden">
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead className="bg-slate-50 text-left text-xs uppercase text-slate-500">
                <tr>
                  <th className="px-4 py-3">Title</th>
                  <th className="px-4 py-3">Category</th>
                  <th className="px-4 py-3">Storage</th>
                  <th className="px-4 py-3">Size</th>
                  <th className="px-4 py-3">RAG Status</th>
                  <th className="px-4 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {docs.map((d) => (
                  <tr key={d.id} className="hover:bg-slate-50">
                    <td className="px-4 py-3">
                      <div className="font-medium text-slate-900">{d.title}</div>
                      <div className="text-xs text-slate-500">{d.originalFilename}{d.pageCount ? ` • ${d.pageCount} pages` : ''}</div>
                    </td>
                    <td className="px-4 py-3 text-xs">{d.category.replace(/_/g, ' ')}</td>
                    <td className="px-4 py-3 text-xs font-mono">{d.storageProvider}</td>
                    <td className="px-4 py-3 text-xs">{(d.fileSizeBytes / 1024).toFixed(1)} KB</td>
                    <td className="px-4 py-3">
                      <Badge value={d.ingestionStatus} />
                      {d.ingestionError && <div className="text-[11px] text-red-600 mt-1 max-w-xs truncate" title={d.ingestionError}>{d.ingestionError}</div>}
                    </td>
                    <td className="px-4 py-3 text-right space-x-2">
                      <button onClick={() => download(d)} className="text-slate-600 hover:text-slate-900 cursor-pointer" title="Download">
                        <Download className="h-4 w-4 inline" />
                      </button>
                      <button onClick={() => remove(d.id)} className="text-red-600 hover:text-red-800 cursor-pointer" title="Delete">
                        <Trash2 className="h-4 w-4 inline" />
                      </button>
                    </td>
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
