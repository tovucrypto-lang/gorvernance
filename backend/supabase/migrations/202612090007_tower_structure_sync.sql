-- Migration 0007: Support configurable tower structure (service_floors, apartments_per_floor, flexible tower name)
-- and automatically expand floors, apartment_stacks, and apartments when Admin reconfigures towers.

alter table public.towers
  drop constraint if exists towers_code_check;

alter table public.towers
  add column if not exists service_floors integer check (service_floors is null or service_floors between 0 and 99),
  add column if not exists apartments_per_floor integer check (apartments_per_floor is null or apartments_per_floor between 0 and 99),
  add constraint towers_code_check check (length(trim(code)) between 1 and 40);

update public.towers t
set
  service_floors = coalesce(t.service_floors, 1),
  apartments_per_floor = coalesce(
    t.apartments_per_floor,
    (
      select count(*)::integer
      from public.apartment_stacks s
      where s.workspace_id = t.workspace_id
        and s.tower_id = t.id
        and s.deleted_at is null
    )
  )
where t.deleted_at is null;

create or replace function app_private.refresh_apartment_codes_for_tower()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  if current_setting('app.restoring_snapshot', true) = 'true' then
    return new;
  end if;
  if new.code is distinct from old.code then
    update public.apartments a
    set apartment_code = f.floor_number::text || lpad(a.apartment_number::text, 2, '0') || '-' || trim(new.code)
    from public.floors f
    where a.workspace_id = new.workspace_id and a.tower_id = new.id
      and f.workspace_id = a.workspace_id and f.tower_id = a.tower_id and f.id = a.floor_id
      and a.deleted_at is null;
  end if;
  return new;
end;
$$;

create or replace function app_private.generate_apartment_code()
returns trigger language plpgsql security definer set search_path = public
as $$
declare
  tower_code text;
  floor_no integer;
  matched_stack_id uuid;
begin
  if current_setting('app.restoring_snapshot', true) = 'true' then
    return new;
  end if;
  select t.code, f.floor_number into tower_code, floor_no
  from public.towers t
  join public.floors f on f.workspace_id = t.workspace_id and f.tower_id = t.id
  where t.workspace_id = new.workspace_id and t.id = new.tower_id and f.id = new.floor_id
    and t.deleted_at is null and f.deleted_at is null;
  if tower_code is null or floor_no is null then
    raise exception 'Invalid tower_id or floor_id for apartment';
  end if;
  if new.stack_id is null then
    select s.id into matched_stack_id
    from public.apartment_stacks s
    where s.workspace_id = new.workspace_id and s.tower_id = new.tower_id
      and s.stack_number = new.apartment_number and s.deleted_at is null;
    if matched_stack_id is null then
      insert into public.apartment_stacks(workspace_id, tower_id, stack_number)
      values (new.workspace_id, new.tower_id, new.apartment_number)
      on conflict (tower_id, stack_number) do update set deleted_at = null
      returning id into matched_stack_id;
    end if;
    new.stack_id := matched_stack_id;
  end if;
  new.apartment_code := floor_no::text || lpad(new.apartment_number::text, 2, '0') || '-' || trim(tower_code);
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

  if target_apt_floors > 0 then
    -- Trim excess top floors if contracted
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

    -- Re-number remaining active floors sequentially from start_floor_no = service_floors + 1
    -- Two-pass safe shift: assign descending or ascending to avoid unique(tower_id, floor_number) conflicts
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
        on conflict (tower_id, floor_number) do update set deleted_at = null, floor_label = 'Tầng ' || f_no::text;
      end loop;
    end if;

    -- Refresh apartment codes if floor numbers or tower code shifted (safe against unique code collisions)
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

  if target_per_floor > 0 then
    for s_no in 1..target_per_floor loop
      insert into public.apartment_stacks(workspace_id, tower_id, stack_number)
      values (new.workspace_id, new.id, s_no)
      on conflict (tower_id, stack_number) do update set deleted_at = null;
    end loop;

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
      and not exists (
        select 1 from public.apartments a
        where a.workspace_id = new.workspace_id
          and a.tower_id = new.id
          and a.floor_id = f.id
          and a.apartment_number = s.stack_number
      )
    order by f.floor_number, s.stack_number;
  end if;

  return new;
end;
$$;

drop trigger if exists trg_sync_tower_structure on public.towers;
create trigger trg_sync_tower_structure
  after insert or update of code, service_floors, apartment_floors, apartments_per_floor
  on public.towers
  for each row execute function app_private.sync_tower_structure();
