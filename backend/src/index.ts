import { ApiError, errorResponse, json, readJson } from "./errors";
import { isGlobalAdmin, requireAdmin, requireGlobalAdmin, requireMembership, requirePermission } from "./authorization";
import {
  authenticate,
  queryPath,
  supabaseAdminCreateUser,
  supabaseAdminDeleteUser,
  supabaseAdminRpc,
  supabaseAdminUpdateUserMetadata,
  supabaseRest,
  supabaseUpdateAuthUser,
  supabaseVerifyPassword,
} from "./supabase";
import { handleDomainRoute } from "./domain-api";
import { handleStorageRoute, runScheduledBackups } from "./storage-api";
import type { AuthenticatedUser, BoardPosition, Env, PermissionAction, WorkspaceMembership, WorkspaceRole } from "./types";

const modules = new Set(["building", "finance", "tasks", "operations", "inspection", "dashboard", "attachments", "backups"]);
const actions = new Set<PermissionAction>(["view", "create", "update", "delete", "export"]);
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

interface AdminTransferRow {
  id: string;
  workspace_id: string;
  from_user_id: string;
  from_user_name: string;
  to_user_id: string;
  to_user_name: string;
  status: string;
  created_at: string;
}

function serializeAdminTransfer(row: AdminTransferRow) {
  return {
    id: row.id,
    workspaceId: row.workspace_id,
    fromUserId: row.from_user_id,
    fromUserName: row.from_user_name,
    toUserId: row.to_user_id,
    toUserName: row.to_user_name,
    status: row.status,
    createdAt: row.created_at,
  };
}

function defaultBoardPosition(role: WorkspaceRole): BoardPosition {
  if (role === "owner") return "Trưởng ban";
  if (role === "admin") return "Phó ban";
  return "Thành viên";
}

async function listMyWorkspaces(env: Env, accessToken: string, user: AuthenticatedUser) {
  const [globalAdmin, memberRows] = await Promise.all([
    isGlobalAdmin(env, accessToken, user),
    supabaseRest<Array<WorkspaceMembership & { workspace: { id: string; name: string; timezone: string } }>>(
      env,
      accessToken,
      queryPath("workspace_members", {
        user_id: `eq.${user.id}`,
        status: "eq.active",
        order: "joined_at.asc",
      }, "workspace_id,role,status,board_position,is_system_admin,pending_connection,workspace:workspaces(id,name,timezone)"),
    ),
  ]);

  if (memberRows.some((r) => Boolean(r.pending_connection))) {
    try {
      await supabaseRest(env, accessToken, "rpc/clear_my_pending_connection", {
        method: "POST",
        body: JSON.stringify({}),
      });
    } catch {
      // Ignore if migration hasn't rolled out yet.
    }
  }

  let pendingAdminTransfer: ReturnType<typeof serializeAdminTransfer> | null = null;
  try {
    const pendingRows = await supabaseRest<AdminTransferRow[]>(
      env,
      accessToken,
      queryPath("admin_transfer_requests", {
        status: "eq.pending",
        order: "created_at.desc",
        limit: "1",
      }, "id,workspace_id,from_user_id,from_user_name,to_user_id,to_user_name,status,created_at"),
    );
    if (pendingRows[0]) pendingAdminTransfer = serializeAdminTransfer(pendingRows[0]);
  } catch {
    pendingAdminTransfer = null;
  }

  const allModulesPermissions = Array.from(modules).flatMap((module) =>
    Array.from(actions).map((action) => ({ module, action, allowed: true })),
  );

  if (globalAdmin) {
    const allWorkspaces = await supabaseRest<Array<{ id: string; name: string; timezone: string }>>(
      env,
      accessToken,
      queryPath("workspaces", { order: "created_at.asc" }, "id,name,timezone"),
    );
    const membershipByWsId = new Map(
      memberRows.map((row) => [row.workspace?.id || row.workspace_id, row]),
    );
    // Put workspaces where Admin is a BQT member first, preserving created_at order within each group.
    const sortedWorkspaces = [...allWorkspaces].sort((a, b) => {
      const aHas = membershipByWsId.has(a.id) ? 0 : 1;
      const bHas = membershipByWsId.has(b.id) ? 0 : 1;
      return aHas - bHas;
    });
    return sortedWorkspaces.map((ws) => {
      const m = membershipByWsId.get(ws.id);
      const role = m?.role ?? "admin";
      const boardPosition = (m?.board_position ?? "Admin chung").trim();
      return {
        ...ws,
        role,
        boardPosition,
        isSystemAdmin: true,
        pendingAdminTransfer,
        permissions: allModulesPermissions,
      };
    });
  }

  return Promise.all(memberRows.map(async ({ workspace_id, role, board_position, workspace }) => {
    const id = workspace?.id || workspace_id;
    const boardPosition = (board_position ?? defaultBoardPosition(role)).trim();
    const allRules = await supabaseRest<Array<{ role: string; module: string; action: string; allowed: boolean; updated_at?: string }>>(
      env,
      accessToken,
      queryPath("role_permissions", {
        workspace_id: `eq.${id}`,
        order: "module.asc,action.asc",
      }, "role,module,action,allowed,updated_at"),
    );
    const hasSpecificRoleRules = Boolean(boardPosition && allRules.some((rp) => rp.role === boardPosition));
    const matchingRoles =
      boardPosition === "Thành viên"
        ? (role === "viewer" ? new Set(["Thành viên", "viewer"]) : new Set(["Thành viên", "editor"]))
        : hasSpecificRoleRules
          ? new Set([boardPosition])
          : boardPosition === "Trưởng ban"
            ? new Set(["Trưởng ban", "owner"])
            : boardPosition === "Phó ban"
              ? new Set(["Phó ban", "admin"])
              : role === "viewer"
                ? new Set(["viewer"])
                : new Set(["Thành viên", "editor"]);
    const byKey = new Map<string, { role: string; module: string; action: string; allowed: boolean; updated_at?: string }>();
    for (const rp of allRules) {
      if (!matchingRoles.has(rp.role)) continue;
      const key = `${rp.module}:${rp.action}`;
      const prev = byKey.get(key);
      if (!prev) {
        byKey.set(key, rp);
      } else {
        const prevTs = prev.updated_at ?? "";
        const nextTs = rp.updated_at ?? "";
        if (nextTs > prevTs || (nextTs === prevTs && rp.role === boardPosition)) {
          byKey.set(key, rp);
        }
      }
    }
    const permissions = Array.from(byKey.values()).map(({ module, action, allowed }) => ({ module, action, allowed }));
    const wsPending = pendingAdminTransfer && pendingAdminTransfer.toUserId === user.id
      ? pendingAdminTransfer
      : pendingAdminTransfer && pendingAdminTransfer.workspaceId === id
        ? pendingAdminTransfer
        : null;
    return { ...workspace, id, role, boardPosition, isSystemAdmin: false, pendingAdminTransfer: wsPending, permissions };
  }));
}

async function routeApi(request: Request, env: Env, url: URL): Promise<Response> {
  const method = request.method.toUpperCase();
  const path = url.pathname.replace(/\/+$/, "") || "/";

  if (path === "/v1/me" && method === "GET") {
    const auth = await context(request, env);
    return json({ user: auth.user, workspaces: await listMyWorkspaces(env, auth.accessToken, auth.user) });
  }

  if (path === "/v1/workspaces" && method === "POST") {
    const auth = await context(request, env);
    await requireGlobalAdmin(env, auth.accessToken, auth.user);
    const body = await readJson<{
      name?: string;
      address?: string;
      totalFloors?: number | null;
      basementFloors?: number | null;
      operatorCompany?: string;
      hotline?: string;
      notes?: string;
    }>(request);
    const name = typeof body?.name === "string" ? body.name.trim() : "";
    if (!name || name.length > 120) {
      throw new ApiError(422, "invalid_workspace_name", "Tên chung cư cần từ 1 đến 120 ký tự.");
    }
    const created = await supabaseAdminRpc<{ id: string; name: string; timezone: string }>(
      env,
      "create_building_workspace",
      {
        p_actor_id: auth.user.id,
        p_name: name,
        p_address: typeof body?.address === "string" ? body.address.trim() : "",
        p_total_floors: typeof body?.totalFloors === "number" && Number.isInteger(body.totalFloors) ? body.totalFloors : null,
        p_basement_floors: typeof body?.basementFloors === "number" && Number.isInteger(body.basementFloors) ? body.basementFloors : null,
        p_operator_company: typeof body?.operatorCompany === "string" ? body.operatorCompany.trim() : "",
        p_hotline: typeof body?.hotline === "string" ? body.hotline.trim() : "",
        p_notes: typeof body?.notes === "string" ? body.notes.trim() : "",
      },
    );
    return json({
      workspace: {
        ...created,
        role: "admin",
        boardPosition: "Admin chung",
        isSystemAdmin: true,
        pendingAdminTransfer: null,
        permissions: Array.from(modules).flatMap((module) =>
          Array.from(actions).map((action) => ({ module, action, allowed: true })),
        ),
      },
    }, 201);
  }

  if (path === "/v1/admin/transfer-candidates" && method === "GET") {
    const auth = await context(request, env);
    await requireGlobalAdmin(env, auth.accessToken, auth.user);
    const members = await supabaseAdminRpc<unknown[]>(
      env,
      "list_global_transfer_candidates",
      { p_actor_id: auth.user.id },
    );
    return json({ members: Array.isArray(members) ? members : [] });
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
  if (memberList && method === "POST") {
    validateWorkspaceId(memberList[1]);
    const auth = await context(request, env);
    await requireAdmin(env, auth.accessToken, auth.user, memberList[1]);
    const body = await readJson<{
      email?: string;
      password?: string;
      role?: string;
      fullName?: string;
      phone?: string;
      apartmentCode?: string;
    }>(request);
    if (!body || typeof body !== "object") {
      throw new ApiError(400, "invalid_body", "Dữ liệu tạo tài khoản thành viên không hợp lệ.");
    }
    const cleanEmail = typeof body.email === "string" ? body.email.trim().toLowerCase() : "";
    const rawPassword = typeof body.password === "string" ? body.password : "";
    const roleName = typeof body.role === "string" ? body.role.trim() : "";
    const cleanFullName = typeof body.fullName === "string" ? body.fullName.trim().slice(0, 120) : "";
    const cleanPhone = typeof body.phone === "string" ? body.phone.trim().slice(0, 30) : "";
    const cleanApartmentCode = typeof body.apartmentCode === "string" ? body.apartmentCode.trim().slice(0, 40) : "";

    if (!cleanEmail || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(cleanEmail)) {
      throw new ApiError(400, "invalid_email", "Vui lòng nhập địa chỉ email hợp lệ.");
    }
    if (rawPassword.length < 6 || rawPassword.length > 128) {
      throw new ApiError(422, "invalid_password", "Mật khẩu mặc định cần từ 6 đến 128 ký tự.");
    }
    if (!roleName || roleName.length > 60) {
      throw new ApiError(400, "invalid_role", "Nhóm quyền không hợp lệ.");
    }
    if (roleName.toLowerCase() === "owner") {
      throw new ApiError(403, "owner_protected", "Không thể tạo trực tiếp vai trò Owner.");
    }

    const createdUser = await supabaseAdminCreateUser(env, {
      email: cleanEmail,
      password: rawPassword,
      fullName: cleanFullName,
      phone: cleanPhone,
    });
    try {
      const provisioned = await supabaseAdminRpc<{
        workspace_id: string;
        user_id: string;
        role: WorkspaceRole;
        board_position: string;
        is_system_admin: boolean;
        pending_connection: boolean;
      }>(env, "provision_workspace_member", {
        p_workspace_id: memberList[1],
        p_user_id: createdUser.id,
        p_invited_by: auth.user.id,
        p_role_name: roleName,
        p_apartment_code: cleanApartmentCode,
      });
      await supabaseRest(env, auth.accessToken, "audit_events", {
        method: "POST",
        headers: { prefer: "return=minimal" },
        body: JSON.stringify({
          workspace_id: memberList[1],
          actor_id: auth.user.id,
          event_type: "members.create",
          target_type: "workspace_members",
          target_id: createdUser.id,
        }),
      }).catch(() => undefined);
      return json({
        member: {
          user_id: createdUser.id,
          email: createdUser.email,
          display_name: cleanFullName || createdUser.email.split("@")[0] || "",
          phone: cleanPhone,
          avatar_url: null,
          role: provisioned.role,
          board_position: provisioned.board_position,
          is_system_admin: false,
          status: "active",
          pending_connection: true,
          apartment_code: cleanApartmentCode,
          joined_at: new Date().toISOString(),
        },
      }, 201);
    } catch (err) {
      await supabaseAdminDeleteUser(env, createdUser.id);
      throw err;
    }
  }

  const memberItem = path.match(/^\/v1\/workspaces\/([^/]+)\/members\/([^/]+)$/);
  if (memberItem && method === "PATCH") {
    validateWorkspaceId(memberItem[1]);
    const auth = await context(request, env);
    const admin = await requireAdmin(env, auth.accessToken, auth.user, memberItem[1]);
    const body = await readJson<{
      role?: string;
      status?: string;
      boardPosition?: string;
      isSystemAdmin?: boolean;
      apartmentCode?: string;
      phone?: string;
      fullName?: string;
    }>(request);
    const hasUpdate = Boolean(
      body?.role ||
      body?.status ||
      body?.boardPosition !== undefined ||
      body?.isSystemAdmin !== undefined ||
      body?.apartmentCode !== undefined ||
      body?.phone !== undefined ||
      body?.fullName !== undefined,
    );
    const trimmedBoardPos = body?.boardPosition?.trim();
    const trimmedFullName = body?.fullName?.trim();
    if (
      !body ||
      typeof body !== "object" ||
      !hasUpdate ||
      (body.role !== undefined && !["admin", "editor", "viewer"].includes(body.role)) ||
      (body.status !== undefined && !["active", "suspended", "dismissed"].includes(body.status)) ||
      (body.boardPosition !== undefined && (!trimmedBoardPos || trimmedBoardPos.length > 60)) ||
      (body.apartmentCode !== undefined && (typeof body.apartmentCode !== "string" || body.apartmentCode.trim().length > 40)) ||
      (body.phone !== undefined && (typeof body.phone !== "string" || body.phone.trim().length > 40)) ||
      (body.fullName !== undefined && (typeof body.fullName !== "string" || !trimmedFullName || trimmedFullName.length > 120)) ||
      (body.isSystemAdmin !== undefined && typeof body.isSystemAdmin !== "boolean")
    ) {
      throw new ApiError(400, "invalid_body", "Dữ liệu cập nhật thành viên hoặc chức danh không hợp lệ.");
    }
    if (body.isSystemAdmin === false) {
      throw new ApiError(422, "admin_required_one", "Admin là vai trò kiêm nhiệm chỉ dành cho 1 tài khoản. Hãy chọn tài khoản khác để chuyển quyền Admin.");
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
    if ((current[0].role === "owner" || current[0].is_system_admin) && (body.role !== undefined || body.status !== undefined)) {
      throw new ApiError(403, "owner_protected", "Không thể thay đổi hoặc bãi nhiệm tài khoản Admin hệ thống.");
    }

    const patchFields: Record<string, unknown> = {};
    if (body.role) patchFields.role = body.role;
    if (body.status) patchFields.status = body.status;
    if (trimmedBoardPos) patchFields.board_position = trimmedBoardPos;
    if (body.apartmentCode !== undefined) patchFields.apartment_code = body.apartmentCode.trim();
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
    if (body.phone !== undefined || trimmedFullName !== undefined) {
      const metaPatch: { phone?: string; full_name?: string } = {};
      if (body.phone !== undefined) metaPatch.phone = body.phone.trim();
      if (trimmedFullName !== undefined) metaPatch.full_name = trimmedFullName;
      if (env.SUPABASE_SERVICE_ROLE_KEY) {
        await supabaseAdminUpdateUserMetadata(env, memberItem[2], metaPatch);
      } else if (memberItem[2] === auth.user.id) {
        await supabaseUpdateAuthUser(env, auth.accessToken, { data: metaPatch });
      }
    }
    if (body.isSystemAdmin === true && admin) {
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
      const roleName = typeof permission.role === "string" ? permission.role.trim() : "";
      if (!roleName || roleName.length > 60 || !modules.has(permission.module) ||
          !actions.has(permission.action as PermissionAction) || typeof permission.allowed !== "boolean") {
        throw new ApiError(400, "invalid_permissions", "Quy tắc quyền chứa vai trò, module hoặc thao tác không hợp lệ.");
      }
      permission.role = roleName;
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
      }, "id,role,status,full_name,email,phone,apartment_code,invited_by,created_at,expires_at,accepted_by,accepted_at,revoked_at"),
    );
    return json({ invitations });
  }
  if (invitePath && method === "POST") {
    validateWorkspaceId(invitePath[1]);
    const auth = await context(request, env);
    await requireAdmin(env, auth.accessToken, auth.user, invitePath[1]);
    const body = await readJson<{
      role?: string;
      expiresInDays?: number;
      fullName?: string;
      email?: string;
      phone?: string;
      apartmentCode?: string;
    }>(request);
    if (!body || typeof body !== "object") throw new ApiError(400, "invalid_body", "Nội dung lời mời không hợp lệ.");
    const role = typeof body.role === "string" ? body.role.trim() : "";
    if (!role || role.length > 60) {
      throw new ApiError(400, "invalid_role", "Nhóm quyền lời mời không hợp lệ.");
    }
    if (role.toLowerCase() === "owner") {
      throw new ApiError(403, "owner_protected", "Không thể mời trực tiếp vai trò Owner.");
    }
    const cleanFullName = typeof body.fullName === "string" ? body.fullName.trim().slice(0, 120) : "";
    const cleanEmail = typeof body.email === "string" ? body.email.trim().toLowerCase() : "";
    const cleanPhone = typeof body.phone === "string" ? body.phone.trim() : "";
    const cleanApartmentCode = typeof body.apartmentCode === "string" ? body.apartmentCode.trim() : "";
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
        full_name: cleanFullName,
        email: cleanEmail,
        phone: cleanPhone,
        apartment_code: cleanApartmentCode,
        invited_by: auth.user.id,
        expires_at: expiresAt,
      }),
    });
    return json({ token: rawToken, role, expiresAt, fullName: cleanFullName, email: cleanEmail, phone: cleanPhone, apartmentCode: cleanApartmentCode }, 201);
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

  const transferPath = path.match(/^\/v1\/workspaces\/([^/]+)\/admin-transfer$/);
  if (transferPath && method === "GET") {
    validateWorkspaceId(transferPath[1]);
    const auth = await context(request, env);
    await requireMembership(env, auth.accessToken, auth.user, transferPath[1]);
    const rows = await supabaseRest<AdminTransferRow[]>(
      env,
      auth.accessToken,
      queryPath("admin_transfer_requests", {
        status: "eq.pending",
        order: "created_at.desc",
        limit: "1",
      }, "id,workspace_id,from_user_id,from_user_name,to_user_id,to_user_name,status,created_at"),
    );
    return json({ pending: rows[0] ? serializeAdminTransfer(rows[0]) : null });
  }
  if (transferPath && method === "POST") {
    validateWorkspaceId(transferPath[1]);
    const auth = await context(request, env);
    await requireAdmin(env, auth.accessToken, auth.user, transferPath[1]);
    const body = await readJson<{ targetUserId?: string }>(request);
    const targetUserId = typeof body?.targetUserId === "string" ? body.targetUserId.trim() : "";
    if (!uuidRegex.test(targetUserId)) {
      throw new ApiError(400, "invalid_target_user", "Vui lòng chọn thành viên nhận chuyển quyền hợp lệ.");
    }
    if (targetUserId === auth.user.id) {
      throw new ApiError(422, "self_transfer_not_allowed", "Không thể chuyển giao quyền Admin cho chính tài khoản hiện tại.");
    }
    const created = await supabaseAdminRpc<ReturnType<typeof serializeAdminTransfer>>(
      env,
      "request_admin_transfer",
      {
        p_workspace_id: transferPath[1],
        p_actor_id: auth.user.id,
        p_target_user_id: targetUserId,
      },
    );
    return json({ request: created }, 201);
  }

  const transferAction = path.match(/^\/v1\/workspaces\/([^/]+)\/admin-transfer\/([^/]+)(?:\/(accept|reject))?$/);
  if (transferAction) {
    validateWorkspaceId(transferAction[1]);
    validateWorkspaceId(transferAction[2]);
    const auth = await context(request, env);
    const actionName = transferAction[3];
    if (method === "POST" && actionName === "accept") {
      await supabaseAdminRpc(env, "respond_admin_transfer", {
        p_workspace_id: transferAction[1],
        p_request_id: transferAction[2],
        p_actor_id: auth.user.id,
        p_decision: "accepted",
      });
      return json({ accepted: true });
    }
    if (method === "POST" && actionName === "reject") {
      await supabaseAdminRpc(env, "respond_admin_transfer", {
        p_workspace_id: transferAction[1],
        p_request_id: transferAction[2],
        p_actor_id: auth.user.id,
        p_decision: "rejected",
      });
      return json({ rejected: true });
    }
    if (method === "DELETE" && !actionName) {
      await supabaseAdminRpc(env, "respond_admin_transfer", {
        p_workspace_id: transferAction[1],
        p_request_id: transferAction[2],
        p_actor_id: auth.user.id,
        p_decision: "cancelled",
      });
      return json({ cancelled: true });
    }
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
