-- Migration 0009: Fix tower add/edit/floor/apartment structure sync failures:
-- 1. Drop legacy tower_create_floors trigger (conflicts with trg_sync_tower_structure and creates bogus 1..N floors).
-- 2. Make tower code & apartment code uniqueness partial (where deleted_at is null) so deleted towers/units never block re-creation.
-- 3. Allow trusted internal sync_tower_structure() cascade through guard_domain_record().
-- 4. Safely vacate/restore soft-deleted floors, stacks & apartments and handle target_apt_floors=0 / target_per_floor=0.

drop trigger if exists tower_create_floors on public.towers;

drop index if exists public.towers_workspace_code_idx;
create unique index towers_workspace_code_idx
  on public.towers (workspace_id, lower(trim(code)))
  where deleted_at is null;

alter table public.apartments
  drop constraint if exists apartments_workspace_id_apartment_code_key;
create unique index if not exists apartments_workspace_code_active_idx
  on public.apartments (workspace_id, apartment_code)
  where deleted_at is null;

-- Clean up stray floors created by legacy ensure_tower_floors when apartment_floors = 0
update public.floors f
set deleted_at = now()
from public.towers t
where f.workspace_id = t.workspace_id
  and f.tower_id = t.id
  and f.deleted_at is null
  and t.deleted_at is null
  and coalesce(t.apartment_floors, 0) = 0;

create or replace function app_private.guard_domain_record()
returns trigger language plpgsql security definer set search_path = public, auth, app_private
as $$
declare
  module_name text := tg_argv[0];
  actor uuid := auth.uid();
  old_data jsonb;
  new_data jsonb;
begin
  if auth.uid() is null and auth.role() = 'service_role' then
    if tg_op = 'DELETE' then return old; else return new; end if;
  end if;
  if current_setting('app.syncing_tower_structure', true) = 'true' and pg_trigger_depth() >= 2 then
    if tg_op = 'INSERT' then
      new.created_by := coalesce(new.created_by, actor);
      new.updated_by := coalesce(new.updated_by, actor);
      new.created_at := coalesce(new.created_at, now());
      new.updated_at := coalesce(new.updated_at, now());
      return new;
    elsif tg_op = 'UPDATE' then
      new.updated_by := coalesce(actor, new.updated_by);
      new.updated_at := now();
      return new;
    else
      return old;
    end if;
  end if;
  if tg_op = 'DELETE' then raise exception 'Use a soft delete'; end if;
  if actor is null then return new; end if;
  if tg_op = 'INSERT' then
    if not app_private.has_workspace_permission(new.workspace_id, module_name, 'create') then raise exception 'Create permission required'; end if;
    if new.deleted_at is not null or new.deleted_by is not null then raise exception 'New records cannot be deleted'; end if;
    new.created_by := actor;
    new.updated_by := actor;
    new.created_at := now();
    new.updated_at := now();
    return new;
  end if;
  if new.workspace_id <> old.workspace_id or new.created_by is distinct from old.created_by or new.created_at is distinct from old.created_at then
    raise exception 'Workspace and creator fields are immutable';
  end if;
  if old.deleted_at is not null then raise exception 'Deleted records are immutable'; end if;
  if new.deleted_at is distinct from old.deleted_at or new.deleted_by is distinct from old.deleted_by then
    if not app_private.has_workspace_permission(old.workspace_id, module_name, 'delete') or new.deleted_at is null then
      raise exception 'Delete permission required';
    end if;
    old_data := to_jsonb(old) - array['deleted_at','deleted_by','updated_at','updated_by'];
    new_data := to_jsonb(new) - array['deleted_at','deleted_by','updated_at','updated_by'];
    if old_data <> new_data then raise exception 'Delete may only set deletion metadata'; end if;
    new.deleted_by := actor;
  elsif not app_private.has_workspace_permission(old.workspace_id, module_name, 'update') then
    raise exception 'Update permission required';
  end if;
  new.updated_by := actor;
  new.updated_at := now();
  return new;
end;
$$;

create or replace function app_private.refresh_apartment_codes_for_tower()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  if current_setting('app.restoring_snapshot', true) = 'true' then
    return new;
  end if;
  if new.code is distinct from old.code then
    perform set_config('app.syncing_tower_structure', 'true', true);
    update public.apartments a
    set apartment_code = '__tmp_' || a.id::text
    from public.floors f
    where a.workspace_id = new.workspace_id and a.tower_id = new.id
      and f.workspace_id = a.workspace_id and f.tower_id = a.tower_id and f.id = a.floor_id
      and a.deleted_at is null;

    update public.apartments a
    set apartment_code = f.floor_number::text || lpad(a.apartment_number::text, 2, '0') || '-' || trim(new.code)
    from public.floors f
    where a.workspace_id = new.workspace_id and a.tower_id = new.id
      and f.workspace_id = a.workspace_id and f.tower_id = a.tower_id and f.id = a.floor_id
      and a.deleted_at is null
      and a.apartment_code like '__tmp_%';
    perform set_config('app.syncing_tower_structure', 'false', true);
  end if;
  return new;
end;
$$;

create or replace function app_private.sync_tower_structure()
returns trigger language plpgsql security definer set search_path = public
as $$
declare
  target_apt_floors integer;
  target_per_floor integer;
  existing_floor_count integer;
  start_floor_no integer;
  f_no integer;
  s_no integer;
  free_slot integer;
  r_floor record;
begin
  if current_setting('app.restoring_snapshot', true) = 'true' then
    return new;
  end if;
  if new.deleted_at is not null then
    return new;
  end if;

  target_apt_floors := coalesce(new.apartment_floors, new.total_floors, 0);
  target_per_floor := coalesce(new.apartments_per_floor, 0);
  start_floor_no := greatest(coalesce(new.service_floors, 0) + 1, 1);

  perform set_config('app.syncing_tower_structure', 'true', true);

  if target_apt_floors = 0 then
    update public.floors
    set deleted_at = now()
    where workspace_id = new.workspace_id and tower_id = new.id and deleted_at is null;

    update public.apartments
    set deleted_at = now()
    where workspace_id = new.workspace_id and tower_id = new.id and deleted_at is null;
  else
    -- Trim excess top active floors if contracted
    with ranked as (
      select id, row_number() over (order by floor_number asc) as rn
      from public.floors
      where workspace_id = new.workspace_id and tower_id = new.id and deleted_at is null
    )
    update public.floors f
    set deleted_at = now()
    from ranked r
    where f.id = r.id and r.rn > target_apt_floors;

    update public.apartments a
    set deleted_at = now()
    from public.floors f
    where a.workspace_id = new.workspace_id
      and a.tower_id = new.id
      and a.floor_id = f.id
      and f.deleted_at is not null
      and a.deleted_at is null;

    -- Purge soft-deleted floors that have no referencing apartments so floor numbers are free
    delete from public.floors f
    where f.workspace_id = new.workspace_id
      and f.tower_id = new.id
      and f.deleted_at is not null
      and not exists (select 1 from public.apartments a where a.floor_id = f.id);

    -- Move any remaining soft-deleted floors out of the target range so renumbering cannot hit 23505
    for r_floor in (
      select id, floor_number
      from public.floors
      where workspace_id = new.workspace_id
        and tower_id = new.id
        and deleted_at is not null
        and floor_number between start_floor_no and (start_floor_no + target_apt_floors - 1)
      order by floor_number asc
    ) loop
      select gs into free_slot
      from generate_series(99, 0, -1) as gs
      where not exists (
        select 1 from public.floors f2
        where f2.tower_id = new.id and f2.floor_number = gs
      )
      limit 1;
      if free_slot is not null then
        update public.floors set floor_number = free_slot where id = r_floor.id;
      end if;
    end loop;

    -- Re-number remaining active floors sequentially from start_floor_no = service_floors + 1
    for r_floor in (
      select id, floor_number, (start_floor_no + row_number() over (order by floor_number asc) - 1) as new_floor_number
      from public.floors
      where workspace_id = new.workspace_id and tower_id = new.id and deleted_at is null
      order by floor_number desc
    ) loop
      if r_floor.new_floor_number > r_floor.floor_number then
        update public.floors
        set floor_number = r_floor.new_floor_number,
            floor_label = 'Tầng ' || r_floor.new_floor_number::text
        where id = r_floor.id;
      end if;
    end loop;

    for r_floor in (
      select id, floor_number, (start_floor_no + row_number() over (order by floor_number asc) - 1) as new_floor_number
      from public.floors
      where workspace_id = new.workspace_id and tower_id = new.id and deleted_at is null
      order by floor_number asc
    ) loop
      if r_floor.new_floor_number < r_floor.floor_number then
        update public.floors
        set floor_number = r_floor.new_floor_number,
            floor_label = 'Tầng ' || r_floor.new_floor_number::text
        where id = r_floor.id;
      end if;
    end loop;

    select count(*)::integer into existing_floor_count
    from public.floors
    where workspace_id = new.workspace_id and tower_id = new.id and deleted_at is null;

    if existing_floor_count < target_apt_floors then
      for i in existing_floor_count..(target_apt_floors - 1) loop
        f_no := start_floor_no + i;
        insert into public.floors(workspace_id, tower_id, floor_number, floor_label)
        values (new.workspace_id, new.id, f_no, 'Tầng ' || f_no::text)
        on conflict (tower_id, floor_number) do update
          set deleted_at = null,
              deleted_by = null,
              floor_label = 'Tầng ' || f_no::text;
      end loop;
    end if;

    -- Two-pass safe refresh of active apartment codes
    update public.apartments a
    set apartment_code = '__tmp_' || a.id::text
    from public.floors f
    where a.workspace_id = new.workspace_id and a.tower_id = new.id
      and f.id = a.floor_id and a.deleted_at is null
      and a.apartment_code <> (f.floor_number::text || lpad(a.apartment_number::text, 2, '0') || '-' || trim(new.code));

    update public.apartments a
    set apartment_code = f.floor_number::text || lpad(a.apartment_number::text, 2, '0') || '-' || trim(new.code)
    from public.floors f
    where a.workspace_id = new.workspace_id and a.tower_id = new.id
      and f.id = a.floor_id and a.deleted_at is null
      and a.apartment_code like '__tmp_%';
  end if;

  if target_per_floor = 0 then
    update public.apartment_stacks
    set deleted_at = now()
    where workspace_id = new.workspace_id and tower_id = new.id and deleted_at is null;

    update public.apartments
    set deleted_at = now()
    where workspace_id = new.workspace_id and tower_id = new.id and deleted_at is null;
  else
    -- Trim excess stacks/apartments if contracted
    update public.apartment_stacks
    set deleted_at = now()
    where workspace_id = new.workspace_id and tower_id = new.id
      and stack_number > target_per_floor and deleted_at is null;

    update public.apartments
    set deleted_at = now()
    where workspace_id = new.workspace_id and tower_id = new.id
      and apartment_number > target_per_floor and deleted_at is null;

    for s_no in 1..target_per_floor loop
      insert into public.apartment_stacks(workspace_id, tower_id, stack_number)
      values (new.workspace_id, new.id, s_no)
      on conflict (tower_id, stack_number) do update set deleted_at = null, deleted_by = null;
    end loop;

    if target_apt_floors > 0 then
      insert into public.apartments(
        workspace_id, tower_id, floor_id, stack_id, apartment_number, apartment_code, status
      )
      select
        new.workspace_id,
        new.id,
        f.id,
        s.id,
        s.stack_number,
        f.floor_number::text || lpad(s.stack_number::text, 2, '0') || '-' || trim(new.code),
        'not_handed_over'
      from public.floors f
      join public.apartment_stacks s
        on s.workspace_id = new.workspace_id and s.tower_id = new.id and s.deleted_at is null
      where f.workspace_id = new.workspace_id
        and f.tower_id = new.id
        and f.deleted_at is null
        and s.stack_number <= target_per_floor
      order by f.floor_number, s.stack_number
      on conflict (tower_id, floor_id, apartment_number) do update
        set deleted_at = null,
            deleted_by = null,
            stack_id = excluded.stack_id,
            apartment_code = excluded.apartment_code;
    end if;
  end if;

  perform set_config('app.syncing_tower_structure', 'false', true);
  return new;
end;
$$;
