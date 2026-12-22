-- Unify Owner and Admin as highest system authority and allow flexible BQT/custom permission roles.

-- 1. Ensure workspace_members supports apartment_code and flexible BQT/custom positions
alter table public.workspace_members
  add column if not exists apartment_code text not null default '';

do $$
declare
  c record;
begin
  for c in
    select conname
    from pg_constraint
    where conrelid = 'public.workspace_members'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) ilike '%board_position%'
  loop
    execute format('alter table public.workspace_members drop constraint %I', c.conname);
  end loop;
end
$$;

alter table public.workspace_members
  drop constraint if exists workspace_members_board_position_check;

alter table public.workspace_members
  add constraint workspace_members_board_position_check
  check (length(trim(board_position)) between 1 and 60);

-- Ensure any existing workspace owner defaults to having admin authority active
update public.workspace_members m
set is_system_admin = true
where m.role = 'owner'
  and m.status = 'active'
  and not exists (
    select 1
    from public.workspace_members other
    where other.workspace_id = m.workspace_id
      and other.is_system_admin = true
  );

-- 2. Convert role_permissions.role from enum to text to support BQT roles & custom roles
do $$
declare
  c record;
begin
  for c in
    select conname
    from pg_constraint
    where conrelid = 'public.role_permissions'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) ilike '%role%'
  loop
    execute format('alter table public.role_permissions drop constraint %I', c.conname);
  end loop;
end
$$;

alter table public.role_permissions
  alter column role type text using role::text;

alter table public.role_permissions
  drop constraint if exists role_permissions_role_check;

alter table public.role_permissions
  add constraint role_permissions_role_check
  check (length(trim(role)) between 1 and 60);

-- Seed BQT role defaults for all existing workspaces (preserve existing custom rules)
insert into public.role_permissions (workspace_id, role, module, action, allowed, updated_by)
select
  w.id,
  r.role_value,
  m.module_value,
  a.action_value,
  case
    when r.role_value in ('Trưởng ban', 'Phó ban') then true
    when r.role_value = 'Thành viên' then a.action_value in ('view', 'create', 'update')
    else false
  end,
  w.created_by
from public.workspaces w
cross join (values ('Trưởng ban'), ('Phó ban'), ('Thành viên')) as r(role_value)
cross join (values ('building'), ('finance'), ('tasks'), ('operations'), ('inspection'), ('dashboard'), ('attachments'), ('backups')) as m(module_value)
cross join (values ('view'), ('create'), ('update'), ('delete'), ('export')) as a(action_value)
on conflict (workspace_id, role, module, action) do nothing;

-- 3. Convert invitations.role from enum to text and add contact/apartment fields
do $$
declare
  c record;
begin
  for c in
    select conname
    from pg_constraint
    where conrelid = 'public.invitations'::regclass
      and contype = 'c'
      and pg_get_constraintdef(oid) ilike '%role%'
  loop
    execute format('alter table public.invitations drop constraint %I', c.conname);
  end loop;
end
$$;

alter table public.invitations
  alter column role type text using role::text;

alter table public.invitations
  drop constraint if exists invitations_role_check;

alter table public.invitations
  add constraint invitations_role_check
  check (length(trim(role)) between 1 and 60);

alter table public.invitations
  add column if not exists email text not null default '',
  add column if not exists phone text not null default '',
  add column if not exists apartment_code text not null default '';

-- 4. Unify RBAC helper functions: Owner == Admin == is_system_admin
create or replace function app_private.is_workspace_admin(p_workspace_id uuid)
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
      and (m.role in ('owner', 'admin') or m.is_system_admin = true)
  );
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
                when nullif(trim(m.board_position), '') is not null
                  and trim(m.board_position) not in ('Trưởng ban', 'Phó ban', 'Thành viên')
                  then rp.role = trim(m.board_position)
                when m.role = 'viewer'
                  then rp.role = 'viewer'
                else rp.role in ('Thành viên', 'editor')
              end
            )
          order by rp.updated_at desc, (rp.role = coalesce(nullif(trim(m.board_position), ''), m.role::text)) desc
          limit 1
        ), false)
      )
  );
$$;

create or replace function app_private.seed_workspace_permissions()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
begin
  insert into public.role_permissions (workspace_id, role, module, action, allowed, updated_by)
  select
    new.id,
    r.role_value,
    m.module_value,
    a.action_value,
    case
      when r.role_value in ('Trưởng ban', 'Phó ban') then true
      when r.role_value in ('Thành viên', 'editor') then a.action_value in ('view', 'create', 'update')
      else a.action_value = 'view'
    end,
    new.created_by
  from (values ('Trưởng ban'), ('Phó ban'), ('Thành viên'), ('editor'), ('viewer')) as r(role_value)
  cross join (values ('building'), ('finance'), ('tasks'), ('operations'), ('inspection'), ('dashboard'), ('attachments'), ('backups')) as m(module_value)
  cross join (values ('view'), ('create'), ('update'), ('delete'), ('export')) as a(action_value)
  on conflict (workspace_id, role, module, action) do nothing;

  return new;
end;
$$;

create or replace function app_private.protect_workspace_membership()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
declare
  actor_is_admin boolean;
begin
  if auth.role() = 'service_role' or pg_trigger_depth() > 1 then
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

create or replace function app_private.protect_invitation_role()
returns trigger
language plpgsql
security definer
set search_path = pg_catalog, public
as $$
declare
  actor_is_admin boolean;
begin
  if auth.role() = 'service_role' then
    return new;
  end if;

  if auth.uid() is null then
    raise exception 'Authentication required';
  end if;

  select exists (
    select 1
    from public.workspace_members actor
    where actor.workspace_id = new.workspace_id
      and actor.user_id = auth.uid()
      and actor.status = 'active'
      and (actor.role in ('owner', 'admin') or actor.is_system_admin = true)
  ) into actor_is_admin;

  if not actor_is_admin then
    raise exception 'Admin or Owner membership required to manage invitations';
  end if;

  if lower(trim(new.role)) = 'owner' then
    raise exception 'Cannot invite directly as owner';
  end if;

  return new;
end;
$$;

-- 5. Update list_workspace_members to expose apartment_code and unified board_position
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

-- 6. Update accept_workspace_invitation to map BQT/custom roles + copy contact fields
create or replace function public.accept_workspace_invitation(p_token_hash text, p_user_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, auth
as $$
declare
  invite public.invitations%rowtype;
  mapped_role public.workspace_role;
  resolved_position text;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required';
  end if;

  if not exists (select 1 from auth.users where id = p_user_id) then
    raise exception 'Auth user does not exist';
  end if;

  select *
  into invite
  from public.invitations
  where token_hash = p_token_hash
    and status = 'pending'
    and expires_at > now()
  for update;

  if not found then
    raise exception 'Invitation is missing, expired, or already used';
  end if;

  if exists (select 1 from public.workspace_members where user_id = p_user_id) then
    raise exception 'User already belongs to a workspace';
  end if;

  resolved_position := coalesce(nullif(trim(invite.role), ''), 'Thành viên');
  if lower(resolved_position) in ('admin', 'owner', 'trưởng ban', 'phó ban') then
    mapped_role := 'admin'::public.workspace_role;
    if lower(resolved_position) = 'admin' then
      resolved_position := 'Phó ban';
    elsif lower(resolved_position) = 'owner' then
      resolved_position := 'Trưởng ban';
    end if;
  elsif lower(resolved_position) = 'viewer' then
    mapped_role := 'viewer'::public.workspace_role;
    resolved_position := 'Thành viên';
  else
    mapped_role := 'editor'::public.workspace_role;
    if lower(resolved_position) = 'editor' then
      resolved_position := 'Thành viên';
    end if;
  end if;

  insert into public.workspace_members (
    workspace_id,
    user_id,
    role,
    board_position,
    is_system_admin,
    status,
    invited_by,
    apartment_code
  )
  values (
    invite.workspace_id,
    p_user_id,
    mapped_role,
    resolved_position,
    false,
    'active',
    invite.invited_by,
    coalesce(invite.apartment_code, '')
  );

  if length(trim(coalesce(invite.phone, ''))) > 0 then
    update auth.users
    set raw_user_meta_data = coalesce(raw_user_meta_data, '{}'::jsonb) ||
      case
        when length(trim(coalesce(raw_user_meta_data->>'phone', ''))) = 0
          then jsonb_build_object('phone', trim(invite.phone))
        else '{}'::jsonb
      end
    where id = p_user_id;
  end if;

  update public.invitations
  set status = 'accepted', accepted_by = p_user_id, accepted_at = now()
  where id = invite.id;

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (invite.workspace_id, p_user_id, 'invitation.accepted', 'invitation', invite.id::text);

  return jsonb_build_object(
    'workspace_id', invite.workspace_id,
    'role', mapped_role,
    'board_position', resolved_position
  );
end;
$$;

revoke all on function public.accept_workspace_invitation(text, uuid) from public, anon, authenticated;
grant execute on function public.accept_workspace_invitation(text, uuid) to service_role;

-- 7. Allow any active Admin/Owner/is_system_admin to run snapshot & restore
create or replace function public.workspace_snapshot(p_workspace_id uuid, p_actor_id uuid)
returns jsonb
language plpgsql
stable
security definer
set search_path = pg_catalog, public, auth
as $$
begin
  if auth.role() <> 'service_role' then raise exception 'Service role required'; end if;
  if not exists (
    select 1 from public.workspace_members m
    where m.workspace_id = p_workspace_id
      and m.user_id = p_actor_id
      and m.status = 'active'
      and (m.role in ('owner','admin') or m.is_system_admin = true)
  ) then raise exception 'Owner/Admin membership required'; end if;
  if not exists (select 1 from public.workspaces w where w.id = p_workspace_id) then raise exception 'Workspace not found'; end if;
  return jsonb_build_object(
    'schemaVersion', 2,
    'workspaceId', p_workspace_id,
    'createdAt', now(),
    'workspace', (select jsonb_build_object('id', w.id, 'name', w.name, 'timezone', w.timezone) from public.workspaces w where w.id = p_workspace_id),
    'tables', jsonb_build_object(
      'building_profile', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.building_profile x where x.workspace_id = p_workspace_id),
      'towers', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.towers x where x.workspace_id = p_workspace_id),
      'floors', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.floors x where x.workspace_id = p_workspace_id),
      'apartment_stacks', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.apartment_stacks x where x.workspace_id = p_workspace_id),
      'apartments', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.apartments x where x.workspace_id = p_workspace_id),
      'management_board_members', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.management_board_members x where x.workspace_id = p_workspace_id),
      'funds', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.funds x where x.workspace_id = p_workspace_id),
      'maintenance_limits', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.maintenance_limits x where x.workspace_id = p_workspace_id),
      'maintenance_spending', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.maintenance_spending x where x.workspace_id = p_workspace_id),
      'fund_transactions', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.fund_transactions x where x.workspace_id = p_workspace_id),
      'tasks', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.tasks x where x.workspace_id = p_workspace_id),
      'technical_systems', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.technical_systems x where x.workspace_id = p_workspace_id),
      'assets', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.assets x where x.workspace_id = p_workspace_id),
      'issues', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.issues x where x.workspace_id = p_workspace_id),
      'maintenance_records', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.maintenance_records x where x.workspace_id = p_workspace_id),
      'inspections', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.inspections x where x.workspace_id = p_workspace_id),
      'inspection_items', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.inspection_items x where x.workspace_id = p_workspace_id),
      'quick_capture_drafts', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.quick_capture_drafts x where x.workspace_id = p_workspace_id),
      'workspace_catalogs', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.workspace_catalogs x where x.workspace_id = p_workspace_id),
      'attachments', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.attachments x where x.workspace_id = p_workspace_id),
      'role_permissions', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.role_permissions x where x.workspace_id = p_workspace_id),
      'audit_events', (select coalesce(jsonb_agg(to_jsonb(x)), '[]'::jsonb) from public.audit_events x where x.workspace_id = p_workspace_id)
    )
  );
end;
$$;

create or replace function public.restore_workspace_snapshot(p_workspace_id uuid, p_actor_id uuid, p_snapshot jsonb)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, app_private, auth
as $$
declare
  table_name text;
  ver text := p_snapshot->>'schemaVersion';
begin
  if auth.role() <> 'service_role' then raise exception 'Service role required'; end if;
  if not exists (
    select 1 from public.workspace_members m
    where m.workspace_id = p_workspace_id
      and m.user_id = p_actor_id
      and m.status = 'active'
      and (m.role in ('owner','admin') or m.is_system_admin = true)
  ) then raise exception 'Owner/Admin membership required'; end if;
  if ver not in ('1', '2') or p_snapshot->>'workspaceId' <> p_workspace_id::text then
    raise exception 'Backup schema version or workspace does not match';
  end if;

  foreach table_name in array array[
    'building_profile','towers','floors','apartment_stacks','apartments','management_board_members',
    'funds','maintenance_limits','maintenance_spending','fund_transactions','tasks',
    'technical_systems','assets','issues','maintenance_records','attachments'
  ] loop
    if jsonb_typeof(p_snapshot #> array['tables', table_name]) is distinct from 'array' then
      raise exception 'Missing snapshot table: %', table_name;
    end if;
  end loop;

  if ver = '2' then
    foreach table_name in array array['inspections','inspection_items','quick_capture_drafts','workspace_catalogs'] loop
      if jsonb_typeof(p_snapshot #> array['tables', table_name]) is distinct from 'array' then
        raise exception 'Missing v2 snapshot table: %', table_name;
      end if;
    end loop;
  end if;

  perform set_config('app.restoring_snapshot', 'true', true);

  delete from public.inspection_items where workspace_id = p_workspace_id;
  delete from public.inspections where workspace_id = p_workspace_id;
  delete from public.quick_capture_drafts where workspace_id = p_workspace_id;
  delete from public.workspace_catalogs where workspace_id = p_workspace_id;
  delete from public.attachments where workspace_id = p_workspace_id;
  delete from public.tasks where workspace_id = p_workspace_id;
  delete from public.maintenance_records where workspace_id = p_workspace_id;
  delete from public.issues where workspace_id = p_workspace_id;
  delete from public.fund_transactions where workspace_id = p_workspace_id;
  delete from public.maintenance_spending where workspace_id = p_workspace_id;
  delete from public.assets where workspace_id = p_workspace_id;
  delete from public.technical_systems where workspace_id = p_workspace_id;
  delete from public.maintenance_limits where workspace_id = p_workspace_id;
  delete from public.funds where workspace_id = p_workspace_id;
  delete from public.management_board_members where workspace_id = p_workspace_id;
  delete from public.apartments where workspace_id = p_workspace_id;
  delete from public.apartment_stacks where workspace_id = p_workspace_id;
  delete from public.floors where workspace_id = p_workspace_id;
  delete from public.towers where workspace_id = p_workspace_id;
  delete from public.building_profile where workspace_id = p_workspace_id;

  insert into public.building_profile select * from jsonb_populate_recordset(null::public.building_profile, p_snapshot #> '{tables,building_profile}');
  insert into public.towers select * from jsonb_populate_recordset(null::public.towers, p_snapshot #> '{tables,towers}');
  insert into public.floors select * from jsonb_populate_recordset(null::public.floors, p_snapshot #> '{tables,floors}');
  insert into public.apartment_stacks select * from jsonb_populate_recordset(null::public.apartment_stacks, p_snapshot #> '{tables,apartment_stacks}');
  insert into public.apartments select * from jsonb_populate_recordset(null::public.apartments, p_snapshot #> '{tables,apartments}');
  insert into public.management_board_members select * from jsonb_populate_recordset(null::public.management_board_members, p_snapshot #> '{tables,management_board_members}');
  insert into public.funds select * from jsonb_populate_recordset(null::public.funds, p_snapshot #> '{tables,funds}');
  insert into public.maintenance_limits select * from jsonb_populate_recordset(null::public.maintenance_limits, p_snapshot #> '{tables,maintenance_limits}');
  insert into public.technical_systems select * from jsonb_populate_recordset(null::public.technical_systems, p_snapshot #> '{tables,technical_systems}');
  insert into public.assets select * from jsonb_populate_recordset(null::public.assets, p_snapshot #> '{tables,assets}');
  insert into public.maintenance_spending select * from jsonb_populate_recordset(null::public.maintenance_spending, p_snapshot #> '{tables,maintenance_spending}');
  insert into public.fund_transactions select * from jsonb_populate_recordset(null::public.fund_transactions, p_snapshot #> '{tables,fund_transactions}');
  insert into public.issues select * from jsonb_populate_recordset(null::public.issues, p_snapshot #> '{tables,issues}');
  insert into public.maintenance_records select * from jsonb_populate_recordset(null::public.maintenance_records, p_snapshot #> '{tables,maintenance_records}');
  insert into public.tasks select * from jsonb_populate_recordset(null::public.tasks, p_snapshot #> '{tables,tasks}');
  insert into public.attachments select * from jsonb_populate_recordset(null::public.attachments, p_snapshot #> '{tables,attachments}');

  if ver = '2' then
    insert into public.workspace_catalogs select * from jsonb_populate_recordset(null::public.workspace_catalogs, p_snapshot #> '{tables,workspace_catalogs}');
    insert into public.inspections select * from jsonb_populate_recordset(null::public.inspections, p_snapshot #> '{tables,inspections}');
    insert into public.inspection_items select * from jsonb_populate_recordset(null::public.inspection_items, p_snapshot #> '{tables,inspection_items}');
    insert into public.quick_capture_drafts select * from jsonb_populate_recordset(null::public.quick_capture_drafts, p_snapshot #> '{tables,quick_capture_drafts}');
  end if;

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (p_workspace_id, p_actor_id, 'workspace.restored', 'backup', p_snapshot->>'createdAt');
  return jsonb_build_object('restored', true, 'workspaceId', p_workspace_id, 'schemaVersion', ver::integer);
end;
$$;
