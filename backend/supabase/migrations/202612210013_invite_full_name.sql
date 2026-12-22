-- Add optional full_name on invitations and apply it to user metadata on acceptance.

alter table public.invitations
  add column if not exists full_name text not null default '';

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
  meta_patch jsonb := '{}'::jsonb;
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

  if length(trim(coalesce(invite.full_name, ''))) > 0 then
    meta_patch := meta_patch || jsonb_build_object('full_name', trim(invite.full_name));
  end if;
  if length(trim(coalesce(invite.phone, ''))) > 0 then
    meta_patch := meta_patch || jsonb_build_object('phone', trim(invite.phone));
  end if;

  if meta_patch <> '{}'::jsonb then
    update auth.users
    set raw_user_meta_data = coalesce(raw_user_meta_data, '{}'::jsonb) ||
      (
        case
          when (meta_patch ? 'full_name') and length(trim(coalesce(raw_user_meta_data->>'full_name', ''))) = 0
            then jsonb_build_object('full_name', meta_patch->>'full_name')
          else '{}'::jsonb
        end
      ) ||
      (
        case
          when (meta_patch ? 'phone') and length(trim(coalesce(raw_user_meta_data->>'phone', ''))) = 0
            then jsonb_build_object('phone', meta_patch->>'phone')
          else '{}'::jsonb
        end
      )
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
