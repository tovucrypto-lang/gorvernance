-- Migration 0003: Complete MVP domains (Catalogs, Inspections, Quick Capture Drafts),
-- expand Task/Issue/Asset/Maintenance relations, enhance Dashboard/Finance/Member/Audit RPCs,
-- and make restore_workspace_snapshot resilient against historical soft-deleted/suspended records.

create type public.inspection_item_result as enum ('passed', 'failed', 'follow_up', 'na');
create type public.quick_capture_draft_kind as enum ('note', 'photo');

-- 1. Expand existing domain tables according to MVP Spec
alter table public.tasks
  add column if not exists related_issue_id uuid,
  add column if not exists related_asset_id uuid,
  add column if not exists related_transaction_id uuid,
  add column if not exists related_maintenance_id uuid;

alter table public.tasks
  add constraint tasks_related_issue_fk foreign key (workspace_id, related_issue_id) references public.issues(workspace_id, id),
  add constraint tasks_related_asset_fk foreign key (workspace_id, related_asset_id) references public.assets(workspace_id, id),
  add constraint tasks_related_transaction_fk foreign key (workspace_id, related_transaction_id) references public.fund_transactions(workspace_id, id),
  add constraint tasks_related_maintenance_fk foreign key (workspace_id, related_maintenance_id) references public.maintenance_records(workspace_id, id);

alter table public.issues
  add column if not exists category text,
  add column if not exists location text,
  add column if not exists source text not null default 'personal_observation'
    check (source in ('personal_observation', 'resident_feedback', 'bql_report', 'inspection', 'technical_incident', 'vendor_report', 'other')),
  add column if not exists responsible_party text,
  add column if not exists resolution_details text,
  add column if not exists notes text,
  add column if not exists inspection_item_id uuid;

alter table public.assets
  add column if not exists manufacturer_model text,
  add column if not exists serial_number text,
  add column if not exists vendor text,
  add column if not exists warranty_contract text;

alter table public.maintenance_records
  add column if not exists tower_id uuid,
  add column if not exists recurrence text;

alter table public.maintenance_records
  add constraint maintenance_records_tower_fk foreign key (workspace_id, tower_id) references public.towers(workspace_id, id);

-- 2. New tables: workspace_catalogs, inspections, inspection_items, quick_capture_drafts
create table public.workspace_catalogs (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  catalog_kind text not null check (catalog_kind in (
    'task_category',
    'finance_income_category',
    'finance_expense_category',
    'maintenance_category',
    'system_category',
    'issue_category',
    'inspection_template'
  )),
  name text not null check (length(trim(name)) between 1 and 120),
  items jsonb not null default '[]'::jsonb,
  sort_order integer not null default 0,
  active boolean not null default true,
  created_by uuid references auth.users(id),
  updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  deleted_by uuid references auth.users(id),
  unique (workspace_id, id)
);

create unique index workspace_catalogs_kind_name_idx
  on public.workspace_catalogs(workspace_id, catalog_kind, lower(name))
  where deleted_at is null;

create table public.inspections (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  title text not null check (length(trim(title)) between 1 and 180),
  template_name text,
  area_location text,
  tower_id uuid,
  inspected_at date not null default current_date,
  status text not null default 'in_progress' check (status in ('draft', 'in_progress', 'completed')),
  notes text,
  created_by uuid references auth.users(id),
  updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  deleted_by uuid references auth.users(id),
  unique (workspace_id, id),
  foreign key (workspace_id, tower_id) references public.towers(workspace_id, id)
);

create table public.inspection_items (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  inspection_id uuid not null,
  title text not null check (length(trim(title)) between 1 and 240),
  result public.inspection_item_result not null default 'na',
  notes text,
  sort_order integer not null default 0,
  related_issue_id uuid,
  created_by uuid references auth.users(id),
  updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  deleted_by uuid references auth.users(id),
  unique (workspace_id, id),
  foreign key (workspace_id, inspection_id) references public.inspections(workspace_id, id) on delete cascade,
  foreign key (workspace_id, related_issue_id) references public.issues(workspace_id, id)
);

create table public.quick_capture_drafts (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  kind public.quick_capture_draft_kind not null default 'note',
  title text not null check (length(trim(title)) between 1 and 180),
  content text,
  status text not null default 'draft' check (status in ('draft', 'converted')),
  converted_entity_type text,
  converted_entity_id uuid,
  created_by uuid references auth.users(id),
  updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  deleted_at timestamptz,
  deleted_by uuid references auth.users(id),
  unique (workspace_id, id)
);

create index inspections_workspace_date_idx
  on public.inspections(workspace_id, inspected_at desc) where deleted_at is null;
create index inspection_items_inspection_idx
  on public.inspection_items(workspace_id, inspection_id, sort_order) where deleted_at is null;
create index quick_capture_drafts_workspace_idx
  on public.quick_capture_drafts(workspace_id, created_at desc) where deleted_at is null;

-- 3. Guards and RLS for new tables
create or replace function app_private.guard_catalog_record()
returns trigger
language plpgsql
security definer
set search_path = public, auth, app_private
as $$
declare
  actor uuid := auth.uid();
  old_data jsonb;
  new_data jsonb;
begin
  if auth.uid() is null and auth.role() = 'service_role' then
    return case when tg_op = 'DELETE' then old else new end;
  end if;
  if tg_op = 'DELETE' then raise exception 'Use a soft delete'; end if;
  if actor is null then return new; end if;
  if not app_private.is_workspace_admin(coalesce(new.workspace_id, old.workspace_id)) then
    raise exception 'Admin membership required to manage catalogs';
  end if;
  if tg_op = 'INSERT' then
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
    if new.deleted_at is null then raise exception 'Invalid soft delete'; end if;
    old_data := to_jsonb(old) - array['deleted_at','deleted_by','updated_at','updated_by'];
    new_data := to_jsonb(new) - array['deleted_at','deleted_by','updated_at','updated_by'];
    if old_data <> new_data then raise exception 'Delete may only set deletion metadata'; end if;
    new.deleted_by := actor;
  end if;
  new.updated_by := actor;
  new.updated_at := now();
  return new;
end;
$$;

create trigger workspace_catalogs_guard
  before insert or update or delete on public.workspace_catalogs
  for each row execute function app_private.guard_catalog_record();
create trigger workspace_catalogs_audit
  after insert or update on public.workspace_catalogs
  for each row execute function app_private.audit_domain_record();

alter table public.workspace_catalogs enable row level security;
revoke all on public.workspace_catalogs from public, anon;
grant select, insert, update on public.workspace_catalogs to authenticated;

create policy workspace_catalogs_read_member
  on public.workspace_catalogs for select to authenticated
  using (deleted_at is null and app_private.is_workspace_member(workspace_id));
create policy workspace_catalogs_insert_admin
  on public.workspace_catalogs for insert to authenticated
  with check (app_private.is_workspace_admin(workspace_id));
create policy workspace_catalogs_update_admin
  on public.workspace_catalogs for update to authenticated
  using (app_private.is_workspace_admin(workspace_id))
  with check (app_private.is_workspace_admin(workspace_id));

-- Inspections & inspection_items use the 'inspection' permission module
do $$
declare tbl text;
begin
  for tbl in select unnest(array['inspections', 'inspection_items']) loop
    execute format('create trigger %I_domain_guard before insert or update or delete on public.%I for each row execute function app_private.guard_domain_record(%L)', tbl, tbl, 'inspection');
    execute format('create trigger %I_domain_audit after insert or update on public.%I for each row execute function app_private.audit_domain_record()', tbl, tbl);
    execute format('alter table public.%I enable row level security', tbl);
    execute format('revoke all on public.%I from public, anon', tbl);
    execute format('grant select, insert, update on public.%I to authenticated', tbl);
    execute format('create policy %I on public.%I for select to authenticated using (deleted_at is null and app_private.has_workspace_permission(workspace_id, %L, ''view''))', tbl || '_read', tbl, 'inspection');
    execute format('create policy %I on public.%I for insert to authenticated with check (app_private.has_workspace_permission(workspace_id, %L, ''create''))', tbl || '_create', tbl, 'inspection');
    execute format('create policy %I on public.%I for update to authenticated using (app_private.has_workspace_permission(workspace_id, %L, ''update'') or app_private.has_workspace_permission(workspace_id, %L, ''delete'')) with check (app_private.has_workspace_permission(workspace_id, %L, ''update'') or app_private.has_workspace_permission(workspace_id, %L, ''delete''))', tbl || '_update', tbl, 'inspection', 'inspection', 'inspection', 'inspection');
  end loop;
end;
$$;

-- Quick capture drafts allow members who have tasks or operations permission
create or replace function app_private.guard_quick_capture_draft()
returns trigger
language plpgsql
security definer
set search_path = public, auth, app_private
as $$
declare
  actor uuid := auth.uid();
  old_data jsonb;
  new_data jsonb;
begin
  if auth.uid() is null and auth.role() = 'service_role' then
    return case when tg_op = 'DELETE' then old else new end;
  end if;
  if tg_op = 'DELETE' then raise exception 'Use a soft delete'; end if;
  if actor is null then return new; end if;
  if tg_op = 'INSERT' then
    if not (app_private.has_workspace_permission(new.workspace_id, 'tasks', 'create')
         or app_private.has_workspace_permission(new.workspace_id, 'operations', 'create')) then
      raise exception 'Create permission required';
    end if;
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
    if not (app_private.has_workspace_permission(old.workspace_id, 'tasks', 'delete')
         or app_private.has_workspace_permission(old.workspace_id, 'operations', 'delete')) or new.deleted_at is null then
      raise exception 'Delete permission required';
    end if;
    old_data := to_jsonb(old) - array['deleted_at','deleted_by','updated_at','updated_by'];
    new_data := to_jsonb(new) - array['deleted_at','deleted_by','updated_at','updated_by'];
    if old_data <> new_data then raise exception 'Delete may only set deletion metadata'; end if;
    new.deleted_by := actor;
  elsif not (app_private.has_workspace_permission(old.workspace_id, 'tasks', 'update')
          or app_private.has_workspace_permission(old.workspace_id, 'operations', 'update')) then
    raise exception 'Update permission required';
  end if;
  new.updated_by := actor;
  new.updated_at := now();
  return new;
end;
$$;

create trigger quick_capture_drafts_guard
  before insert or update or delete on public.quick_capture_drafts
  for each row execute function app_private.guard_quick_capture_draft();
create trigger quick_capture_drafts_audit
  after insert or update on public.quick_capture_drafts
  for each row execute function app_private.audit_domain_record();

alter table public.quick_capture_drafts enable row level security;
revoke all on public.quick_capture_drafts from public, anon;
grant select, insert, update on public.quick_capture_drafts to authenticated;

create policy quick_capture_drafts_read
  on public.quick_capture_drafts for select to authenticated
  using (
    deleted_at is null and (
      app_private.has_workspace_permission(workspace_id, 'tasks', 'view')
      or app_private.has_workspace_permission(workspace_id, 'operations', 'view')
    )
  );
create policy quick_capture_drafts_create
  on public.quick_capture_drafts for insert to authenticated
  with check (
    app_private.has_workspace_permission(workspace_id, 'tasks', 'create')
    or app_private.has_workspace_permission(workspace_id, 'operations', 'create')
  );
create policy quick_capture_drafts_update
  on public.quick_capture_drafts for update to authenticated
  using (
    app_private.has_workspace_permission(workspace_id, 'tasks', 'update')
    or app_private.has_workspace_permission(workspace_id, 'operations', 'update')
    or app_private.has_workspace_permission(workspace_id, 'tasks', 'delete')
    or app_private.has_workspace_permission(workspace_id, 'operations', 'delete')
  )
  with check (
    app_private.has_workspace_permission(workspace_id, 'tasks', 'update')
    or app_private.has_workspace_permission(workspace_id, 'operations', 'update')
    or app_private.has_workspace_permission(workspace_id, 'tasks', 'delete')
    or app_private.has_workspace_permission(workspace_id, 'operations', 'delete')
  );

-- 4. Seed default workspace catalogs (Task categories, System categories, Finance categories, Inspection templates)
create or replace function app_private.seed_workspace_catalogs_for_id(p_workspace_id uuid, p_actor_id uuid)
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.workspace_catalogs (workspace_id, catalog_kind, name, items, sort_order, created_by, updated_by)
  values
    (p_workspace_id, 'task_category', 'Kỹ thuật', '[]'::jsonb, 1, p_actor_id, p_actor_id),
    (p_workspace_id, 'task_category', 'Vận hành', '[]'::jsonb, 2, p_actor_id, p_actor_id),
    (p_workspace_id, 'task_category', 'Tài chính', '[]'::jsonb, 3, p_actor_id, p_actor_id),
    (p_workspace_id, 'task_category', 'BQT', '[]'::jsonb, 4, p_actor_id, p_actor_id),
    (p_workspace_id, 'task_category', 'Cư dân', '[]'::jsonb, 5, p_actor_id, p_actor_id),
    (p_workspace_id, 'task_category', 'Nhà cung cấp', '[]'::jsonb, 6, p_actor_id, p_actor_id),
    (p_workspace_id, 'task_category', 'Kiểm tra', '[]'::jsonb, 7, p_actor_id, p_actor_id),
    (p_workspace_id, 'task_category', 'Khác', '[]'::jsonb, 8, p_actor_id, p_actor_id),

    (p_workspace_id, 'system_category', 'Hệ thống điện', '[]'::jsonb, 1, p_actor_id, p_actor_id),
    (p_workspace_id, 'system_category', 'Cấp nước', '[]'::jsonb, 2, p_actor_id, p_actor_id),
    (p_workspace_id, 'system_category', 'Thoát nước', '[]'::jsonb, 3, p_actor_id, p_actor_id),
    (p_workspace_id, 'system_category', 'PCCC & Báo cháy', '[]'::jsonb, 4, p_actor_id, p_actor_id),
    (p_workspace_id, 'system_category', 'Thang máy', '[]'::jsonb, 5, p_actor_id, p_actor_id),
    (p_workspace_id, 'system_category', 'Thông gió & HVAC', '[]'::jsonb, 6, p_actor_id, p_actor_id),
    (p_workspace_id, 'system_category', 'CCTV & An ninh', '[]'::jsonb, 7, p_actor_id, p_actor_id),
    (p_workspace_id, 'system_category', 'Máy phát điện & BMS', '[]'::jsonb, 8, p_actor_id, p_actor_id),

    (p_workspace_id, 'finance_expense_category', 'Sửa chữa kỹ thuật', '[]'::jsonb, 1, p_actor_id, p_actor_id),
    (p_workspace_id, 'finance_expense_category', 'Vệ sinh & Cảnh quan', '[]'::jsonb, 2, p_actor_id, p_actor_id),
    (p_workspace_id, 'finance_expense_category', 'Phụ cấp & Hoạt động BQT', '[]'::jsonb, 3, p_actor_id, p_actor_id),
    (p_workspace_id, 'finance_income_category', 'Phí quản lý / Đóng góp', '[]'::jsonb, 1, p_actor_id, p_actor_id),
    (p_workspace_id, 'finance_income_category', 'Lãi tiền gửi / Thu khác', '[]'::jsonb, 2, p_actor_id, p_actor_id),
    (p_workspace_id, 'maintenance_category', 'Bảo trì định kỳ', '[]'::jsonb, 1, p_actor_id, p_actor_id),
    (p_workspace_id, 'maintenance_category', 'Thay thế thiết bị', '[]'::jsonb, 2, p_actor_id, p_actor_id),

    (p_workspace_id, 'inspection_template', 'Tầng hầm', '["Kiểm tra chống thấm & rò rỉ nước","Kiểm tra hệ thống chiếu sáng & thoát hiểm","Kiểm tra quạt thông gió tầng hầm","Kiểm tra PCCC & bình chữa cháy"]'::jsonb, 1, p_actor_id, p_actor_id),
    (p_workspace_id, 'inspection_template', 'Thang máy', '["Kiểm tra vận hành êm ái & dừng tầng","Kiểm tra đèn, quạt, intercom cứu hộ","Kiểm tra tem kiểm định còn hạn"]'::jsonb, 2, p_actor_id, p_actor_id),
    (p_workspace_id, 'inspection_template', 'Phòng kỹ thuật', '["Kiểm tra tủ điện tổng & nhiệt độ phòng","Kiểm tra máy bơm nước & đồng hồ áp suất","Kiểm tra nhật ký vận hành ca trực"]'::jsonb, 3, p_actor_id, p_actor_id),
    (p_workspace_id, 'inspection_template', 'PCCC', '["Kiểm tra tủ trung tâm báo cháy","Kiểm tra áp lực họng nước vách tường","Kiểm tra cửa chống cháy & lối thoát nạn"]'::jsonb, 4, p_actor_id, p_actor_id),
    (p_workspace_id, 'inspection_template', 'Vệ sinh & Khu vực chung', '["Kiểm tra sảnh lễ tân & hành lang các tầng","Kiểm tra nhà rác & phân loại rác","Kiểm tra khuôn viên & sân chơi"]'::jsonb, 5, p_actor_id, p_actor_id)
  on conflict do nothing;
end;
$$;

create or replace function app_private.seed_workspace_catalogs_trigger()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  perform app_private.seed_workspace_catalogs_for_id(new.id, new.created_by);
  return new;
end;
$$;

create trigger workspace_seed_catalogs
  after insert on public.workspaces
  for each row execute function app_private.seed_workspace_catalogs_trigger();

do $$
declare w record;
begin
  for w in select id, created_by from public.workspaces loop
    perform app_private.seed_workspace_catalogs_for_id(w.id, w.created_by);
  end loop;
end;
$$;

-- 5. Fix restore trigger safety (respect app.restoring_snapshot = 'true')
create or replace function app_private.ensure_tower_floors()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  if auth.role() = 'service_role' or current_setting('app.restoring_snapshot', true) = 'true' then
    return new;
  end if;
  if tg_op = 'UPDATE' and new.total_floors < old.total_floors and exists (
    select 1 from public.floors f where f.workspace_id = new.workspace_id and f.tower_id = new.id and f.floor_number > new.total_floors
  ) then raise exception 'Cannot reduce total floors while higher floor records exist'; end if;
  insert into public.floors(workspace_id, tower_id, floor_number)
  select new.workspace_id, new.id, floor_no from generate_series(1, new.total_floors) as floor_no
  on conflict (tower_id, floor_number) do nothing;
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
    update public.apartments a
    set apartment_code = lpad(f.floor_number::text, 2, '0') || lpad(a.apartment_number::text, 2, '0') || '-' || upper(new.code)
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
declare tower_code text; floor_no integer; stack_uuid uuid;
begin
  if current_setting('app.restoring_snapshot', true) = 'true' then
    return new;
  end if;
  select t.code, f.floor_number into tower_code, floor_no
  from public.towers t
  join public.floors f on f.workspace_id = t.workspace_id and f.tower_id = t.id
  where t.workspace_id = new.workspace_id and t.id = new.tower_id and f.id = new.floor_id
    and t.deleted_at is null and f.deleted_at is null;
  if tower_code is null then raise exception 'Tower and floor must belong to this workspace'; end if;
  if new.stack_id is null then
    insert into public.apartment_stacks(workspace_id, tower_id, stack_number)
    values (new.workspace_id, new.tower_id, new.apartment_number)
    on conflict (tower_id, stack_number) do nothing;
    select id into stack_uuid from public.apartment_stacks
      where workspace_id = new.workspace_id and tower_id = new.tower_id and stack_number = new.apartment_number;
    new.stack_id := stack_uuid;
  end if;
  new.apartment_code := lpad(floor_no::text, 2, '0') || lpad(new.apartment_number::text, 2, '0') || '-' || upper(tower_code);
  return new;
end;
$$;

create or replace function app_private.guard_task_assignee()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  if current_setting('app.restoring_snapshot', true) = 'true' then
    return new;
  end if;
  if new.assigned_to is not null and not exists (
    select 1 from public.workspace_members m
    where m.workspace_id = new.workspace_id and m.user_id = new.assigned_to and m.status = 'active'
  ) then raise exception 'Assignee must be an active member of this workspace'; end if;
  return new;
end;
$$;

create or replace function app_private.stamp_task_completion()
returns trigger language plpgsql
as $$
begin
  if current_setting('app.restoring_snapshot', true) = 'true' then
    return new;
  end if;
  if new.status = 'completed' and new.completed_at is null then new.completed_at := now(); end if;
  if new.status <> 'completed' and tg_op = 'UPDATE' and old.status = 'completed' and new.completed_at is not distinct from old.completed_at then
    new.completed_at := null;
  end if;
  return new;
end;
$$;

create or replace function app_private.guard_fund_transaction()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  if current_setting('app.restoring_snapshot', true) = 'true' then
    return new;
  end if;
  if not exists (
    select 1 from public.funds f
    where f.workspace_id = new.workspace_id and f.id = new.fund_id
      and f.kind in ('operation', 'board') and f.deleted_at is null
  ) then raise exception 'Transactions are only supported for Operation and Board funds'; end if;
  return new;
end;
$$;

-- 6. Upgrade RPCs: finance_summary, dashboard_summary, list_workspace_members, list_workspace_audit
create or replace function public.finance_summary(p_workspace_id uuid, p_year integer)
returns jsonb
language sql
stable
security invoker
set search_path = public
as $$
  with maint as (
    select
      coalesce((
        select ml.annual_limit from public.maintenance_limits ml
        where ml.workspace_id = p_workspace_id and ml.year = p_year and ml.deleted_at is null
        limit 1
      ), 0) as annual_limit,
      coalesce((
        select sum(ms.amount) from public.maintenance_spending ms
        where ms.workspace_id = p_workspace_id and extract(year from ms.spending_date) = p_year
          and ms.status = 'spent' and ms.deleted_at is null
      ), 0) as actual_spent,
      coalesce((
        select sum(ms.amount) from public.maintenance_spending ms
        where ms.workspace_id = p_workspace_id and extract(year from ms.spending_date) = p_year
          and ms.status = 'planned' and ms.deleted_at is null
      ), 0) as planned
  )
  select jsonb_build_object(
    'funds', coalesce((
      select jsonb_agg(jsonb_build_object(
        'id', f.id,
        'kind', f.kind,
        'openingBalance', f.opening_balance,
        'openingBalanceDate', f.opening_balance_date,
        'notes', f.notes,
        'updatedAt', f.updated_at,
        'totalIncome', coalesce(t.income, 0),
        'totalExpense', coalesce(t.expense, 0),
        'currentBalance', f.opening_balance + coalesce(t.income, 0) - coalesce(t.expense, 0),
        'latestTransaction', (
          select jsonb_build_object(
            'id', lt.id,
            'transactionType', lt.transaction_type,
            'amount', lt.amount,
            'transactionDate', lt.transaction_date,
            'sourceOrPurpose', lt.source_or_purpose
          )
          from public.fund_transactions lt
          where lt.workspace_id = f.workspace_id and lt.fund_id = f.id and lt.deleted_at is null
          order by lt.transaction_date desc, lt.created_at desc
          limit 1
        )
      ) order by f.kind)
      from public.funds f
      left join lateral (
        select
          sum(amount) filter (where transaction_type = 'income') as income,
          sum(amount) filter (where transaction_type = 'expense') as expense
        from public.fund_transactions ft
        where ft.workspace_id = f.workspace_id and ft.fund_id = f.id
          and ft.deleted_at is null
      ) t on true
      where f.workspace_id = p_workspace_id and f.deleted_at is null and f.kind in ('operation', 'board')
    ), '[]'::jsonb),
    'maintenance', (
      select jsonb_build_object(
        'annualLimit', m.annual_limit,
        'actualSpent', m.actual_spent,
        'planned', m.planned,
        'remainingLimit', m.annual_limit - m.actual_spent,
        'usagePercent', case when m.annual_limit > 0 then round((m.actual_spent::numeric * 100.0) / m.annual_limit, 1) else 0 end,
        'year', p_year
      ) from maint m
    )
  );
$$;

create or replace function public.dashboard_summary(p_workspace_id uuid)
returns jsonb
language sql
stable
security invoker
set search_path = public
as $$
  with today_vn as (
    select (now() at time zone 'Asia/Ho_Chi_Minh')::date as d,
           extract(year from (now() at time zone 'Asia/Ho_Chi_Minh'))::integer as yr
  )
  select jsonb_build_object(
    'building', jsonb_build_object(
      'towers', (select count(*) from public.towers tw where tw.workspace_id = p_workspace_id and tw.deleted_at is null),
      'apartments', count(*) filter (where a.id is not null),
      'notHandedOver', count(*) filter (where a.status = 'not_handed_over'),
      'ownerOccupied', count(*) filter (where a.status = 'owner_occupied'),
      'rented', count(*) filter (where a.status = 'rented'),
      'vacant', count(*) filter (where a.status = 'vacant'),
      'unknown', count(*) filter (where a.status = 'unknown'),
      'residentialAreaSqm', coalesce((select sum(tw.residential_area_sqm) from public.towers tw where tw.workspace_id = p_workspace_id and tw.deleted_at is null), 0),
      'serviceAreaSqm', coalesce((select sum(tw.service_area_sqm) from public.towers tw where tw.workspace_id = p_workspace_id and tw.deleted_at is null), 0),
      'communityAreaSqm', coalesce((select sum(tw.community_area_sqm) from public.towers tw where tw.workspace_id = p_workspace_id and tw.deleted_at is null), 0)
    ),
    'tasks', jsonb_build_object(
      'open', (select count(*) from public.tasks t where t.workspace_id = p_workspace_id and t.deleted_at is null and t.status in ('todo','in_progress','waiting')),
      'todo', (select count(*) from public.tasks t where t.workspace_id = p_workspace_id and t.deleted_at is null and t.status = 'todo'),
      'inProgress', (select count(*) from public.tasks t where t.workspace_id = p_workspace_id and t.deleted_at is null and t.status = 'in_progress'),
      'waiting', (select count(*) from public.tasks t where t.workspace_id = p_workspace_id and t.deleted_at is null and t.status = 'waiting'),
      'completed', (select count(*) from public.tasks t where t.workspace_id = p_workspace_id and t.deleted_at is null and t.status = 'completed'),
      'overdue', (select count(*) from public.tasks t, today_vn tv where t.workspace_id = p_workspace_id and t.deleted_at is null and t.status in ('todo','in_progress','waiting') and t.due_date < tv.d)
    ),
    'priorityTasks', coalesce((
      select jsonb_agg(sub.item) from (
        select jsonb_build_object(
          'id', t.id,
          'title', t.title,
          'status', t.status,
          'priority', t.priority,
          'due_date', t.due_date,
          'category', t.category,
          'is_overdue', (t.due_date is not null and t.due_date < tv.d),
          'is_due_today', (t.due_date is not null and t.due_date = tv.d)
        ) as item
        from public.tasks t, today_vn tv
        where t.workspace_id = p_workspace_id
          and t.deleted_at is null
          and t.status in ('todo', 'in_progress', 'waiting')
        order by
          case
            when t.due_date is not null and t.due_date < tv.d then 1
            when t.due_date is not null and t.due_date = tv.d then 2
            when t.priority = 'high' then 3
            when t.due_date is not null then 4
            else 5
          end asc,
          t.due_date asc nulls last,
          t.created_at desc
        limit 5
      ) sub
    ), '[]'::jsonb),
    'openIssues', (select count(*) from public.issues i where i.workspace_id = p_workspace_id and i.deleted_at is null and i.status in ('open','in_progress','waiting')),
    'priorityIssues', coalesce((
      select jsonb_agg(sub.item) from (
        select jsonb_build_object(
          'id', i.id,
          'title', i.title,
          'status', i.status,
          'priority', i.priority,
          'location', i.location,
          'reported_at', i.reported_at
        ) as item
        from public.issues i
        where i.workspace_id = p_workspace_id
          and i.deleted_at is null
          and i.status in ('open', 'in_progress', 'waiting')
        order by
          case i.priority when 'high' then 1 when 'medium' then 2 else 3 end asc,
          i.reported_at desc
        limit 5
      ) sub
    ), '[]'::jsonb),
    'finance', public.finance_summary(p_workspace_id, (select yr from today_vn)),
    'recentActivity', coalesce((
      select jsonb_agg(sub.item) from (
        select jsonb_build_object(
          'id', ae.id,
          'eventType', ae.event_type,
          'targetType', ae.target_type,
          'targetId', ae.target_id,
          'createdAt', ae.created_at
        ) as item
        from public.audit_events ae
        where ae.workspace_id = p_workspace_id
        order by ae.created_at desc
        limit 8
      ) sub
    ), '[]'::jsonb)
  )
  from public.apartments a
  where a.workspace_id = p_workspace_id and a.deleted_at is null;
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
      'role', m.role,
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

create or replace function public.list_workspace_audit(
  p_workspace_id uuid,
  p_limit integer default 100,
  p_target_type text default null
)
returns jsonb
language plpgsql
stable
security definer
set search_path = pg_catalog, public, app_private, auth
as $$
declare capped_limit integer := greatest(1, least(coalesce(p_limit, 100), 200));
begin
  if not app_private.is_workspace_admin(p_workspace_id) then
    raise exception 'Admin membership required';
  end if;
  return coalesce((
    select jsonb_agg(sub.item) from (
      select jsonb_build_object(
        'id', ae.id,
        'workspace_id', ae.workspace_id,
        'actor_id', ae.actor_id,
        'actor_email', u.email,
        'event_type', ae.event_type,
        'target_type', ae.target_type,
        'target_id', ae.target_id,
        'created_at', ae.created_at
      ) as item
      from public.audit_events ae
      left join auth.users u on u.id = ae.actor_id
      where ae.workspace_id = p_workspace_id
        and (p_target_type is null or ae.target_type = p_target_type)
      order by ae.created_at desc
      limit capped_limit
    ) sub
  ), '[]'::jsonb);
end;
$$;

revoke all on function public.list_workspace_members(uuid) from public, anon;
revoke all on function public.list_workspace_audit(uuid, integer, text) from public, anon;
grant execute on function public.list_workspace_members(uuid) to authenticated;
grant execute on function public.list_workspace_audit(uuid, integer, text) to authenticated;

-- 7. Update workspace_snapshot (schemaVersion 2) and restore_workspace_snapshot (supports v1 & v2)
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
    where m.workspace_id = p_workspace_id and m.user_id = p_actor_id and m.status = 'active' and m.role in ('owner','admin')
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
    where m.workspace_id = p_workspace_id and m.user_id = p_actor_id and m.status = 'active' and m.role in ('owner','admin')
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
      raise exception 'Backup is missing a supported table';
    end if;
  end loop;

  if ver = '2' then
    foreach table_name in array array['inspections','inspection_items','quick_capture_drafts','workspace_catalogs'] loop
      if jsonb_typeof(p_snapshot #> array['tables', table_name]) is distinct from 'array' then
        raise exception 'Backup is missing a supported v2 table';
      end if;
    end loop;
  end if;

  perform set_config('app.restoring_snapshot', 'true', true);

  delete from public.inspection_items where workspace_id = p_workspace_id;
  delete from public.inspections where workspace_id = p_workspace_id;
  delete from public.quick_capture_drafts where workspace_id = p_workspace_id;
  delete from public.tasks where workspace_id = p_workspace_id;
  delete from public.maintenance_records where workspace_id = p_workspace_id;
  delete from public.issues where workspace_id = p_workspace_id;
  delete from public.fund_transactions where workspace_id = p_workspace_id;
  delete from public.maintenance_spending where workspace_id = p_workspace_id;
  delete from public.management_board_members where workspace_id = p_workspace_id;
  delete from public.apartments where workspace_id = p_workspace_id;
  delete from public.apartment_stacks where workspace_id = p_workspace_id;
  delete from public.floors where workspace_id = p_workspace_id;
  delete from public.assets where workspace_id = p_workspace_id;
  delete from public.technical_systems where workspace_id = p_workspace_id;
  delete from public.maintenance_limits where workspace_id = p_workspace_id;
  delete from public.funds where workspace_id = p_workspace_id;
  delete from public.towers where workspace_id = p_workspace_id;
  delete from public.building_profile where workspace_id = p_workspace_id;
  delete from public.attachments where workspace_id = p_workspace_id;
  if ver = '2' then
    delete from public.workspace_catalogs where workspace_id = p_workspace_id;
  end if;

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

  insert into public.audit_events(workspace_id, actor_id, event_type, target_type, target_id)
  values (p_workspace_id, p_actor_id, 'workspace.restored', 'backup', p_snapshot->>'createdAt');
  return jsonb_build_object('restored', true, 'workspaceId', p_workspace_id, 'schemaVersion', ver::integer);
end;
$$;

revoke all on function app_private.guard_catalog_record() from public;
revoke all on function app_private.guard_quick_capture_draft() from public;
revoke all on function app_private.seed_workspace_catalogs_for_id(uuid, uuid) from public;
revoke all on function app_private.seed_workspace_catalogs_trigger() from public;
