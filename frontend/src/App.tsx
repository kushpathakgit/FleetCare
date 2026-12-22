import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AuthProvider, useAuth } from './context/AuthContext';
import { Layout } from './components/Layout';
import { LoginPage } from './pages/LoginPage';
import { RegisterPage } from './pages/RegisterPage';
import { DashboardPage } from './pages/DashboardPage';
import { VehicleListPage } from './pages/VehicleListPage';
import { VehicleDetailPage } from './pages/VehicleDetailPage';
import { VehicleFormPage } from './pages/VehicleFormPage';
import { MaintenancePlansPage } from './pages/MaintenancePlansPage';
import { MaintenanceCalendarPage } from './pages/MaintenanceCalendarPage';
import { WorkOrderListPage } from './pages/WorkOrderListPage';
import { WorkOrderDetailPage } from './pages/WorkOrderDetailPage';
import { TechniciansPage } from './pages/TechniciansPage';
import { InspectionsPage } from './pages/InspectionsPage';
import { DocumentsPage } from './pages/DocumentsPage';
import { AiAssistantPage } from './pages/AiAssistantPage';
import { SettingsPage } from './pages/SettingsPage';

function ProtectedRoute({ children }: { children: React.ReactNode }) {
  const { isAuthenticated } = useAuth();
  return isAuthenticated ? <>{children}</> : <Navigate to="/login" replace />;
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/register" element={<RegisterPage />} />

          <Route path="/" element={<ProtectedRoute><Layout /></ProtectedRoute>}>
            <Route index element={<DashboardPage />} />
            <Route path="vehicles" element={<VehicleListPage />} />
            <Route path="vehicles/new" element={<VehicleFormPage />} />
            <Route path="vehicles/:id" element={<VehicleDetailPage />} />
            <Route path="vehicles/:id/edit" element={<VehicleFormPage />} />
            <Route path="maintenance/plans" element={<MaintenancePlansPage />} />
            <Route path="maintenance/calendar" element={<MaintenanceCalendarPage />} />
            <Route path="work-orders" element={<WorkOrderListPage />} />
            <Route path="work-orders/:id" element={<WorkOrderDetailPage />} />
            <Route path="technicians" element={<TechniciansPage />} />
            <Route path="inspections" element={<InspectionsPage />} />
            <Route path="documents" element={<DocumentsPage />} />
            <Route path="ai-assistant" element={<AiAssistantPage />} />
            <Route path="settings" element={<SettingsPage />} />
          </Route>

          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
