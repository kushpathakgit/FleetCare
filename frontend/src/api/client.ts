import axios from 'axios';

const baseURL = import.meta.env.VITE_API_BASE_URL || '/api/v1';

export const api = axios.create({
  baseURL,
  headers: { 'Content-Type': 'application/json' },
});

api.interceptors.request.use((config) => {
  const token = localStorage.getItem('fc_access_token');
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

let refreshingPromise: Promise<string | null> | null = null;

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const original = error.config;
    if (error.response?.status === 401 && !original._retry && !original.url?.includes('/auth/')) {
      original._retry = true;
      const refreshToken = localStorage.getItem('fc_refresh_token');
      if (!refreshToken) {
        clearAuth();
        return Promise.reject(error);
      }

      if (!refreshingPromise) {
        refreshingPromise = axios
          .post(`${baseURL}/auth/refresh`, { refreshToken })
          .then((res) => {
            localStorage.setItem('fc_access_token', res.data.accessToken);
            localStorage.setItem('fc_refresh_token', res.data.refreshToken);
            localStorage.setItem('fc_user', JSON.stringify(res.data.user));
            return res.data.accessToken as string;
          })
          .catch(() => {
            clearAuth();
            window.location.href = '/login';
            return null;
          })
          .finally(() => {
            refreshingPromise = null;
          });
      }

      const newToken = await refreshingPromise;
      if (newToken) {
        original.headers.Authorization = `Bearer ${newToken}`;
        return api(original);
      }
    }
    return Promise.reject(error);
  }
);

export function clearAuth() {
  localStorage.removeItem('fc_access_token');
  localStorage.removeItem('fc_refresh_token');
  localStorage.removeItem('fc_user');
}

export function extractErrorMessage(err: unknown): string {
  if (axios.isAxiosError(err)) {
    const data = err.response?.data as { message?: string; fieldErrors?: Record<string, string> } | undefined;
    if (data?.fieldErrors) {
      return Object.entries(data.fieldErrors).map(([k, v]) => `${k}: ${v}`).join(', ');
    }
    return data?.message || err.message || 'Request failed';
  }
  return 'An unexpected error occurred';
}
