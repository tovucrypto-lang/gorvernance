export interface Env {
  SUPABASE_URL: string;
  SUPABASE_ANON_KEY: string;
  SUPABASE_SERVICE_ROLE_KEY?: string;
  BOOTSTRAP_TOKEN?: string;
  CORS_ALLOWED_ORIGINS?: string;
  API_PREFIX?: string;
  BACKUP_RETENTION_DAYS?: string;
  ATTACHMENTS?: R2BucketLike;
  BACKUPS?: R2BucketLike;
  /** Optional fetch implementation injected by local test server or automated tests. */
  INTERNAL_FETCH?: typeof fetch;
}

export interface R2ObjectLike {
  key: string;
  size: number;
  etag: string;
  body?: ReadableStream | null;
  arrayBuffer(): Promise<ArrayBuffer>;
}

export interface R2BucketLike {
  get(key: string): Promise<R2ObjectLike | null>;
  put(key: string, value: ArrayBuffer | ArrayBufferView | ReadableStream | string, options?: Record<string, unknown>): Promise<R2ObjectLike>;
  delete(key: string | string[]): Promise<void>;
  list(options?: { prefix?: string; cursor?: string; limit?: number }): Promise<{
    objects: Array<Pick<R2ObjectLike, "key" | "size" | "etag">>;
    truncated: boolean;
    cursor?: string;
  }>;
}

export type WorkspaceRole = "owner" | "admin" | "editor" | "viewer";
export type BoardPosition = string;
export type PermissionAction =
  | "view"
  | "create"
  | "update"
  | "delete"
  | "export"
  | "manage_members"
  | "manage_roles"
  | "manage_catalogs"
  | "restore_backup"
  | "delete_workspace";

export interface AuthenticatedUser {
  id: string;
  email?: string;
  displayName?: string;
  phone?: string;
  avatarUrl?: string;
}

export interface WorkspaceMembership {
  workspace_id: string;
  user_id: string;
  role: WorkspaceRole;
  status: "active" | "suspended" | "dismissed";
  board_position?: BoardPosition;
  is_system_admin?: boolean;
  pending_connection?: boolean;
}
