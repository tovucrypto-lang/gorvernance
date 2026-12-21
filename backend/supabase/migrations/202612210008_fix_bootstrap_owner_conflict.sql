-- Fix 23505 duplicate key in bootstrap_initial_owner:
-- Trigger app_private.seed_workspace_business_defaults() on public.workspaces
-- already inserts building_profile and the 3 default funds ('maintenance', 'operation', 'board').
-- Adding ON CONFLICT DO NOTHING keeps bootstrap idempotent alongside the trigger.

create or replace function public.bootstrap_initial_owner(
  p_owner_id uuid,
  p_workspace_name text
)
returns uuid
language plpgsql
security definer
set search_path = pg_catalog, public, app_private, auth
as $$
declare
  v_workspace_id uuid;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required';
  end if;
  if length(trim(p_workspace_name)) not between 1 and 120 then
    raise exception 'Workspace name must be 1-120 characters';
  end if;
  if exists (select 1 from public.workspaces) then
    raise exception 'Workspace already bootstrapped';
  end if;
  if not exists (select 1 from auth.users where id = p_owner_id) then
    raise exception 'Owner user not found';
  end if;

  insert into public.workspaces (name, created_by)
  values (trim(p_workspace_name), p_owner_id)
  returning id into v_workspace_id;

  insert into public.workspace_members (workspace_id, user_id, role, status, board_position, is_system_admin, joined_at)
  values (v_workspace_id, p_owner_id, 'owner', 'active', 'Trưởng ban', true, now());

  insert into public.funds (workspace_id, kind, opening_balance, created_by, updated_by)
  values
    (v_workspace_id, 'operation', 0, p_owner_id, p_owner_id),
    (v_workspace_id, 'maintenance', 0, p_owner_id, p_owner_id),
    (v_workspace_id, 'board', 0, p_owner_id, p_owner_id)
  on conflict (workspace_id, kind) do nothing;

  insert into public.building_profile (workspace_id, name, created_by, updated_by)
  values (v_workspace_id, trim(p_workspace_name), p_owner_id, p_owner_id)
  on conflict (workspace_id) do nothing;

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (v_workspace_id, p_owner_id, 'workspace.owner_bootstrapped', 'workspace', v_workspace_id::text);

  return v_workspace_id;
end;
$$;

revoke all on function public.bootstrap_initial_owner(uuid, text) from public, anon, authenticated;
grant execute on function public.bootstrap_initial_owner(uuid, text) to service_role;
