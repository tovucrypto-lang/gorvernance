import { ApiError } from "./errors";
import type { AuthenticatedUser, Env } from "./types";

function doFetch(env: Env, input: string, init?: RequestInit): Promise<Response> {
  const fn = env.INTERNAL_FETCH ?? fetch;
  return fn(input, init);
}

function parseAuthUserPayload(raw: {
  id?: string;
  email?: string;
  user_metadata?: { full_name?: unknown; phone?: unknown; avatar_url?: unknown };
}): AuthenticatedUser {
  if (!raw.id) throw new ApiError(401, "invalid_session", "Phiên đăng nhập không còn hợp lệ.");
  const meta = raw.user_metadata ?? {};
  return {
    id: raw.id,
    email: raw.email,
    displayName: typeof meta.full_name === "string" ? meta.full_name : undefined,
    phone: typeof meta.phone === "string" ? meta.phone : undefined,
    avatarUrl: typeof meta.avatar_url === "string" ? meta.avatar_url : undefined,
  };
}

export async function authenticate(env: Env, accessToken: string): Promise<AuthenticatedUser> {
  if (!env.SUPABASE_URL || !env.SUPABASE_ANON_KEY) {
    throw new ApiError(503, "backend_not_configured", "Backend chưa được cấu hình Supabase.");
  }

  const response = await doFetch(env, `${env.SUPABASE_URL}/auth/v1/user`, {
    headers: {
      apikey: env.SUPABASE_ANON_KEY,
      authorization: `Bearer ${accessToken}`,
    },
  });
  if (!response.ok) throw new ApiError(401, "invalid_session", "Phiên đăng nhập không còn hợp lệ.");

  const raw = (await response.json()) as {
    id?: string;
    email?: string;
    user_metadata?: { full_name?: unknown; phone?: unknown; avatar_url?: unknown };
  };
  return parseAuthUserPayload(raw);
}

export async function supabaseVerifyPassword(env: Env, email: string, password: string): Promise<void> {
  if (!env.SUPABASE_URL || !env.SUPABASE_ANON_KEY) {
    throw new ApiError(503, "backend_not_configured", "Backend chưa được cấu hình Supabase.");
  }
  const response = await doFetch(env, `${env.SUPABASE_URL}/auth/v1/token?grant_type=password`, {
    method: "POST",
    headers: {
      apikey: env.SUPABASE_ANON_KEY,
      "content-type": "application/json",
    },
    body: JSON.stringify({ email, password }),
  });
  if (!response.ok) {
    throw new ApiError(400, "invalid_current_password", "Mật khẩu hiện tại không đúng.");
  }
}

export async function supabaseUpdateAuthUser(
  env: Env,
  accessToken: string,
  payload: Record<string, unknown>,
): Promise<AuthenticatedUser> {
  if (!env.SUPABASE_URL || !env.SUPABASE_ANON_KEY) {
    throw new ApiError(503, "backend_not_configured", "Backend chưa được cấu hình Supabase.");
  }
  const response = await doFetch(env, `${env.SUPABASE_URL}/auth/v1/user`, {
    method: "PUT",
    headers: {
      apikey: env.SUPABASE_ANON_KEY,
      authorization: `Bearer ${accessToken}`,
      "content-type": "application/json",
    },
    body: JSON.stringify(payload),
  });
  if (!response.ok) {
    const errText = await response.text().catch(() => "");
    let message = "Không thể cập nhật thông tin tài khoản.";
    if (errText) {
      try {
        const parsed = JSON.parse(errText) as { msg?: string; message?: string; error_description?: string };
        message = parsed.msg ?? parsed.message ?? parsed.error_description ?? message;
      } catch {
        // Ignore parse error and return localized default.
      }
    }
    throw new ApiError(response.status === 401 ? 401 : 422, "auth_update_failed", message);
  }
  const raw = (await response.json()) as {
    id?: string;
    email?: string;
    user_metadata?: { full_name?: unknown; phone?: unknown; avatar_url?: unknown };
  };
  return parseAuthUserPayload(raw);
}

export async function supabaseRest<T>(
  env: Env,
  accessToken: string,
  path: string,
  init: RequestInit = {},
): Promise<T> {
  const response = await doFetch(env, `${env.SUPABASE_URL}/rest/v1/${path}`, {
    ...init,
    headers: {
      apikey: env.SUPABASE_ANON_KEY,
      authorization: `Bearer ${accessToken}`,
      accept: "application/json",
      ...(init.body ? { "content-type": "application/json" } : {}),
      ...init.headers,
    },
  });

  if (!response.ok) {
    if (response.status === 401 || response.status === 403) {
      throw new ApiError(403, "workspace_access_denied", "Không có quyền truy cập dữ liệu này.");
    }
    if (response.status === 404) throw new ApiError(404, "not_found", "Không tìm thấy dữ liệu.");
    if (response.status === 409) throw new ApiError(409, "stale_or_conflicting_update", "Dữ liệu đã thay đổi hoặc bị trùng. Tải lại rồi thử lại.");
    if (response.status === 400 || response.status === 422) {
      throw new ApiError(422, "invalid_business_data", "Dữ liệu không hợp lệ hoặc vi phạm quy tắc nghiệp vụ.");
    }
    throw new ApiError(502, "database_request_failed", "Không thể xử lý yêu cầu dữ liệu.");
  }

  if (response.status === 204) return undefined as T;
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

export function queryPath(table: string, filters: Record<string, string>, select = "*"): string {
  const params = new URLSearchParams({ select, ...filters });
  return `${table}?${params.toString()}`;
}

export async function supabaseAdminRpc<T>(env: Env, functionName: string, body: unknown): Promise<T> {
  if (!env.SUPABASE_URL || !env.SUPABASE_SERVICE_ROLE_KEY) {
    throw new ApiError(503, "privileged_backend_not_configured", "Backend chưa cấu hình tác vụ quản trị an toàn.");
  }
  const response = await doFetch(env, `${env.SUPABASE_URL}/rest/v1/rpc/${functionName}`, {
    method: "POST",
    headers: {
      apikey: env.SUPABASE_SERVICE_ROLE_KEY,
      authorization: `Bearer ${env.SUPABASE_SERVICE_ROLE_KEY}`,
      "content-type": "application/json",
      accept: "application/json",
    },
    body: JSON.stringify(body),
  });
  if (!response.ok) {
    if (response.status === 400 || response.status === 409) {
      throw new ApiError(409, "operation_not_allowed", "Thao tác này đã dùng, không hợp lệ hoặc không còn khả dụng.");
    }
    throw new ApiError(502, "privileged_database_request_failed", "Không thể hoàn thành tác vụ quản trị.");
  }
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

export async function supabaseServiceRest<T>(env: Env, path: string, init: RequestInit = {}): Promise<T> {
  if (!env.SUPABASE_URL || !env.SUPABASE_SERVICE_ROLE_KEY) {
    throw new ApiError(503, "privileged_backend_not_configured", "Backend chưa cấu hình tác vụ dữ liệu an toàn.");
  }
  const response = await doFetch(env, `${env.SUPABASE_URL}/rest/v1/${path}`, {
    ...init,
    headers: {
      apikey: env.SUPABASE_SERVICE_ROLE_KEY,
      authorization: `Bearer ${env.SUPABASE_SERVICE_ROLE_KEY}`,
      accept: "application/json",
      ...(init.body ? { "content-type": "application/json" } : {}),
      ...init.headers,
    },
  });
  if (!response.ok) {
    if (response.status === 404) throw new ApiError(404, "not_found", "Không tìm thấy dữ liệu.");
    throw new ApiError(502, "privileged_database_request_failed", "Không thể hoàn thành tác vụ dữ liệu an toàn.");
  }
  if (response.status === 204) return undefined as T;
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}
