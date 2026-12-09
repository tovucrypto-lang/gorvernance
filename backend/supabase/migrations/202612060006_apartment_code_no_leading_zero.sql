-- Remove leading zero from floor prefix in apartment_code:
-- e.g. 201-B1..211-B1 (floor 2), ..., 911-B1 (floor 9), 1001-B1..2111-B1 (floors 10-21)

create or replace function app_private.refresh_apartment_codes_for_tower()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  if current_setting('app.restoring_snapshot', true) = 'true' then
    return new;
  end if;
  if new.code is distinct from old.code then
    update public.apartments a
    set apartment_code = f.floor_number::text || lpad(a.apartment_number::text, 2, '0') || '-' || upper(new.code)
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
  new.apartment_code := floor_no::text || lpad(new.apartment_number::text, 2, '0') || '-' || upper(tower_code);
  return new;
end;
$$;

-- Backfill existing apartment codes in place
update public.apartments a
set apartment_code = f.floor_number::text || lpad(a.apartment_number::text, 2, '0') || '-' || upper(t.code)
from public.floors f
join public.towers t on t.workspace_id = f.workspace_id and t.id = f.tower_id
where a.workspace_id = f.workspace_id
  and a.tower_id = f.tower_id
  and a.floor_id = f.id;

update public.towers t
set community_booker_apartment_code = a.apartment_code
from public.apartments a
where t.community_booker_apartment_id = a.id
  and t.workspace_id = a.workspace_id;
