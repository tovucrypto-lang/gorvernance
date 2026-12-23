-- Direct member account creation by Admin with "pending_connection" status
-- and exact Role Permission Matrix enforcement across BQT/custom roles.

-- 1. Track whether a newly provisioned member has signed in yet ("Chờ kết nối").
alter table public.workspace_members
  add column if not exists pending_connection boolean not null default false;

-- 2. Allow clear_my_pending_connection() to clear pending_connection cleanly on login.
create or replace function app_private.protect_workspace_membership()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
declare
  actor_is_admin boolean;
begin
  if auth.role() = 'service_role'
     or pg_trigger_depth() > 1
     or current_setting('app.clearing_pending_connection', true) = '1' then
    return new;
  end if;

  if auth.uid() is null then
    raise exception 'Authentication required';
  end if;

  select exists (
    select 1
    from public.workspace_members actor
    where actor.workspace_id = coalesce(new.workspace_id, old.workspace_id)
      and actor.user_id = auth.uid()
      and actor.status = 'active'
      and (actor.role in ('owner', 'admin') or actor.is_system_admin = true)
  ) into actor_is_admin;

  if not actor_is_admin then
    raise exception 'Admin or Owner membership required';
  end if;

  if tg_op = 'INSERT' then
    if new.role = 'owner' then
      raise exception 'Owner membership can only be bootstrapped';
    end if;
    return new;
  end if;

  if old.role = 'owner' and (new.role is distinct from old.role or new.status is distinct from old.status) then
    raise exception 'Owner role and active status cannot be changed';
  end if;

  if tg_op = 'UPDATE' and new.role = 'owner' and old.role <> 'owner' then
    raise exception 'Cannot promote another member to owner';
  end if;

  return new;
end;
$$;

create or replace function public.clear_my_pending_connection()
returns boolean
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
declare
  affected int := 0;
begin
  if auth.uid() is null then
    return false;
  end if;

  perform set_config('app.clearing_pending_connection', '1', true);

  update public.workspace_members
  set pending_connection = false,
      updated_at = now()
  where user_id = auth.uid()
    and pending_connection = true;

  get diagnostics affected = row_count;
  return affected > 0;
end;
$$;

revoke all on function public.clear_my_pending_connection() from public, anon;
grant execute on function public.clear_my_pending_connection() to authenticated;

-- 3. Provision a workspace member directly when Admin creates a member account.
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
    raise exception 'User already belongs to a workspace';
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
    -- Non-system-admin role follows role_permissions matrix for board_position.
    mapped_role := 'editor'::public.workspace_role;
    if lower(resolved_position) = 'editor' then
      resolved_position := 'Thành viên';
    elsif lower(resolved_position) = 'admin' then
      resolved_position := 'Phó ban';
    end if;
  end if;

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
    false,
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
    'is_system_admin', false,
    'pending_connection', true
  );
end;
$$;

revoke all on function public.provision_workspace_member(uuid, uuid, uuid, text, text) from public, anon;
grant execute on function public.provision_workspace_member(uuid, uuid, uuid, text, text) to service_role;

-- 4. Resolve role_permissions strictly from board_position first (except System Admin / Owner).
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
  select exists (
    select 1
    from public.workspace_members m
    where m.workspace_id = p_workspace_id
      and m.user_id = auth.uid()
      and m.status = 'active'
      and (
        m.role in ('owner', 'admin')
        or m.is_system_admin = true
        or coalesce((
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
      )
  );
$$;

-- 5. Expose pending_connection in list_workspace_members JSON output.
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
      'is_system_admin', coalesce(m.is_system_admin, m.role = 'owner'),
      'status', m.status,
      'pending_connection', coalesce(m.pending_connection, false),
      'joined_at', m.joined_at,
      'invited_by', m.invited_by,
      'apartment_code', coalesce(m.apartment_code, '')
    ) order by m.joined_at asc)
    from public.workspace_members m
    left join auth.users u on u.id = m.user_id
    where m.workspace_id = p_workspace_id
  ), '[]'::jsonb);
end;
$$;

revoke all on function public.list_workspace_members(uuid) from public, anon;
grant execute on function public.list_workspace_members(uuid) to authenticated;
