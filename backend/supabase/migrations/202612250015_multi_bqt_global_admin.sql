-- Multi-BQT & Global System Admin RBAC:
-- 1. System holds multiple Management Boards (Ban quản trị / workspaces), 1 per apartment building (chung cư).
-- 2. Each Ban quản trị has Trưởng ban, Phó ban, Thành viên (plus custom roles) scoped strictly to THAT chung cư.
-- 3. Any BQT member (including Trưởng ban / Phó ban) of chung cư A has ZERO access/permissions in chung cư B.
-- 4. One Global Admin ("Admin chung" in public.system_admins) may also hold a BQT role in one chung cư,
--    and holds FULL permissions across ALL chung cư in the system.

-- 1. Global Admin registry
create table if not exists public.system_admins (
  user_id uuid primary key references auth.users(id) on delete cascade,
  granted_by uuid references auth.users(id),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.system_admins enable row level security;
revoke all on public.system_admins from public, anon;
grant select on public.system_admins to authenticated;

create or replace function app_private.is_global_admin()
returns boolean
language sql
stable
security definer
set search_path = pg_catalog, public
as $$
  select exists (
    select 1
    from public.system_admins sa
    where sa.user_id = auth.uid()
  );
$$;

drop policy if exists system_admins_read on public.system_admins;
create policy system_admins_read
  on public.system_admins for select to authenticated
  using (user_id = auth.uid() or app_private.is_global_admin());

-- Backfill existing System Admin / Owner into public.system_admins
insert into public.system_admins (user_id, granted_by)
select m.user_id, m.user_id
from public.workspace_members m
where m.status = 'active'
  and (m.is_system_admin = true or m.role = 'owner')
order by m.is_system_admin desc, (m.role = 'owner') desc, m.joined_at asc
limit 1
on conflict (user_id) do nothing;

-- Sync workspace_members.is_system_admin cleanly with system_admins
do $$
begin
  perform set_config('app.clearing_pending_connection', '1', true);
  update public.workspace_members m
  set is_system_admin = exists (
    select 1 from public.system_admins sa where sa.user_id = m.user_id
  ),
  role = case
    when m.role = 'owner' and not exists (select 1 from public.system_admins sa where sa.user_id = m.user_id)
      then 'editor'::public.workspace_role
    else m.role
  end;
  perform set_config('app.clearing_pending_connection', '0', true);
end;
$$;

-- 2. Redefine authorization helpers in app_private
create or replace function app_private.is_workspace_member(p_workspace_id uuid)
returns boolean
language sql
stable
security definer
set search_path = pg_catalog, public
as $$
  select app_private.is_global_admin()
    or exists (
      select 1
      from public.workspace_members m
      where m.workspace_id = p_workspace_id
        and m.user_id = auth.uid()
        and m.status = 'active'
    );
$$;

create or replace function app_private.is_workspace_admin(p_workspace_id uuid)
returns boolean
language sql
stable
security definer
set search_path = pg_catalog, public
as $$
  select app_private.is_global_admin();
$$;

create or replace function app_private.has_workspace_permission(
  p_workspace_id uuid,
  p_module text,
  p_action text
)
returns boolean
language sql
stable
security definer
set search_path = pg_catalog, public
as $$
  select app_private.is_global_admin()
    or exists (
      select 1
      from public.workspace_members m
      where m.workspace_id = p_workspace_id
        and m.user_id = auth.uid()
        and m.status = 'active'
        and coalesce((
          select rp.allowed
          from public.role_permissions rp
          where rp.workspace_id = m.workspace_id
            and rp.module = p_module
            and rp.action = p_action
            and (
              case
                when trim(coalesce(m.board_position, '')) = 'Thành viên'
                  then (
                    case
                      when m.role = 'viewer' then rp.role in ('Thành viên', 'viewer')
                      else rp.role in ('Thành viên', 'editor')
                    end
                  )
                when exists (
                  select 1
                  from public.role_permissions specific
                  where specific.workspace_id = m.workspace_id
                    and specific.role = trim(coalesce(m.board_position, ''))
                )
                  then rp.role = trim(m.board_position)
                when trim(coalesce(m.board_position, '')) = 'Trưởng ban'
                  then rp.role in ('Trưởng ban', 'owner')
                when trim(coalesce(m.board_position, '')) = 'Phó ban'
                  then rp.role in ('Phó ban', 'admin')
                when m.role = 'viewer'
                  then rp.role = 'viewer'
                else rp.role = 'editor'
              end
            )
          order by rp.updated_at desc, (rp.role = trim(coalesce(m.board_position, ''))) desc
          limit 1
        ), false)
    );
$$;

revoke all on function app_private.is_global_admin() from public;
grant execute on function app_private.is_global_admin() to authenticated;

-- 3. Protect workspace_members: only service_role or Global Admin may manage BQT memberships
create or replace function app_private.protect_workspace_membership()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
begin
  if auth.role() = 'service_role'
     or pg_trigger_depth() > 1
     or current_setting('app.clearing_pending_connection', true) = '1' then
    return case when tg_op = 'DELETE' then old else new end;
  end if;

  if auth.uid() is null then
    raise exception 'Authentication required';
  end if;

  if not app_private.is_global_admin() then
    raise exception 'Global System Admin required';
  end if;

  if tg_op = 'INSERT' and new.role = 'owner' then
    raise exception 'Owner role can only be bootstrapped';
  end if;

  if tg_op = 'UPDATE' and new.role = 'owner' and old.role <> 'owner' then
    raise exception 'Cannot promote another member to owner';
  end if;

  if tg_op = 'DELETE' then
    return old;
  end if;
  return new;
end;
$$;

-- 4. Update bootstrap_initial_owner to register Global Admin in system_admins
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

  insert into public.system_admins (user_id, granted_by)
  values (p_owner_id, p_owner_id)
  on conflict (user_id) do nothing;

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

-- 5. Allow Global Admin to create additional Chung cư / Ban quản trị workspaces
create or replace function public.create_building_workspace(
  p_actor_id uuid,
  p_name text,
  p_address text default '',
  p_total_floors integer default null,
  p_basement_floors integer default null,
  p_operator_company text default '',
  p_hotline text default '',
  p_notes text default ''
)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, app_private, auth
as $$
declare
  v_workspace public.workspaces%rowtype;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required';
  end if;
  if length(trim(coalesce(p_name, ''))) not between 1 and 120 then
    raise exception 'Workspace name must be 1-120 characters';
  end if;
  if not exists (select 1 from public.system_admins where user_id = p_actor_id) then
    raise exception 'Global System Admin required';
  end if;

  insert into public.workspaces (name, created_by)
  values (trim(p_name), p_actor_id)
  returning * into v_workspace;

  insert into public.funds (workspace_id, kind, opening_balance, created_by, updated_by)
  values
    (v_workspace.id, 'operation', 0, p_actor_id, p_actor_id),
    (v_workspace.id, 'maintenance', 0, p_actor_id, p_actor_id),
    (v_workspace.id, 'board', 0, p_actor_id, p_actor_id)
  on conflict (workspace_id, kind) do nothing;

  insert into public.building_profile (
    workspace_id,
    name,
    address,
    total_floors,
    basement_floors,
    operator_company,
    hotline,
    notes,
    created_by,
    updated_by
  )
  values (
    v_workspace.id,
    trim(p_name),
    coalesce(trim(p_address), ''),
    p_total_floors,
    p_basement_floors,
    coalesce(trim(p_operator_company), ''),
    coalesce(trim(p_hotline), ''),
    coalesce(trim(p_notes), ''),
    p_actor_id,
    p_actor_id
  )
  on conflict (workspace_id) do update
  set name = excluded.name,
      address = excluded.address,
      total_floors = excluded.total_floors,
      basement_floors = excluded.basement_floors,
      operator_company = excluded.operator_company,
      hotline = excluded.hotline,
      notes = excluded.notes,
      updated_by = p_actor_id,
      updated_at = now();

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (v_workspace.id, p_actor_id, 'workspaces.insert', 'workspaces', v_workspace.id::text);

  return jsonb_build_object(
    'id', v_workspace.id,
    'name', v_workspace.name,
    'timezone', v_workspace.timezone
  );
end;
$$;

revoke all on function public.create_building_workspace(uuid, text, text, integer, integer, text, text, text) from public, anon, authenticated;
grant execute on function public.create_building_workspace(uuid, text, text, integer, integer, text, text, text) to service_role;

-- 6. Update provision_workspace_member & list_workspace_members
create or replace function public.provision_workspace_member(
  p_workspace_id uuid,
  p_user_id uuid,
  p_invited_by uuid,
  p_role_name text,
  p_apartment_code text default ''
)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, auth
as $$
declare
  resolved_position text;
  mapped_role public.workspace_role;
  v_is_global_admin boolean;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required';
  end if;

  if not exists (select 1 from public.workspaces where id = p_workspace_id) then
    raise exception 'Workspace does not exist';
  end if;

  if not exists (select 1 from auth.users where id = p_user_id) then
    raise exception 'Auth user does not exist';
  end if;

  if exists (select 1 from public.workspace_members where user_id = p_user_id) then
    raise exception 'User already belongs to a Ban quan tri';
  end if;

  resolved_position := coalesce(nullif(trim(p_role_name), ''), 'Thành viên');
  if lower(resolved_position) = 'owner' then
    raise exception 'Cannot create member directly as owner';
  end if;

  if lower(resolved_position) in ('viewer', 'chỉ xem') then
    mapped_role := 'viewer'::public.workspace_role;
    if lower(resolved_position) = 'viewer' then
      resolved_position := 'Thành viên';
    end if;
  else
    mapped_role := 'editor'::public.workspace_role;
    if lower(resolved_position) = 'editor' then
      resolved_position := 'Thành viên';
    elsif lower(resolved_position) = 'admin' then
      resolved_position := 'Phó ban';
    end if;
  end if;

  v_is_global_admin := exists (select 1 from public.system_admins sa where sa.user_id = p_user_id);

  insert into public.workspace_members (
    workspace_id,
    user_id,
    role,
    board_position,
    is_system_admin,
    status,
    pending_connection,
    invited_by,
    apartment_code
  )
  values (
    p_workspace_id,
    p_user_id,
    mapped_role,
    resolved_position,
    v_is_global_admin,
    'active',
    true,
    p_invited_by,
    coalesce(trim(p_apartment_code), '')
  );

  return jsonb_build_object(
    'workspace_id', p_workspace_id,
    'user_id', p_user_id,
    'role', mapped_role,
    'board_position', resolved_position,
    'is_system_admin', v_is_global_admin,
    'pending_connection', true
  );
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
      'board_position', coalesce(
        nullif(trim(m.board_position), ''),
        case m.role
          when 'owner' then 'Trưởng ban'
          when 'admin' then 'Phó ban'
          else 'Thành viên'
        end
      ),
      'is_system_admin', exists (select 1 from public.system_admins sa where sa.user_id = m.user_id),
      'status', m.status,
      'pending_connection', coalesce(m.pending_connection, false),
      'joined_at', m.joined_at,
      'invited_by', m.invited_by,
      'apartment_code', coalesce(m.apartment_code, ''),
      'workspace_name', coalesce(w.name, '')
    ) order by m.joined_at asc)
    from public.workspace_members m
    left join auth.users u on u.id = m.user_id
    left join public.workspaces w on w.id = m.workspace_id
    where m.workspace_id = p_workspace_id
  ), '[]'::jsonb);
end;
$$;

-- 7. Global Admin transfer across any active BQT member in any chung cư
create or replace function public.list_global_transfer_candidates(p_actor_id uuid)
returns jsonb
language plpgsql
stable
security definer
set search_path = pg_catalog, public, app_private, auth
as $$
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required';
  end if;
  if not exists (select 1 from public.system_admins where user_id = p_actor_id) then
    raise exception 'Global System Admin required';
  end if;
  return coalesce((
    select jsonb_agg(jsonb_build_object(
      'user_id', m.user_id,
      'email', u.email,
      'display_name', coalesce(nullif(trim(u.raw_user_meta_data->>'full_name'), ''), split_part(coalesce(u.email, ''), '@', 1)),
      'phone', coalesce(nullif(trim(u.raw_user_meta_data->>'phone'), ''), ''),
      'avatar_url', nullif(trim(u.raw_user_meta_data->>'avatar_url'), ''),
      'role', m.role,
      'board_position', coalesce(nullif(trim(m.board_position), ''), 'Thành viên'),
      'is_system_admin', exists (select 1 from public.system_admins sa where sa.user_id = m.user_id),
      'status', m.status,
      'pending_connection', coalesce(m.pending_connection, false),
      'joined_at', m.joined_at,
      'apartment_code', coalesce(m.apartment_code, ''),
      'workspace_name', coalesce(w.name, '')
    ) order by w.created_at asc, m.joined_at asc)
    from public.workspace_members m
    join public.workspaces w on w.id = m.workspace_id
    left join auth.users u on u.id = m.user_id
    where m.status = 'active'
  ), '[]'::jsonb);
end;
$$;

revoke all on function public.list_global_transfer_candidates(uuid) from public, anon, authenticated;
grant execute on function public.list_global_transfer_candidates(uuid) to service_role;

create or replace function public.request_admin_transfer(
  p_workspace_id uuid,
  p_actor_id uuid,
  p_target_user_id uuid
)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, auth
as $$
declare
  target_row public.workspace_members%rowtype;
  v_from_name text;
  v_to_name text;
  v_created public.admin_transfer_requests%rowtype;
  v_effective_ws uuid;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required';
  end if;

  if p_actor_id = p_target_user_id then
    raise exception 'Cannot transfer Admin to yourself';
  end if;

  if not exists (select 1 from public.system_admins where user_id = p_actor_id) then
    raise exception 'Active Global Admin required';
  end if;

  select *
  into target_row
  from public.workspace_members m
  where m.user_id = p_target_user_id
    and m.status = 'active'
  order by (m.workspace_id = p_workspace_id) desc, m.joined_at asc
  limit 1;

  if not found then
    raise exception 'Target member must be active in a Ban quan tri';
  end if;

  v_effective_ws := target_row.workspace_id;

  update public.admin_transfer_requests
  set status = 'cancelled', responded_at = now()
  where status = 'pending';

  select coalesce(
    nullif(trim(u.raw_user_meta_data->>'full_name'), ''),
    nullif(trim(split_part(coalesce(u.email, ''), '@', 1)), ''),
    'Admin'
  )
  into v_from_name
  from auth.users u
  where u.id = p_actor_id;

  select coalesce(
    nullif(trim(u.raw_user_meta_data->>'full_name'), ''),
    nullif(trim(split_part(coalesce(u.email, ''), '@', 1)), ''),
    'Thành viên'
  )
  into v_to_name
  from auth.users u
  where u.id = p_target_user_id;

  insert into public.admin_transfer_requests (
    workspace_id,
    from_user_id,
    from_user_name,
    to_user_id,
    to_user_name,
    status
  )
  values (
    v_effective_ws,
    p_actor_id,
    coalesce(v_from_name, 'Admin'),
    p_target_user_id,
    coalesce(v_to_name, 'Thành viên'),
    'pending'
  )
  returning * into v_created;

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (v_effective_ws, p_actor_id, 'admin_transfer.requested', 'admin_transfer_requests', v_created.id::text);

  return jsonb_build_object(
    'id', v_created.id,
    'workspaceId', v_created.workspace_id,
    'fromUserId', v_created.from_user_id,
    'fromUserName', v_created.from_user_name,
    'toUserId', v_created.to_user_id,
    'toUserName', v_created.to_user_name,
    'status', v_created.status,
    'createdAt', v_created.created_at
  );
end;
$$;

create or replace function public.respond_admin_transfer(
  p_workspace_id uuid,
  p_request_id uuid,
  p_actor_id uuid,
  p_decision text
)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, auth
as $$
declare
  v_req public.admin_transfer_requests%rowtype;
  v_actor_is_global_admin boolean;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required';
  end if;

  if p_decision not in ('accepted', 'rejected', 'cancelled') then
    raise exception 'Invalid decision';
  end if;

  select *
  into v_req
  from public.admin_transfer_requests r
  where r.id = p_request_id
    and r.status = 'pending'
  for update;

  if not found then
    raise exception 'Pending transfer request not found';
  end if;

  if p_decision = 'cancelled' then
    select exists (
      select 1 from public.system_admins sa where sa.user_id = p_actor_id
    ) into v_actor_is_global_admin;

    if p_actor_id <> v_req.from_user_id and not v_actor_is_global_admin then
      raise exception 'Only sender or Global Admin can cancel transfer request';
    end if;

    update public.admin_transfer_requests
    set status = 'cancelled', responded_at = now()
    where id = v_req.id;

    insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
    values (v_req.workspace_id, p_actor_id, 'admin_transfer.cancelled', 'admin_transfer_requests', v_req.id::text);

    return jsonb_build_object('status', 'cancelled', 'id', v_req.id);
  end if;

  if p_actor_id <> v_req.to_user_id then
    raise exception 'Only target recipient can accept or reject';
  end if;

  if p_decision = 'rejected' then
    update public.admin_transfer_requests
    set status = 'rejected', responded_at = now()
    where id = v_req.id;

    insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
    values (v_req.workspace_id, p_actor_id, 'admin_transfer.rejected', 'admin_transfer_requests', v_req.id::text);

    return jsonb_build_object('status', 'rejected', 'id', v_req.id);
  end if;

  -- Accepted: ensure recipient remains active and transfer Global Admin authority atomically
  -- while preserving both users' Ban quản trị board_position in their respective chung cư.
  if not exists (
    select 1 from public.workspace_members m
    where m.user_id = v_req.to_user_id
      and m.status = 'active'
  ) then
    raise exception 'Recipient must remain active in a Ban quan tri';
  end if;

  delete from public.system_admins;
  insert into public.system_admins (user_id, granted_by)
  values (v_req.to_user_id, v_req.from_user_id);

  update public.workspace_members
  set
    is_system_admin = (user_id = v_req.to_user_id),
    role = case
      when role = 'owner' and user_id <> v_req.to_user_id then 'editor'::public.workspace_role
      else role
    end,
    updated_at = now()
  where is_system_admin = true
     or role = 'owner'
     or user_id = v_req.to_user_id;

  update public.admin_transfer_requests
  set status = 'accepted', responded_at = now()
  where id = v_req.id;

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (v_req.workspace_id, p_actor_id, 'admin_transfer.accepted', 'admin_transfer_requests', v_req.id::text);

  return jsonb_build_object('status', 'accepted', 'id', v_req.id);
end;
$$;

drop policy if exists admin_transfer_requests_read on public.admin_transfer_requests;
create policy admin_transfer_requests_read
  on public.admin_transfer_requests for select to authenticated
  using (
    from_user_id = auth.uid()
    or to_user_id = auth.uid()
    or app_private.is_global_admin()
  );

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
    where user_id = p_target_user_id and status = 'active'
  ) then
    raise exception 'Target must be an active member';
  end if;

  delete from public.system_admins;
  insert into public.system_admins (user_id, granted_by)
  values (p_target_user_id, p_target_user_id);

  update public.workspace_members
  set is_system_admin = (user_id = p_target_user_id), updated_at = now()
  where is_system_admin = true or user_id = p_target_user_id;
end;
$$;
