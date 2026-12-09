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

  const permissions = await supabaseRest<Array<{ allowed: boolean }>>(
    env,
    accessToken,
    queryPath("role_permissions", {
      workspace_id: `eq.${workspaceId}`,
      role: `eq.${membership.role}`,
      module: `eq.${module}`,
      action: `eq.${action}`,
      limit: "1",
    }, "allowed"),
  );
  if (!permissions[0]?.allowed) {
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

