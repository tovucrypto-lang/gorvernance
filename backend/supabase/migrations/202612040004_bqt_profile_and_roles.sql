-- Ban Quản trị roles (Trưởng ban, Phó ban, Thành viên) + single-account concurrent Admin + phone & avatar metadata

alter table public.workspace_members
  add column if not exists board_position text not null default 'Thành viên'
    check (board_position in ('Trưởng ban', 'Phó ban', 'Thành viên')),
  add column if not exists is_system_admin boolean not null default false;

update public.workspace_members
set
  board_position = case role
    when 'owner' then 'Trưởng ban'
    when 'admin' then 'Phó ban'
    else 'Thành viên'
  end,
  is_system_admin = (role = 'owner');

create unique index if not exists uq_workspace_single_system_admin
  on public.workspace_members (workspace_id)
  where is_system_admin = true;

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
    (v_workspace_id, 'board', 0, p_owner_id, p_owner_id);

  insert into public.building_profile (workspace_id, name, created_by, updated_by)
  values (v_workspace_id, trim(p_workspace_name), p_owner_id, p_owner_id);

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (v_workspace_id, p_owner_id, 'workspace.owner_bootstrapped', 'workspace', v_workspace_id::text);

  return v_workspace_id;
end;
$$;

create or replace function public.list_workspace_members(p_workspace_id uuid)
returns jsonb
language plpgsql
stable
security definer
set search_path = pg_catalog, public, app_private, auth
as $$
begin
  if not app_private.is_workspace_member(p_workspace_id) then
    raise exception 'Workspace membership required';
  end if;
  return coalesce((
    select jsonb_agg(jsonb_build_object(
      'user_id', m.user_id,
      'email', u.email,
      'display_name', coalesce(nullif(trim(u.raw_user_meta_data->>'full_name'), ''), split_part(coalesce(u.email, ''), '@', 1)),
      'phone', coalesce(nullif(trim(u.raw_user_meta_data->>'phone'), ''), ''),
      'avatar_url', nullif(trim(u.raw_user_meta_data->>'avatar_url'), ''),
      'role', m.role,
      'board_position', m.board_position,
      'is_system_admin', m.is_system_admin,
      'status', m.status,
      'joined_at', m.joined_at,
      'invited_by', m.invited_by
    ) order by m.joined_at asc)
    from public.workspace_members m
    left join auth.users u on u.id = m.user_id
    where m.workspace_id = p_workspace_id
  ), '[]'::jsonb);
end;
$$;

create or replace function public.transfer_system_admin(
  p_workspace_id uuid,
  p_target_user_id uuid
)
returns void
language plpgsql
security definer
set search_path = pg_catalog, public, app_private
as $$
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required';
  end if;
  if not exists (
    select 1 from public.workspace_members
    where workspace_id = p_workspace_id and user_id = p_target_user_id and status = 'active'
  ) then
    raise exception 'Target must be an active member of this workspace';
  end if;

  update public.workspace_members
  set is_system_admin = false, updated_at = now()
  where workspace_id = p_workspace_id and is_system_admin = true;

  update public.workspace_members
  set is_system_admin = true, updated_at = now()
  where workspace_id = p_workspace_id and user_id = p_target_user_id;
end;
$$;

revoke all on function public.transfer_system_admin(uuid, uuid) from public, anon, authenticated;
