import { ApiError, errorResponse, json, readJson } from "./errors";
import { requireAdmin, requirePermission } from "./authorization";
import { authenticate, queryPath, supabaseAdminRpc, supabaseRest, supabaseUpdateAuthUser, supabaseVerifyPassword } from "./supabase";
import { handleDomainRoute } from "./domain-api";
import { handleStorageRoute, runScheduledBackups } from "./storage-api";
import type { AuthenticatedUser, BoardPosition, Env, PermissionAction, WorkspaceMembership, WorkspaceRole } from "./types";

const modules = new Set(["building", "finance", "tasks", "operations", "inspection", "dashboard", "attachments", "backups"]);
const actions = new Set<PermissionAction>(["view", "create", "update", "delete", "export"]);
const boardPositions = new Set<BoardPosition>(["Trưởng ban", "Phó ban", "Thành viên"]);
const uuidRegex = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

interface RequestContext {
  accessToken: string;
  user: AuthenticatedUser;
}

function bearerToken(request: Request): string {
  const match = request.headers.get("authorization")?.match(/^Bearer\s+(.+)$/i);
  if (!match) throw new ApiError(401, "authentication_required", "Đăng nhập để tiếp tục.");
  return match[1];
}

function constantTimeEqual(left: string, right: string): boolean {
  const encoder = new TextEncoder();
  const a = encoder.encode(left);
  const b = encoder.encode(right);
  if (a.length !== b.length) return false;
  let difference = 0;
  for (let index = 0; index < a.length; index += 1) difference |= a[index] ^ b[index];
  return difference === 0;
}

async function sha256Hex(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest), (byte) => byte.toString(16).padStart(2, "0")).join("");
}

async function context(request: Request, env: Env): Promise<RequestContext> {
  const accessToken = bearerToken(request);
  const user = await authenticate(env, accessToken);
  return { accessToken, user };
}

function validateWorkspaceId(workspaceId: string): void {
  if (!uuidRegex.test(workspaceId)) {
    throw new ApiError(400, "invalid_workspace_id", "Mã workspace không hợp lệ.");
  }
}

function defaultBoardPosition(role: WorkspaceRole): BoardPosition {
  if (role === "owner") return "Trưởng ban";
  if (role === "admin") return "Phó ban";
  return "Thành viên";
}

async function listMyWorkspaces(env: Env, accessToken: string, user: AuthenticatedUser) {
  const rows = await supabaseRest<Array<WorkspaceMembership & { workspace: { id: string; name: string; timezone: string } }>>(
    env,
    accessToken,
    queryPath("workspace_members", {
      user_id: `eq.${user.id}`,
      status: "eq.active",
      order: "joined_at.asc",
    }, "workspace_id,role,status,board_position,is_system_admin,workspace:workspaces(id,name,timezone)"),
  );

  return Promise.all(rows.map(async ({ workspace_id, role, board_position, is_system_admin, workspace }) => {
    const id = workspace?.id || workspace_id;
    const isSystemAdmin = is_system_admin ?? (role === "owner");
    const boardPosition = board_position ?? defaultBoardPosition(role);
    let permissions: Array<{ module: string; action: string; allowed: boolean }> = [];
    if (role === "owner" || role === "admin" || isSystemAdmin) {
      permissions = Array.from(modules).flatMap((module) =>
        Array.from(actions).map((action) => ({ module, action, allowed: true })),
      );
    } else {
      permissions = await supabaseRest<Array<{ module: string; action: string; allowed: boolean }>>(
        env,
        accessToken,
        queryPath("role_permissions", {
          workspace_id: `eq.${id}`,
          role: `eq.${role}`,
          order: "module.asc,action.asc",
        }, "module,action,allowed"),
      );
    }
    return { ...workspace, id, role, boardPosition, isSystemAdmin, permissions };
  }));
}

async function routeApi(request: Request, env: Env, url: URL): Promise<Response> {
  const method = request.method.toUpperCase();
  const path = url.pathname.replace(/\/+$/, "") || "/";

  if (path === "/v1/me" && method === "GET") {
    const auth = await context(request, env);
    return json({ user: auth.user, workspaces: await listMyWorkspaces(env, auth.accessToken, auth.user) });
  }

  if (path === "/v1/me/profile" && (method === "PATCH" || method === "PUT")) {
    const auth = await context(request, env);
    const body = await readJson<{ displayName?: string; phone?: string; avatarUrl?: string | null }>(request);
    if (!body || typeof body !== "object") {
      throw new ApiError(400, "invalid_profile", "Dữ liệu hồ sơ không hợp lệ.");
    }
    const metaPatch: Record<string, unknown> = {};
    if (body.displayName !== undefined) {
      if (typeof body.displayName !== "string" || body.displayName.trim().length < 1 || body.displayName.trim().length > 120) {
        throw new ApiError(422, "invalid_display_name", "Tên thành viên cần từ 1 đến 120 ký tự.");
      }
      metaPatch.full_name = body.displayName.trim();
    }
    if (body.phone !== undefined) {
      if (typeof body.phone !== "string" || body.phone.trim().length > 30) {
        throw new ApiError(422, "invalid_phone", "Số điện thoại tối đa 30 ký tự.");
      }
      metaPatch.phone = body.phone.trim();
    }
    if (body.avatarUrl !== undefined) {
      if (body.avatarUrl !== null && (typeof body.avatarUrl !== "string" || body.avatarUrl.length > 250_000)) {
        throw new ApiError(422, "invalid_avatar", "Ảnh đại diện không hợp lệ hoặc quá lớn.");
      }
      metaPatch.avatar_url = body.avatarUrl ? body.avatarUrl.trim() : null;
    }
    if (Object.keys(metaPatch).length === 0) {
      throw new ApiError(400, "empty_profile_update", "Không có thông tin nào cần cập nhật.");
    }
    const updatedUser = await supabaseUpdateAuthUser(env, auth.accessToken, { data: metaPatch });
    return json({ user: updatedUser });
  }

  if (path === "/v1/me/password" && method === "POST") {
    const auth = await context(request, env);
    const body = await readJson<{ currentPassword?: string; newPassword?: string }>(request);
    if (!body || typeof body.currentPassword !== "string" || !body.currentPassword ||
        typeof body.newPassword !== "string" || body.newPassword.length < 6 || body.newPassword.length > 128) {
      throw new ApiError(422, "invalid_password", "Cần nhập mật khẩu hiện tại và mật khẩu mới từ 6 ký tự trở lên.");
    }
    if (!auth.user.email) {
      throw new ApiError(400, "missing_email", "Không tìm thấy email tài khoản để xác thực mật khẩu.");
    }
    await supabaseVerifyPassword(env, auth.user.email, body.currentPassword);
    await supabaseUpdateAuthUser(env, auth.accessToken, { password: body.newPassword });
    return json({ changed: true });
  }

  if (path === "/v1/invitations/accept" && method === "POST") {
    const auth = await context(request, env);
    const body = await readJson<{ token?: string }>(request);
    if (!body || typeof body.token !== "string" || !/^[a-f0-9]{64}$/i.test(body.token)) {
      throw new ApiError(400, "invalid_invitation", "Mã lời mời không hợp lệ.");
    }
    const result = await supabaseAdminRpc<{ workspace_id: string; role: WorkspaceRole }>(
      env,
      "accept_workspace_invitation",
      { p_token_hash: await sha256Hex(body.token), p_user_id: auth.user.id },
    );
    return json({ joined: true, workspaceId: result.workspace_id, role: result.role });
  }

  const memberList = path.match(/^\/v1\/workspaces\/([^/]+)\/members$/);
  if (memberList && method === "GET") {
    validateWorkspaceId(memberList[1]);
    const auth = await context(request, env);
    await requireAdmin(env, auth.accessToken, auth.user, memberList[1]);
    const members = await supabaseRest<unknown[]>(
      env,
      auth.accessToken,
      "rpc/list_workspace_members",
      { method: "POST", body: JSON.stringify({ p_workspace_id: memberList[1] }) },
    );
    return json({ members: Array.isArray(members) ? members : [] });
  }

  const memberItem = path.match(/^\/v1\/workspaces\/([^/]+)\/members\/([^/]+)$/);
  if (memberItem && method === "PATCH") {
    validateWorkspaceId(memberItem[1]);
    const auth = await context(request, env);
    const admin = await requireAdmin(env, auth.accessToken, auth.user, memberItem[1]);
    const body = await readJson<{
      role?: WorkspaceRole;
      status?: "active" | "suspended";
      boardPosition?: BoardPosition;
      isSystemAdmin?: boolean;
    }>(request);
    const hasUpdate = Boolean(body?.role || body?.status || body?.boardPosition || body?.isSystemAdmin !== undefined);
    if (!body || typeof body !== "object" || !hasUpdate ||
        (body.status !== undefined && !["active", "suspended"].includes(body.status)) ||
        (body.boardPosition !== undefined && !boardPositions.has(body.boardPosition)) ||
        (body.isSystemAdmin !== undefined && typeof body.isSystemAdmin !== "boolean")) {
      throw new ApiError(400, "invalid_body", "Dữ liệu cập nhật thành viên hoặc chức danh không hợp lệ.");
    }
    if (body.role && body.role !== "editor" && body.role !== "viewer" && !(body.role === "admin" && admin.role === "owner")) {
      throw new ApiError(403, "role_escalation_denied", "Admin chỉ có thể gán Editor/Viewer; chỉ Owner mới được gán Admin.");
    }
    if (body.isSystemAdmin === false) {
      throw new ApiError(422, "admin_required_one", "Admin là vai trò kiêm nhiệm chỉ dành cho 1 tài khoản. Hãy chọn tài khoản khác để chuyển quyền Admin.");
    }
    if ((body.boardPosition !== undefined || body.isSystemAdmin !== undefined) && admin.role !== "owner" && !admin.is_system_admin) {
      throw new ApiError(403, "system_admin_only", "Chỉ tài khoản Admin hệ thống mới được thay đổi chức danh BQT hoặc chuyển quyền Admin.");
    }
    const current = await supabaseRest<WorkspaceMembership[]>(
      env,
      auth.accessToken,
      queryPath("workspace_members", {
        workspace_id: `eq.${memberItem[1]}`,
        user_id: `eq.${memberItem[2]}`,
        limit: "1",
      }, "workspace_id,user_id,role,status,board_position,is_system_admin"),
    );
    if (!current[0]) throw new ApiError(404, "member_not_found", "Không tìm thấy thành viên.");
    if (current[0].role === "owner" && (body.role !== undefined || body.status !== undefined)) {
      throw new ApiError(403, "owner_protected", "Không thể thay đổi hoặc gỡ Owner bằng thao tác này.");
    }

    const patchFields: Record<string, unknown> = {};
    if (body.role) patchFields.role = body.role;
    if (body.status) patchFields.status = body.status;
    if (body.boardPosition) patchFields.board_position = body.boardPosition;
    if (Object.keys(patchFields).length > 0) {
      await supabaseRest(env, auth.accessToken, queryPath("workspace_members", {
        workspace_id: `eq.${memberItem[1]}`,
        user_id: `eq.${memberItem[2]}`,
      }), {
        method: "PATCH",
        headers: { prefer: "return=minimal" },
        body: JSON.stringify(patchFields),
      });
    }
    if (body.isSystemAdmin === true) {
      await supabaseAdminRpc(env, "transfer_system_admin", {
        p_workspace_id: memberItem[1],
        p_target_user_id: memberItem[2],
      });
    }
    return json({ updated: true });
  }

  const permissionsPath = path.match(/^\/v1\/workspaces\/([^/]+)\/permissions$/);
  if (permissionsPath && method === "GET") {
    validateWorkspaceId(permissionsPath[1]);
    const auth = await context(request, env);
    await requireAdmin(env, auth.accessToken, auth.user, permissionsPath[1]);
    const permissions = await supabaseRest<unknown[]>(
      env,
      auth.accessToken,
      queryPath("role_permissions", {
        workspace_id: `eq.${permissionsPath[1]}`,
        order: "role.asc,module.asc,action.asc",
      }),
    );
    return json({ permissions });
  }
  if (permissionsPath && method === "PUT") {
    validateWorkspaceId(permissionsPath[1]);
    const auth = await context(request, env);
    await requireAdmin(env, auth.accessToken, auth.user, permissionsPath[1]);
    const body = await readJson<{ permissions?: Array<{ role: string; module: string; action: string; allowed: boolean }> }>(request);
    if (!body || typeof body !== "object" || !body.permissions?.length || body.permissions.length > 200) {
      throw new ApiError(400, "invalid_permissions", "Cần gửi từ 1 đến 200 quy tắc quyền.");
    }
    for (const permission of body.permissions) {
      if (!["editor", "viewer"].includes(permission.role) || !modules.has(permission.module) ||
          !actions.has(permission.action as PermissionAction) || typeof permission.allowed !== "boolean") {
        throw new ApiError(400, "invalid_permissions", "Quy tắc quyền chứa vai trò, module hoặc thao tác không hợp lệ.");
      }
    }
    const rows = body.permissions.map((permission) => ({
      workspace_id: permissionsPath[1],
      role: permission.role,
      module: permission.module,
      action: permission.action,
      allowed: permission.allowed,
      updated_by: auth.user.id,
    }));
    await supabaseRest(env, auth.accessToken, "role_permissions?on_conflict=workspace_id,role,module,action", {
      method: "POST",
      headers: { prefer: "resolution=merge-duplicates,return=minimal" },
      body: JSON.stringify(rows),
    });
    return json({ updated: rows.length });
  }

  const invitePath = path.match(/^\/v1\/workspaces\/([^/]+)\/invitations$/);
  if (invitePath && method === "GET") {
    validateWorkspaceId(invitePath[1]);
    const auth = await context(request, env);
    await requireAdmin(env, auth.accessToken, auth.user, invitePath[1]);
    const invitations = await supabaseRest<unknown[]>(
      env,
      auth.accessToken,
      queryPath("invitations", {
        workspace_id: `eq.${invitePath[1]}`,
        order: "created_at.desc",
      }, "id,role,status,invited_by,created_at,expires_at,accepted_by,accepted_at,revoked_at"),
    );
    return json({ invitations });
  }
  if (invitePath && method === "POST") {
    validateWorkspaceId(invitePath[1]);
    const auth = await context(request, env);
    const admin = await requireAdmin(env, auth.accessToken, auth.user, invitePath[1]);
    const body = await readJson<{ role?: string; expiresInDays?: number }>(request);
    if (!body || typeof body !== "object") throw new ApiError(400, "invalid_body", "Nội dung lời mời không hợp lệ.");
    const role = body?.role;
    if (role !== "editor" && role !== "viewer" && !(role === "admin" && admin.role === "owner")) {
      throw new ApiError(403, "role_escalation_denied", "Admin chỉ có thể mời Editor/Viewer; chỉ Owner mới được mời Admin.");
    }
    const rawToken = Array.from(crypto.getRandomValues(new Uint8Array(32)), (value) => value.toString(16).padStart(2, "0")).join("");
    const tokenHash = await sha256Hex(rawToken);
    const requestedExpiry = body.expiresInDays ?? 7;
    if (!Number.isInteger(requestedExpiry)) throw new ApiError(400, "invalid_expiry", "Thời hạn lời mời phải là số ngày nguyên.");
    const expiresInDays = Math.min(Math.max(requestedExpiry, 1), 30);
    const expiresAt = new Date(Date.now() + expiresInDays * 24 * 60 * 60 * 1000).toISOString();
    await supabaseRest(env, auth.accessToken, "invitations", {
      method: "POST",
      headers: { prefer: "return=minimal" },
      body: JSON.stringify({
        workspace_id: invitePath[1],
        token_hash: tokenHash,
        role,
        status: "pending",
        invited_by: auth.user.id,
        expires_at: expiresAt,
      }),
    });
    return json({ token: rawToken, role, expiresAt }, 201);
  }

  const inviteItem = path.match(/^\/v1\/workspaces\/([^/]+)\/invitations\/([^/]+)$/);
  if (inviteItem && method === "PATCH") {
    validateWorkspaceId(inviteItem[1]);
    const auth = await context(request, env);
    await requireAdmin(env, auth.accessToken, auth.user, inviteItem[1]);
    const body = await readJson<{ status?: string }>(request);
    if (!body || body.status !== "revoked") {
      throw new ApiError(400, "invalid_invitation_status", "Chỉ có thể thu hồi lời mời đang chờ.");
    }
    const updated = await supabaseRest<Array<{ id: string }>>(env, auth.accessToken, queryPath("invitations", {
      workspace_id: `eq.${inviteItem[1]}`,
      id: `eq.${inviteItem[2]}`,
      status: "eq.pending",
    }), {
      method: "PATCH",
      headers: { prefer: "return=representation" },
      body: JSON.stringify({ status: "revoked", revoked_at: new Date().toISOString() }),
    });
    if (updated.length === 0) throw new ApiError(404, "invitation_not_found", "Không tìm thấy lời mời đang chờ để thu hồi.");
    return json({ revoked: true });
  }

  // Match all nested workspace routes including 4-segment storage & inspection routes.
  const workspaceRoute = path.match(/^\/v1\/workspaces\/([^/]+)\/(.+)$/);
  if (workspaceRoute) {
    const workspaceId = workspaceRoute[1];
    validateWorkspaceId(workspaceId);
    const auth = await context(request, env);

    const storageResponse = await handleStorageRoute({
      request,
      url,
      env,
      accessToken: auth.accessToken,
      user: auth.user,
      workspaceId,
    });
    if (storageResponse) return storageResponse;

    const domainResponse = await handleDomainRoute({
      request,
      url,
      env,
      accessToken: auth.accessToken,
      user: auth.user,
      workspaceId,
    });
    if (domainResponse) return domainResponse;

    const firstSegment = workspaceRoute[2].split("/")[0];
    if (modules.has(firstSegment)) {
      const action: PermissionAction = method === "GET" ? "view" : method === "POST" ? "create" : method === "DELETE" ? "delete" : "update";
      await requirePermission(env, auth.accessToken, auth.user, workspaceId, firstSegment, action);
      throw new ApiError(501, "module_not_implemented", "API nghiệp vụ này chưa được triển khai.");
    }
  }

  throw new ApiError(404, "route_not_found", "Không tìm thấy API.");
}

function corsHeaders(request: Request, env: Env): Headers {
  const headers = new Headers({
    "access-control-allow-headers": "authorization, content-type, apikey, x-file-name, x-related-entity-type, x-related-entity-id, if-match",
    "access-control-allow-methods": "GET, POST, PUT, PATCH, DELETE, OPTIONS",
  });
  const origin = request.headers.get("origin");
  const allowed = env.CORS_ALLOWED_ORIGINS?.split(",").map((value) => value.trim()) ?? [];
  if (origin && allowed.includes(origin)) {
    headers.set("access-control-allow-origin", origin);
    headers.set("vary", "Origin");
  }
  return headers;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const requestId = crypto.randomUUID();
    const url = new URL(request.url);
    const headers = corsHeaders(request, env);
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers });
    if (url.pathname === "/health" && request.method === "GET") return json({ status: "ok", requestId }, 200, headers);
    if (url.pathname === "/internal/bootstrap/owner" && request.method === "POST") {
      try {
        const providedToken = request.headers.get("authorization")?.replace(/^Bearer\s+/i, "") ?? "";
        if (!env.BOOTSTRAP_TOKEN || !constantTimeEqual(providedToken, env.BOOTSTRAP_TOKEN)) {
          throw new ApiError(401, "bootstrap_token_invalid", "Không được phép thực hiện bootstrap.");
        }
        const body = await readJson<{ ownerUserId?: string; workspaceName?: string }>(request);
        if (!body || typeof body.ownerUserId !== "string" || typeof body.workspaceName !== "string" ||
            !uuidRegex.test(body.ownerUserId) || body.workspaceName.trim().length < 1 || body.workspaceName.trim().length > 120) {
          throw new ApiError(400, "invalid_bootstrap", "Cần user ID hợp lệ và tên workspace từ 1 đến 120 ký tự.");
        }
        const workspaceId = await supabaseAdminRpc<string>(env, "bootstrap_initial_owner", {
          p_owner_id: body.ownerUserId,
          p_workspace_name: body.workspaceName.trim(),
        });
        const response = json({ workspaceId, ownerProvisioned: true }, 201, headers);
        response.headers.set("x-request-id", requestId);
        return response;
      } catch (error) {
        const response = errorResponse(error, requestId);
        headers.forEach((value, name) => response.headers.set(name, value));
        response.headers.set("x-request-id", requestId);
        return response;
      }
    }
    try {
      const response = await routeApi(request, env, url);
      headers.forEach((value, name) => response.headers.set(name, value));
      response.headers.set("x-request-id", requestId);
      return response;
    } catch (error) {
      const response = errorResponse(error, requestId);
      headers.forEach((value, name) => response.headers.set(name, value));
      response.headers.set("x-request-id", requestId);
      return response;
    }
  },
  async scheduled(_controller: { cron: string; scheduledTime: number }, env: Env): Promise<void> {
    await runScheduledBackups(env);
  },
};
