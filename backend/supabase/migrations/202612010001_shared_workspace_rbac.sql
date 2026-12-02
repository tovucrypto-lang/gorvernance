create extension if not exists pgcrypto;

create type public.workspace_role as enum ('owner', 'admin', 'editor', 'viewer');
create type public.workspace_member_status as enum ('active', 'suspended');
create type public.invitation_status as enum ('pending', 'accepted', 'revoked', 'expired');

create table public.workspaces (
  id uuid primary key default gen_random_uuid(),
  name text not null check (length(trim(name)) between 1 and 120),
  timezone text not null default 'Asia/Ho_Chi_Minh',
  created_by uuid not null references auth.users(id),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table public.workspace_members (
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  user_id uuid not null references auth.users(id) on delete cascade,
  role public.workspace_role not null,
  status public.workspace_member_status not null default 'active',
  invited_by uuid references auth.users(id),
  joined_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  primary key (workspace_id, user_id),
  unique (user_id),
  unique (workspace_id, user_id, role)
);

create unique index workspace_one_owner_idx
  on public.workspace_members(workspace_id)
  where role = 'owner' and status = 'active';

create table public.role_permissions (
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  role public.workspace_role not null check (role in ('editor', 'viewer')),
  module text not null check (module in ('building', 'finance', 'tasks', 'operations', 'inspection', 'dashboard', 'attachments', 'backups')),
  action text not null check (action in ('view', 'create', 'update', 'delete', 'export')),
  allowed boolean not null default false,
  updated_by uuid not null references auth.users(id),
  updated_at timestamptz not null default now(),
  primary key (workspace_id, role, module, action)
);

create table public.invitations (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  token_hash text not null unique,
  role public.workspace_role not null check (role in ('admin', 'editor', 'viewer')),
  status public.invitation_status not null default 'pending',
  invited_by uuid not null references auth.users(id),
  accepted_by uuid references auth.users(id),
  created_at timestamptz not null default now(),
  expires_at timestamptz not null,
  accepted_at timestamptz,
  revoked_at timestamptz,
  check (expires_at > created_at),
  check (expires_at <= created_at + interval '30 days')
);

create index invitations_workspace_status_idx
  on public.invitations(workspace_id, status, expires_at);

create table public.audit_events (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  actor_id uuid not null references auth.users(id),
  event_type text not null,
  target_type text not null,
  target_id text,
  created_at timestamptz not null default now()
);

create index audit_events_workspace_created_idx
  on public.audit_events(workspace_id, created_at desc);

create schema if not exists app_private;

create or replace function app_private.is_workspace_member(p_workspace_id uuid)
returns boolean
language sql
stable
security definer
set search_path = public, auth
as $$
  select exists (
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
set search_path = public, auth
as $$
  select exists (
    select 1
    from public.workspace_members m
    where m.workspace_id = p_workspace_id
      and m.user_id = auth.uid()
      and m.status = 'active'
      and m.role in ('owner', 'admin')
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
set search_path = public, auth
as $$
  select exists (
    select 1
    from public.workspace_members m
    where m.workspace_id = p_workspace_id
      and m.user_id = auth.uid()
      and m.status = 'active'
      and (
        m.role in ('owner', 'admin')
        or exists (
          select 1
          from public.role_permissions rp
          where rp.workspace_id = m.workspace_id
            and rp.role = m.role
            and rp.module = p_module
            and rp.action = p_action
            and rp.allowed
        )
      )
  );
$$;

create or replace function app_private.seed_workspace_permissions()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.role_permissions (workspace_id, role, module, action, allowed, updated_by)
  select
    new.id,
    role_value::public.workspace_role,
    module_value,
    action_value,
    case
      when role_value = 'viewer' then action_value = 'view'
      else action_value in ('view', 'create', 'update')
    end,
    new.created_by
  from (values ('editor'), ('viewer')) as roles(role_value)
  cross join (values ('building'), ('finance'), ('tasks'), ('operations'), ('inspection'), ('dashboard'), ('attachments'), ('backups')) as modules(module_value)
  cross join (values ('view'), ('create'), ('update'), ('delete'), ('export')) as actions(action_value);
  return new;
end;
$$;

create trigger workspace_seed_permissions
  after insert on public.workspaces
  for each row execute function app_private.seed_workspace_permissions();

create or replace function app_private.protect_workspace_membership()
returns trigger
language plpgsql
security definer
set search_path = public, auth
as $$
declare
  actor_is_owner boolean;
begin
  if auth.role() = 'service_role' then
    return case when tg_op = 'DELETE' then old else new end;
  end if;

  if tg_op = 'INSERT' then
    if new.role = 'owner' or new.role = 'admin' then
      raise exception 'Only secure bootstrap may create an Owner/Admin membership';
    end if;
    return new;
  end if;

  if tg_op = 'UPDATE' and (new.workspace_id <> old.workspace_id or new.user_id <> old.user_id) then
    raise exception 'Workspace and user identity are immutable';
  end if;
  if tg_op = 'UPDATE' and (new.invited_by is distinct from old.invited_by or new.joined_at is distinct from old.joined_at) then
    raise exception 'Membership invitation metadata is immutable';
  end if;

  select exists (
    select 1 from public.workspace_members actor
    where actor.workspace_id = old.workspace_id
      and actor.user_id = auth.uid()
      and actor.role = 'owner'
      and actor.status = 'active'
  ) into actor_is_owner;

  if old.role = 'owner' then
    raise exception 'Owner membership is protected';
  end if;
  if tg_op = 'UPDATE' and new.role = 'owner' then
    raise exception 'Owner transfer requires secure bootstrap';
  end if;
  if (old.role = 'admin' or (tg_op = 'UPDATE' and new.role = 'admin')) and not actor_is_owner then
    raise exception 'Only Owner may change Admin membership';
  end if;

  if tg_op = 'DELETE' then
    return old;
  end if;
  return new;
end;
$$;

create trigger workspace_member_guard
  before insert or update or delete on public.workspace_members
  for each row execute function app_private.protect_workspace_membership();

create or replace function app_private.protect_invitation_role()
returns trigger
language plpgsql
security definer
set search_path = public, auth
as $$
begin
  if auth.role() = 'service_role' then return new; end if;
  if tg_op = 'INSERT' then
    if new.invited_by <> auth.uid() then raise exception 'Invitation actor must match the signed-in user'; end if;
  elsif new.workspace_id is distinct from old.workspace_id
      or new.token_hash is distinct from old.token_hash
      or new.invited_by is distinct from old.invited_by
      or new.accepted_by is distinct from old.accepted_by
      or new.accepted_at is distinct from old.accepted_at then
    raise exception 'Invitation workspace and token are immutable';
  end if;
  if tg_op = 'INSERT' and new.role = 'admin' and not exists (
    select 1 from public.workspace_members actor
    where actor.workspace_id = new.workspace_id
      and actor.user_id = auth.uid()
      and actor.role = 'owner'
      and actor.status = 'active'
  ) then
    raise exception 'Only Owner may invite an Admin';
  end if;
  return new;
end;
$$;

create trigger invitation_role_guard
  before insert or update on public.invitations
  for each row execute function app_private.protect_invitation_role();

create or replace function app_private.protect_permission_actor()
returns trigger
language plpgsql
security definer
set search_path = public, auth
as $$
begin
  if auth.role() = 'service_role' then return new; end if;
  if tg_op = 'UPDATE' and (new.workspace_id <> old.workspace_id or new.role <> old.role or new.module <> old.module or new.action <> old.action) then
    raise exception 'Permission identity is immutable';
  end if;
  if new.updated_by <> auth.uid() then raise exception 'Permission actor must match the signed-in user'; end if;
  return new;
end;
$$;

create trigger role_permission_actor_guard
  before insert or update on public.role_permissions
  for each row execute function app_private.protect_permission_actor();

create or replace function app_private.audit_admin_change()
returns trigger
language plpgsql
security definer
set search_path = public, auth
as $$
declare
  changed_workspace uuid;
  target text;
begin
  if auth.uid() is null then
    return case when tg_op = 'DELETE' then old else new end;
  end if;

  if tg_op = 'DELETE' then
    changed_workspace := old.workspace_id;
    if tg_table_name = 'workspace_members' then
      target := old.user_id::text;
    elsif tg_table_name = 'role_permissions' then
      target := old.role::text || ':' || old.module || ':' || old.action;
    else
      target := old.id::text;
    end if;
  else
    changed_workspace := new.workspace_id;
    if tg_table_name = 'workspace_members' then
      target := new.user_id::text;
    elsif tg_table_name = 'role_permissions' then
      target := new.role::text || ':' || new.module || ':' || new.action;
    else
      target := new.id::text;
    end if;
  end if;

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (changed_workspace, auth.uid(), tg_table_name || '.' || lower(tg_op), tg_table_name, target);
  return case when tg_op = 'DELETE' then old else new end;
end;
$$;

create trigger audit_workspace_member_change
  after update or delete on public.workspace_members
  for each row execute function app_private.audit_admin_change();
create trigger audit_role_permission_change
  after insert or update or delete on public.role_permissions
  for each row execute function app_private.audit_admin_change();
create trigger audit_invitation_change
  after insert or update or delete on public.invitations
  for each row execute function app_private.audit_admin_change();

create or replace function public.bootstrap_initial_owner(p_owner_id uuid, p_workspace_name text)
returns uuid
language plpgsql
security definer
set search_path = pg_catalog, public, app_private, auth
as $$
declare
  new_workspace_id uuid;
begin
  if auth.role() <> 'service_role' then raise exception 'Service role required'; end if;
  if length(trim(p_workspace_name)) not between 1 and 120 then raise exception 'Workspace name must be 1-120 characters'; end if;
  if not exists (select 1 from auth.users where id = p_owner_id) then raise exception 'Owner Auth user does not exist'; end if;
  if exists (select 1 from public.workspaces) then raise exception 'Initial workspace has already been provisioned'; end if;

  insert into public.workspaces (name, created_by)
  values (trim(p_workspace_name), p_owner_id)
  returning id into new_workspace_id;

  insert into public.workspace_members (workspace_id, user_id, role, status)
  values (new_workspace_id, p_owner_id, 'owner', 'active');

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (new_workspace_id, p_owner_id, 'workspace.owner_bootstrapped', 'workspace', new_workspace_id::text);

  return new_workspace_id;
end;
$$;

create or replace function public.accept_workspace_invitation(p_token_hash text, p_user_id uuid)
returns jsonb
language plpgsql
security definer
set search_path = pg_catalog, public, app_private, auth
as $$
declare
  invite public.invitations%rowtype;
begin
  if auth.role() <> 'service_role' then raise exception 'Service role required'; end if;
  if not exists (select 1 from auth.users where id = p_user_id) then raise exception 'Auth user does not exist'; end if;

  select * into invite
  from public.invitations
  where token_hash = p_token_hash
    and status = 'pending'
    and expires_at > now()
  for update;
  if not found then raise exception 'Invitation is invalid, expired, or already used'; end if;
  if exists (select 1 from public.workspace_members where user_id = p_user_id) then
    raise exception 'Auth user already belongs to a workspace';
  end if;

  insert into public.workspace_members (workspace_id, user_id, role, status, invited_by)
  values (invite.workspace_id, p_user_id, invite.role, 'active', invite.invited_by);

  update public.invitations
  set status = 'accepted', accepted_by = p_user_id, accepted_at = now()
  where id = invite.id;

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (invite.workspace_id, p_user_id, 'invitation.accepted', 'invitation', invite.id::text);

  return jsonb_build_object('workspace_id', invite.workspace_id, 'role', invite.role);
end;
$$;

revoke all on function public.bootstrap_initial_owner(uuid, text) from public, anon, authenticated;
revoke all on function public.accept_workspace_invitation(text, uuid) from public, anon, authenticated;
grant execute on function public.bootstrap_initial_owner(uuid, text) to service_role;
grant execute on function public.accept_workspace_invitation(text, uuid) to service_role;

revoke all on function app_private.is_workspace_member(uuid) from public;
revoke all on function app_private.is_workspace_admin(uuid) from public;
revoke all on function app_private.has_workspace_permission(uuid, text, text) from public;
revoke all on function app_private.seed_workspace_permissions() from public;
revoke all on function app_private.protect_workspace_membership() from public;
revoke all on function app_private.protect_invitation_role() from public;
revoke all on function app_private.protect_permission_actor() from public;
revoke all on function app_private.audit_admin_change() from public;
grant usage on schema app_private to authenticated;
grant execute on function app_private.is_workspace_member(uuid) to authenticated;
grant execute on function app_private.is_workspace_admin(uuid) to authenticated;
grant execute on function app_private.has_workspace_permission(uuid, text, text) to authenticated;

alter table public.workspaces enable row level security;
alter table public.workspace_members enable row level security;
alter table public.role_permissions enable row level security;
alter table public.invitations enable row level security;
alter table public.audit_events enable row level security;

revoke all on public.workspaces, public.workspace_members, public.role_permissions, public.invitations, public.audit_events from public, anon;

create policy workspaces_read_member
  on public.workspaces for select to authenticated
  using (app_private.is_workspace_member(id));

create policy workspace_members_read_member
  on public.workspace_members for select to authenticated
  using (user_id = auth.uid() or app_private.is_workspace_member(workspace_id));

create policy workspace_members_update_admin
  on public.workspace_members for update to authenticated
  using (app_private.is_workspace_admin(workspace_id))
  with check (app_private.is_workspace_admin(workspace_id));

create policy workspace_members_delete_admin
  on public.workspace_members for delete to authenticated
  using (app_private.is_workspace_admin(workspace_id));

create policy role_permissions_read_member
  on public.role_permissions for select to authenticated
  using (app_private.is_workspace_member(workspace_id));

create policy role_permissions_insert_admin
  on public.role_permissions for insert to authenticated
  with check (app_private.is_workspace_admin(workspace_id));

create policy role_permissions_update_admin
  on public.role_permissions for update to authenticated
  using (app_private.is_workspace_admin(workspace_id))
  with check (app_private.is_workspace_admin(workspace_id));

create policy role_permissions_delete_admin
  on public.role_permissions for delete to authenticated
  using (app_private.is_workspace_admin(workspace_id));

create policy invitations_read_admin
  on public.invitations for select to authenticated
  using (app_private.is_workspace_admin(workspace_id));

create policy invitations_insert_admin
  on public.invitations for insert to authenticated
  with check (app_private.is_workspace_admin(workspace_id) and invited_by = auth.uid());

create policy invitations_update_admin
  on public.invitations for update to authenticated
  using (app_private.is_workspace_admin(workspace_id))
  with check (app_private.is_workspace_admin(workspace_id));

create policy audit_events_read_admin
  on public.audit_events for select to authenticated
  using (app_private.is_workspace_admin(workspace_id));

grant select on public.workspaces to authenticated;
grant select, update, delete on public.workspace_members to authenticated;
grant select, insert, update, delete on public.role_permissions to authenticated;
grant select, insert, update on public.invitations to authenticated;
grant select on public.audit_events to authenticated;

-- Conservative defaults: Editor can view/create/update; Viewer can only view.
insert into public.role_permissions (workspace_id, role, module, action, allowed, updated_by)
select
  w.id,
  role_value::public.workspace_role,
  module_value,
  action_value,
  case
    when role_value = 'viewer' then action_value = 'view'
    else action_value in ('view', 'create', 'update')
  end,
  w.created_by
from public.workspaces w
cross join (values ('editor'), ('viewer')) as roles(role_value)
cross join (values ('building'), ('finance'), ('tasks'), ('operations'), ('inspection'), ('dashboard'), ('attachments'), ('backups')) as modules(module_value)
cross join (values ('view'), ('create'), ('update'), ('delete'), ('export')) as actions(action_value)
on conflict (workspace_id, role, module, action) do nothing;

