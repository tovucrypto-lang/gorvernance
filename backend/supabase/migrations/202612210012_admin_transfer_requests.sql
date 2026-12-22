-- Admin transfer workflow: Admin initiates transfer to another active member,
-- recipient confirms or declines on Home screen, transferring full Admin/Owner authority atomically.

create table if not exists public.admin_transfer_requests (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  from_user_id uuid not null references auth.users(id),
  from_user_name text not null default '',
  to_user_id uuid not null references auth.users(id),
  to_user_name text not null default '',
  status text not null default 'pending' check (status in ('pending', 'accepted', 'rejected', 'cancelled')),
  created_at timestamptz not null default now(),
  responded_at timestamptz
);

create unique index if not exists uq_workspace_pending_admin_transfer
  on public.admin_transfer_requests(workspace_id)
  where status = 'pending';

create index if not exists admin_transfer_requests_to_user_idx
  on public.admin_transfer_requests(to_user_id, status, created_at desc);

alter table public.admin_transfer_requests enable row level security;
revoke all on public.admin_transfer_requests from public, anon;
grant select on public.admin_transfer_requests to authenticated;

drop policy if exists admin_transfer_requests_read on public.admin_transfer_requests;
create policy admin_transfer_requests_read
  on public.admin_transfer_requests for select to authenticated
  using (
    from_user_id = auth.uid()
    or to_user_id = auth.uid()
    or app_private.is_workspace_admin(workspace_id)
  );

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
  actor_row public.workspace_members%rowtype;
  target_row public.workspace_members%rowtype;
  v_from_name text;
  v_to_name text;
  v_created public.admin_transfer_requests%rowtype;
begin
  if auth.role() <> 'service_role' then
    raise exception 'Service role required';
  end if;

  if p_actor_id = p_target_user_id then
    raise exception 'Cannot transfer Admin to yourself';
  end if;

  select *
  into actor_row
  from public.workspace_members m
  where m.workspace_id = p_workspace_id
    and m.user_id = p_actor_id
    and m.status = 'active'
    and (m.role in ('owner', 'admin') or m.is_system_admin = true)
  limit 1;

  if not found then
    raise exception 'Active Admin or Owner membership required';
  end if;

  select *
  into target_row
  from public.workspace_members m
  where m.workspace_id = p_workspace_id
    and m.user_id = p_target_user_id
    and m.status = 'active'
  limit 1;

  if not found then
    raise exception 'Target member must be active in workspace';
  end if;

  update public.admin_transfer_requests
  set status = 'cancelled', responded_at = now()
  where workspace_id = p_workspace_id
    and status = 'pending';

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
    p_workspace_id,
    p_actor_id,
    coalesce(v_from_name, 'Admin'),
    p_target_user_id,
    coalesce(v_to_name, 'Thành viên'),
    'pending'
  )
  returning * into v_created;

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (p_workspace_id, p_actor_id, 'admin_transfer.requested', 'admin_transfer_requests', v_created.id::text);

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
  v_actor_is_admin boolean;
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
    and r.workspace_id = p_workspace_id
    and r.status = 'pending'
  for update;

  if not found then
    raise exception 'Pending transfer request not found';
  end if;

  if p_decision = 'cancelled' then
    select exists (
      select 1 from public.workspace_members m
      where m.workspace_id = p_workspace_id
        and m.user_id = p_actor_id
        and m.status = 'active'
        and (m.role in ('owner', 'admin') or m.is_system_admin = true)
    ) into v_actor_is_admin;

    if p_actor_id <> v_req.from_user_id and not v_actor_is_admin then
      raise exception 'Only sender or Admin can cancel transfer request';
    end if;

    update public.admin_transfer_requests
    set status = 'cancelled', responded_at = now()
    where id = v_req.id;

    insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
    values (p_workspace_id, p_actor_id, 'admin_transfer.cancelled', 'admin_transfer_requests', v_req.id::text);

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
    values (p_workspace_id, p_actor_id, 'admin_transfer.rejected', 'admin_transfer_requests', v_req.id::text);

    return jsonb_build_object('status', 'rejected', 'id', v_req.id);
  end if;

  -- Accepted: ensure recipient is active member and transfer full Admin/Owner privileges atomically
  if not exists (
    select 1 from public.workspace_members m
    where m.workspace_id = p_workspace_id
      and m.user_id = v_req.to_user_id
      and m.status = 'active'
  ) then
    raise exception 'Recipient must remain active in workspace';
  end if;

  update public.workspace_members
  set
    is_system_admin = false,
    role = case
      when user_id = v_req.from_user_id or role = 'owner' then 'editor'::public.workspace_role
      else role
    end,
    board_position = case
      when user_id = v_req.from_user_id and board_position in ('Trưởng ban', 'Phó ban') then 'Thành viên'
      else board_position
    end,
    updated_at = now()
  where workspace_id = p_workspace_id
    and user_id <> v_req.to_user_id;

  update public.workspace_members
  set
    role = 'owner'::public.workspace_role,
    is_system_admin = true,
    board_position = case
      when coalesce(nullif(trim(board_position), ''), 'Thành viên') = 'Thành viên' then 'Trưởng ban'
      else board_position
    end,
    updated_at = now()
  where workspace_id = p_workspace_id
    and user_id = v_req.to_user_id;

  update public.admin_transfer_requests
  set status = 'accepted', responded_at = now()
  where id = v_req.id;

  insert into public.audit_events (workspace_id, actor_id, event_type, target_type, target_id)
  values (p_workspace_id, p_actor_id, 'admin_transfer.accepted', 'admin_transfer_requests', v_req.id::text);

  return jsonb_build_object('status', 'accepted', 'id', v_req.id);
end;
$$;

revoke all on function public.request_admin_transfer(uuid, uuid, uuid) from public, anon, authenticated;
revoke all on function public.respond_admin_transfer(uuid, uuid, uuid, text) from public, anon, authenticated;
grant execute on function public.request_admin_transfer(uuid, uuid, uuid) to service_role;
grant execute on function public.respond_admin_transfer(uuid, uuid, uuid, text) to service_role;
