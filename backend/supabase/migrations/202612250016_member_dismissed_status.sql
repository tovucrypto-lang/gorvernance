-- Add 'dismissed' ("Bãi nhiệm") to workspace_member_status enum.
-- When a member is set to 'dismissed', they are no longer part of Ban quản trị:
-- all is_workspace_member, has_workspace_permission, list_global_transfer_candidates,
-- and listMyWorkspaces checks require status = 'active'.

alter type public.workspace_member_status add value if not exists 'dismissed';

comment on type public.workspace_member_status is
  'active = Đang hoạt động, suspended = Tạm khóa, dismissed = Bãi nhiệm (không còn thuộc Ban quản trị)';
