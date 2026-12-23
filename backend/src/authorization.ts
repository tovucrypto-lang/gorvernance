import { ApiError } from "./errors";
import { queryPath, supabaseRest } from "./supabase";
import type { AuthenticatedUser, Env, PermissionAction, WorkspaceMembership } from "./types";

export async function requireMembership(
  env: Env,
  accessToken: string,
  user: AuthenticatedUser,
  workspaceId: string,
): Promise<WorkspaceMembership> {
  const rows = await supabaseRest<WorkspaceMembership[]>(
    env,
    accessToken,
    queryPath("workspace_members", {
      workspace_id: `eq.${workspaceId}`,
      user_id: `eq.${user.id}`,
      status: "eq.active",
      limit: "1",
    }, "workspace_id,user_id,role,status,board_position,is_system_admin"),
  );
  const membership = rows[0];
  if (!membership) throw new ApiError(403, "workspace_access_denied", "Bạn không còn là thành viên workspace này.");
  return membership;
}

export async function requirePermission(
  env: Env,
  accessToken: string,
  user: AuthenticatedUser,
  workspaceId: string,
  module: string,
  action: PermissionAction,
): Promise<WorkspaceMembership> {
  const membership = await requireMembership(env, accessToken, user, workspaceId);
  if (membership.role === "owner" || membership.role === "admin" || membership.is_system_admin) return membership;

  const boardPosition = membership.board_position?.trim() ?? "";
  const allRules = await supabaseRest<Array<{ role: string; allowed: boolean; updated_at?: string }>>(
    env,
    accessToken,
    queryPath("role_permissions", {
      workspace_id: `eq.${workspaceId}`,
      module: `eq.${module}`,
      action: `eq.${action}`,
    }, "role,allowed,updated_at"),
  );

  const candidates =
    boardPosition === "Thành viên"
      ? (membership.role === "viewer" ? ["Thành viên", "viewer"] : ["Thành viên", "editor"])
      : boardPosition && allRules.some((r) => r.role === boardPosition)
        ? [boardPosition]
        : boardPosition === "Trưởng ban"
          ? ["Trưởng ban", "owner"]
          : boardPosition === "Phó ban"
            ? ["Phó ban", "admin"]
            : [membership.role];
  const matched = allRules
    .filter((r) => candidates.includes(r.role))
    .sort((a, b) => {
      const tsDiff = (b.updated_at ?? "").localeCompare(a.updated_at ?? "");
      if (tsDiff !== 0) return tsDiff;
      return Number(b.role === boardPosition) - Number(a.role === boardPosition);
    })[0];
  if (!matched?.allowed) {
    throw new ApiError(403, "permission_denied", "Vai trò của bạn không được phép thực hiện thao tác này.");
  }
  return membership;
}

export async function requireAdmin(
  env: Env,
  accessToken: string,
  user: AuthenticatedUser,
  workspaceId: string,
): Promise<WorkspaceMembership> {
  const membership = await requireMembership(env, accessToken, user, workspaceId);
  if (membership.role !== "owner" && membership.role !== "admin" && !membership.is_system_admin) {
    throw new ApiError(403, "admin_required", "Thao tác này chỉ dành cho Owner hoặc Admin.");
  }
  return membership;
}

