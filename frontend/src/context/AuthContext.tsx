import React, { createContext, useContext, useState } from 'react';
import { api, clearAuth } from '../api/client';
import { AuthResponse, UserProfile } from '../types';

interface AuthContextValue {
  user: UserProfile | null;
  isAuthenticated: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (payload: {
    email: string;
    password: string;
    fullName: string;
    phone?: string;
    organizationName: string;
    industry?: string;
  }) => Promise<void>;
  logout: () => Promise<void>;
  hasRole: (...roles: string[]) => boolean;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const [user, setUser] = useState<UserProfile | null>(() => {
    const raw = localStorage.getItem('fc_user');
    try {
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  });

  const persist = (data: AuthResponse) => {
    localStorage.setItem('fc_access_token', data.accessToken);
    localStorage.setItem('fc_refresh_token', data.refreshToken);
    localStorage.setItem('fc_user', JSON.stringify(data.user));
    setUser(data.user);
  };

  const login = async (email: string, password: string) => {
    const res = await api.post<AuthResponse>('/auth/login', { email, password });
    persist(res.data);
  };

  const register = async (payload: {
    email: string;
    password: string;
    fullName: string;
    phone?: string;
    organizationName: string;
    industry?: string;
  }) => {
    const res = await api.post<AuthResponse>('/auth/register', payload);
    persist(res.data);
  };

  const logout = async () => {
    const refreshToken = localStorage.getItem('fc_refresh_token');
    try {
      await api.post('/auth/logout', { refreshToken });
    } catch {
      // ignore errors during logout cleanup
    }
    clearAuth();
    setUser(null);
  };

  const hasRole = (...roles: string[]) => !!user && roles.includes(user.role);

  return (
    <AuthContext.Provider value={{ user, isAuthenticated: !!user, login, register, logout, hasRole }}>
      {children}
    </AuthContext.Provider>
  );
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
