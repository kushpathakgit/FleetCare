export type Role = 'SUPER_ADMIN' | 'FLEET_ADMIN' | 'FLEET_MANAGER' | 'TECHNICIAN';
export type FuelType = 'PETROL' | 'DIESEL' | 'ELECTRIC' | 'HYBRID' | 'CNG';
export type VehicleStatus = 'ACTIVE' | 'IN_MAINTENANCE' | 'OUT_OF_SERVICE' | 'DECOMMISSIONED';
export type WorkOrderStatus = 'CREATED' | 'TRIAGED' | 'ASSIGNED' | 'IN_PROGRESS' | 'WAITING_FOR_PARTS' | 'COMPLETED' | 'CANCELLED';
export type WorkOrderPriority = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export type MaintenanceDueStatus = 'OK' | 'UPCOMING' | 'DUE' | 'OVERDUE';
export type DocumentCategory = 'MANUAL' | 'INSPECTION_REPORT' | 'INVOICE' | 'REGISTRATION' | 'OTHER';
export type IngestionStatus = 'NOT_APPLICABLE' | 'PENDING' | 'PROCESSING' | 'INGESTED' | 'FAILED';

export interface UserProfile {
  id: string;
  email: string;
  fullName: string;
  phone?: string;
  organizationId: string;
  organizationName: string;
  role: Role;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserProfile;
}

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}

export interface Vehicle {
  id: string;
  organizationId: string;
  vin: string;
  registrationNumber: string;
  make: string;
  model: string;
  category: string;
  manufacturingYear: number;
  fuelType: FuelType;
  currentOdometerKm: number;
  status: VehicleStatus;
  lastServiceDate?: string;
  lastServiceKm?: number;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface OdometerReading {
  id: string;
  vehicleId: string;
  readingKm: number;
  recordedAt: string;
  source: string;
  notes?: string;
}

export interface MaintenancePlan {
  id: string;
  name: string;
  description?: string;
  category: string;
  vehicleId?: string;
  intervalKm?: number;
  intervalMonths?: number;
  priority: WorkOrderPriority;
  active: boolean;
  createdAt: string;
}

export interface MaintenanceSchedule {
  id: string;
  vehicleId: string;
  vehicleRegistration: string;
  vehicleLabel: string;
  currentOdometerKm: number;
  maintenancePlanId: string;
  planName: string;
  priority: WorkOrderPriority;
  lastCompletedDate?: string;
  lastCompletedKm: number;
  nextDueDate?: string;
  nextDueKm?: number;
  status: MaintenanceDueStatus;
  lastEvaluatedAt: string;
}

export interface WorkOrder {
  id: string;
  workOrderNumber: string;
  vehicleId: string;
  vehicleRegistration: string;
  vehicleLabel: string;
  maintenancePlanId?: string;
  assignedTechnicianId?: string;
  assignedTechnicianName?: string;
  title: string;
  description?: string;
  status: WorkOrderStatus;
  allowedNextStatuses: WorkOrderStatus[];
  priority: WorkOrderPriority;
  sourceType: string;
  repairNotes?: string;
  estimatedCost?: number;
  actualCost?: number;
  dueDate?: string;
  startedAt?: string;
  completedAt?: string;
  odometerAtCompletionKm?: number;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface WorkOrderPart {
  id: string;
  partName: string;
  partNumber?: string;
  quantity: number;
  unitCost: number;
  lineTotal: number;
  notes?: string;
}

export interface MaintenanceRecord {
  id: string;
  vehicleId: string;
  workOrderId: string;
  serviceDate: string;
  odometerKm: number;
  summary: string;
  totalCost: number;
}

export interface Technician {
  id: string;
  employeeCode: string;
  fullName: string;
  email: string;
  phone?: string;
  specialization: string;
  active: boolean;
  activeWorkOrderCount: number;
  createdAt: string;
}

export interface InspectionDefect {
  id?: string;
  component: string;
  severity: 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
  description: string;
}

export interface Inspection {
  id: string;
  vehicleId: string;
  vehicleRegistration: string;
  vehicleLabel: string;
  overallCondition: 'GOOD' | 'NEEDS_ATTENTION' | 'CRITICAL';
  status: 'DRAFT' | 'SUBMITTED';
  observations: string;
  odometerKm?: number;
  followUpWorkOrderId?: string;
  aiSummaryJson?: string;
  submittedAt?: string;
  defects: InspectionDefect[];
  createdAt: string;
}

export interface AiSummaryResult {
  summary: string;
  observations: string[];
  suggestedMaintenanceCategory: string;
  prioritySuggestion: string;
  reviewRequired: boolean;
}

export interface FleetDocument {
  id: string;
  vehicleId?: string;
  title: string;
  originalFilename: string;
  contentType: string;
  fileSizeBytes: number;
  category: DocumentCategory;
  storageProvider: string;
  ingestionStatus: IngestionStatus;
  ingestionError?: string;
  pageCount?: number;
  createdAt: string;
}

export interface RagAnswer {
  answer: string;
  sufficientEvidence: boolean;
  sources: {
    documentId: string;
    documentTitle: string;
    filename: string;
    pageNumber: number;
    similarity: number;
  }[];
}

export interface DashboardData {
  totalVehicles: number;
  activeVehicles: number;
  vehiclesInMaintenance: number;
  vehiclesRequiringMaintenance: number;
  overdueMaintenanceCount: number;
  openWorkOrders: number;
  completedWorkOrders: number;
  technicianWorkload: { technicianId: string; name: string; specialization: string; activeWorkOrders: number }[];
  monthlyActivity: { month: string; completedServices: number; totalCost: number }[];
  cacheHit: boolean;
  generatedAt: string;
}

export interface NotificationItem {
  id: string;
  type: string;
  title: string;
  message: string;
  read: boolean;
  createdAt: string;
}

export interface OrganizationInfo {
  id: string;
  name: string;
  slug: string;
  industry?: string;
  active: boolean;
  createdAt: string;
}

export interface OrgMember {
  membershipId: string;
  userId: string;
  email: string;
  fullName: string;
  role: Role;
  active: boolean;
  joinedAt: string;
}
