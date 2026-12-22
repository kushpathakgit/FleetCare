import React, { useEffect, useState } from 'react';
import { Bot, Send, FileText, Info } from 'lucide-react';
import { api, extractErrorMessage } from '../api/client';
import { RagAnswer } from '../types';
import { ErrorBanner } from '../components/ui';

interface Message {
  role: 'user' | 'assistant';
  text: string;
  sources?: RagAnswer['sources'];
  sufficient?: boolean;
}

export function AiAssistantPage() {
  const [status, setStatus] = useState<{ enabled: boolean; configured: boolean; rateLimitPerMinute: number; indexedChunks: number } | null>(null);
  const [messages, setMessages] = useState<Message[]>([]);
  const [question, setQuestion] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    api.get('/ai/status').then((res) => setStatus(res.data)).catch(() => {});
  }, []);

  const ask = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!question.trim()) return;
    const q = question.trim();
    setMessages((prev) => [...prev, { role: 'user', text: q }]);
    setQuestion('');
    setLoading(true);
    setError('');
    try {
      const res = await api.post<RagAnswer>('/ai/assistant/ask', { question: q });
      setMessages((prev) => [...prev, {
        role: 'assistant', text: res.data.answer, sources: res.data.sources, sufficient: res.data.sufficientEvidence
      }]);
    } catch (err) {
      setError(extractErrorMessage(err));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="space-y-5 max-w-4xl">
      <div>
        <h1 className="text-2xl font-bold text-slate-900 flex items-center gap-2"><Bot className="h-6 w-6 text-sky-600" /> AI Maintenance Assistant</h1>
        <p className="text-sm text-slate-500">Organization-isolated RAG assistant grounded strictly in your uploaded maintenance manuals</p>
      </div>

      {status && (
        <div className={`rounded-lg border px-4 py-3 text-sm flex items-start gap-2 ${status.configured ? 'border-emerald-200 bg-emerald-50 text-emerald-800' : 'border-amber-200 bg-amber-50 text-amber-800'}`}>
          <Info className="h-4 w-4 mt-0.5 shrink-0" />
          <div>
            {status.configured ? (
              <span>AI provider active • <strong>{status.indexedChunks}</strong> indexed manual chunks in pgvector • Rate limit: {status.rateLimitPerMinute} req/min</span>
            ) : (
              <span>AI provider not configured. Set <code>AI_ENABLED=true</code> and <code>SPRING_AI_OPENAI_API_KEY</code> in your environment to enable live RAG answers. Core FleetCare workflows remain fully operational.</span>
            )}
          </div>
        </div>
      )}

      <ErrorBanner message={error} />

      <div className="card flex flex-col h-[520px]">
        <div className="flex-1 overflow-y-auto p-5 space-y-4">
          {messages.length === 0 ? (
            <div className="h-full flex flex-col items-center justify-center text-center text-slate-400">
              <Bot className="h-10 w-10 mb-2" />
              <p className="text-sm font-medium text-slate-600">Ask a question about your uploaded maintenance manuals</p>
              <p className="text-xs mt-1">Example: "What is the recommended maintenance interval for the braking system?"</p>
            </div>
          ) : messages.map((m, i) => (
            <div key={i} className={`flex ${m.role === 'user' ? 'justify-end' : 'justify-start'}`}>
              <div className={`max-w-[85%] rounded-xl px-4 py-3 text-sm ${m.role === 'user' ? 'bg-slate-900 text-white' : 'bg-slate-100 text-slate-900'}`}>
                <p className="whitespace-pre-wrap">{m.text}</p>
                {m.sources && m.sources.length > 0 && (
                  <div className="mt-3 pt-2 border-t border-slate-200 space-y-1">
                    <div className="text-[11px] font-semibold uppercase tracking-wide text-slate-500">Sources</div>
                    {m.sources.map((s, j) => (
                      <div key={j} className="text-xs text-slate-600 flex items-center gap-1.5">
                        <FileText className="h-3.5 w-3.5 text-sky-600 shrink-0" />
                        <span>{s.documentTitle} (p. {s.pageNumber}) — similarity {s.similarity}</span>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>
          ))}
        </div>

        <form onSubmit={ask} className="p-4 border-t border-slate-200 flex gap-2">
          <input className="input flex-1" value={question} onChange={(e) => setQuestion(e.target.value)}
            placeholder="Ask about braking intervals, oil viscosity, inspection steps..." disabled={loading} />
          <button type="submit" disabled={loading || !question.trim()} className="btn-primary">
            <Send className="h-4 w-4" /> Ask
          </button>
        </form>
      </div>
    </div>
  );
}
