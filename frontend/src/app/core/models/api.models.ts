export type Role = 'ADMIN' | 'STANDARD';
export type AccountStatus = 'PENDING_ACTIVATION' | 'ACTIVE' | 'DISABLED';
export type OrderStatus = 'DRAFT' | 'SUBMITTED' | 'APPROVED' | 'RECEIVED' | 'CANCELLED';
export type OrderAction = 'submit' | 'approve' | 'receive' | 'cancel';
export type PermissionStatus = 'PENDING' | 'APPROVED' | 'APPLIED' | 'REJECTED';
export type Granularity = 'DAY' | 'WEEK' | 'MONTH';
export type AuditEntityType = 'PERMISSION_REQUEST' | 'DOCUMENT' | 'USER';

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Me { id: string; email: string; role: Role; }
export interface LoginResponse { accessToken: string; tokenType: string; expiresIn: number; }

export interface AdminUser {
  id: string;
  email: string;
  role: Role;
  accountStatus: AccountStatus;
  passwordResetRequired: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface PurchaseOrder {
  id: string;
  supplierId: string | null;
  ownerId: string | null;
  status: OrderStatus;
  createdAt: string;
  submittedAt: string | null;
  approvedAt: string | null;
}

export interface PendingPermissionRequest { id: string; requestedBy: string; permissionCode: string; requestedAt: string; }

export interface PermissionRequest extends PendingPermissionRequest {
  status: PermissionStatus;
  decidedBy: string | null;
  decidedAt: string | null;
  rejectionReason: string | null;
  appliedAt: string | null;
}

export interface StoredDocument { id: string; filename: string; mediaType: string; sizeBytes: number; uploadedAt: string; }

export interface ExtractionDraft {
  processingStatus: 'PROCESSING' | 'EXTRACTED' | 'FAILED' | 'TIMED_OUT';
  reviewStatus: string;
  supplierName: string | null;
  invoiceNumber: string | null;
  invoiceDate: string | null;
  currency: string | null;
  totalAmount: number | null;
  createdAt: string;
  updatedAt: string;
}

export interface Notification {
  id: string;
  type: string;
  title: string;
  message: string;
  resourceType: string;
  resourceId: string;
  read: boolean;
  readAt: string | null;
  createdAt: string;
}

export interface NotificationPreferences { functionalEmailEnabled: boolean; }

export interface OutboundEmail {
  id: string;
  recipient: string;
  templateKey: string;
  state: 'PENDING' | 'SENT' | 'FAILED';
  attemptCount: number;
  enqueuedAt: string;
  lastAttemptAt: string | null;
  nextAttemptAt: string | null;
  sentAt: string | null;
  failedAt: string | null;
  lastError: string | null;
}

export interface Report<G> { from: string; to: string; granularity: Granularity; scope: 'GLOBAL' | 'OWN'; groups: G[]; }
export interface PermissionGroup { periodStart: string; status: PermissionStatus; count: number; }
export interface ApprovalGroup { periodStart: string; approvedCount: number; averageSeconds: number; minSeconds: number; maxSeconds: number; }

export interface AuditEntry {
  id: string;
  userId: string;
  action: string;
  entityType: AuditEntityType;
  entityId: string;
  occurredAt: string;
  previousValue: Record<string, unknown>;
  newValue: Record<string, unknown>;
}
