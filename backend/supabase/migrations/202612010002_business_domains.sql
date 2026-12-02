create type public.apartment_status as enum ('not_handed_over', 'owner_occupied', 'rented', 'vacant', 'unknown');
create type public.task_status as enum ('todo', 'in_progress', 'waiting', 'completed', 'cancelled');
create type public.task_priority as enum ('low', 'medium', 'high');
create type public.fund_kind as enum ('maintenance', 'operation', 'board');
create type public.transaction_kind as enum ('income', 'expense');
create type public.spending_status as enum ('planned', 'spent');
create type public.issue_status as enum ('open', 'in_progress', 'waiting', 'resolved', 'closed');
create type public.backup_status as enum ('running', 'completed', 'failed');

create table public.building_profile (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null unique references public.workspaces(id) on delete cascade,
  name text not null check (length(trim(name)) between 1 and 120),
  address text,
  total_floors integer check (total_floors is null or total_floors between 0 and 99),
  basement_floors integer check (basement_floors is null or basement_floors between 0 and 20),
  operator_company text, hotline text, website text, notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id)
);

create table public.towers (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  code text not null check (code ~ '^[A-Za-z0-9-]{1,10}$'),
  total_floors integer not null check (total_floors between 0 and 99),
  apartment_floors integer check (apartment_floors is null or apartment_floors between 0 and 99),
  basement_floors integer not null default 0 check (basement_floors between 0 and 20),
  residential_area_sqm numeric(14,2) check (residential_area_sqm is null or residential_area_sqm >= 0),
  service_area_sqm numeric(14,2) check (service_area_sqm is null or service_area_sqm >= 0),
  community_area_sqm numeric(14,2) check (community_area_sqm is null or community_area_sqm >= 0),
  notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id),
  unique (workspace_id, id)
);
create unique index towers_workspace_code_idx on public.towers(workspace_id, lower(code));

create table public.floors (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  tower_id uuid not null,
  floor_number integer not null check (floor_number between 0 and 99),
  floor_label text, notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id),
  unique (workspace_id, id), unique (workspace_id, tower_id, id), unique (tower_id, floor_number),
  foreign key (workspace_id, tower_id) references public.towers(workspace_id, id) on delete cascade
);

create table public.apartment_stacks (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  tower_id uuid not null,
  stack_number integer not null check (stack_number between 1 and 99),
  apartment_type text,
  area_sqm numeric(12,2) check (area_sqm is null or area_sqm >= 0),
  layout_object_key text, notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id),
  unique (workspace_id, id), unique (workspace_id, tower_id, id), unique (tower_id, stack_number),
  foreign key (workspace_id, tower_id) references public.towers(workspace_id, id) on delete cascade
);

create table public.apartments (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  tower_id uuid not null, floor_id uuid not null, stack_id uuid,
  apartment_number integer not null check (apartment_number between 1 and 99),
  apartment_code text not null,
  status public.apartment_status not null default 'unknown',
  apartment_type_override text,
  area_sqm_override numeric(12,2) check (area_sqm_override is null or area_sqm_override >= 0),
  contact_name text, contact_phone text, contact_email text, contact_notes text,
  handover_date date, notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id),
  unique (workspace_id, id), unique (workspace_id, apartment_code), unique (tower_id, floor_id, apartment_number),
  foreign key (workspace_id, tower_id) references public.towers(workspace_id, id) on delete cascade,
  foreign key (workspace_id, tower_id, floor_id) references public.floors(workspace_id, tower_id, id) on delete cascade,
  foreign key (workspace_id, tower_id, stack_id) references public.apartment_stacks(workspace_id, tower_id, id),
  check (status not in ('owner_occupied', 'rented') or (length(trim(coalesce(contact_name, ''))) > 0 and length(trim(coalesce(contact_phone, ''))) > 0))
);

create table public.management_board_members (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  full_name text not null check (length(trim(full_name)) between 1 and 160),
  position text not null check (length(trim(position)) between 1 and 80),
  phone text, email text, apartment_id uuid, start_date date, end_date date,
  active boolean not null default true, notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id),
  foreign key (workspace_id, apartment_id) references public.apartments(workspace_id, id)
);

create table public.funds (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  kind public.fund_kind not null, opening_balance bigint not null default 0,
  opening_balance_date date not null default current_date, notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id),
  unique (workspace_id, kind), unique (workspace_id, id),
  check (opening_balance between -9000000000000000 and 9000000000000000)
);

create table public.maintenance_limits (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  year integer not null check (year between 2000 and 2200), annual_limit bigint not null check (annual_limit >= 0),
  source_notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id),
  unique (workspace_id, year), unique (workspace_id, id)
);

create table public.maintenance_spending (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  title text not null check (length(trim(title)) between 1 and 180), purpose text,
  amount bigint not null check (amount > 0), spending_date date not null,
  category text, vendor text, tower_id uuid, system_id uuid, asset_id uuid,
  status public.spending_status not null default 'planned', notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id), unique (workspace_id, id),
  foreign key (workspace_id, tower_id) references public.towers(workspace_id, id)
);

create table public.fund_transactions (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  fund_id uuid not null, transaction_type public.transaction_kind not null,
  amount bigint not null check (amount > 0), transaction_date date not null,
  source_or_purpose text not null check (length(trim(source_or_purpose)) between 1 and 180),
  category text, description text, notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id), unique (workspace_id, id),
  foreign key (workspace_id, fund_id) references public.funds(workspace_id, id)
);

create table public.tasks (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  title text not null check (length(trim(title)) between 1 and 180), description text, category text,
  priority public.task_priority not null default 'medium', status public.task_status not null default 'todo',
  start_date date, due_date date, completed_at timestamptz, assigned_to uuid references auth.users(id),
  related_apartment_id uuid, notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id), unique (workspace_id, id),
  foreign key (workspace_id, related_apartment_id) references public.apartments(workspace_id, id),
  foreign key (workspace_id, assigned_to) references public.workspace_members(workspace_id, user_id),
  check (start_date is null or due_date is null or due_date >= start_date)
);

create table public.technical_systems (
  id uuid primary key default gen_random_uuid(), workspace_id uuid not null references public.workspaces(id) on delete cascade,
  name text not null check (length(trim(name)) between 1 and 160), category text not null, location text,
  status text not null default 'active' check (status in ('active', 'inactive', 'under_maintenance')), notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(), deleted_at timestamptz,
  deleted_by uuid references auth.users(id), unique (workspace_id, id)
);

create table public.assets (
  id uuid primary key default gen_random_uuid(), workspace_id uuid not null references public.workspaces(id) on delete cascade,
  system_id uuid, name text not null check (length(trim(name)) between 1 and 160), asset_code text, location text,
  purchase_date date, warranty_until date,
  status text not null default 'active' check (status in ('active', 'inactive', 'under_maintenance', 'disposed')), notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(), deleted_at timestamptz,
  deleted_by uuid references auth.users(id), unique (workspace_id, id),
  foreign key (workspace_id, system_id) references public.technical_systems(workspace_id, id)
);

create table public.issues (
  id uuid primary key default gen_random_uuid(), workspace_id uuid not null references public.workspaces(id) on delete cascade,
  title text not null check (length(trim(title)) between 1 and 180), description text,
  priority public.task_priority not null default 'medium', status public.issue_status not null default 'open',
  system_id uuid, asset_id uuid, apartment_id uuid, reported_at timestamptz not null default now(), resolved_at timestamptz,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(), deleted_at timestamptz,
  deleted_by uuid references auth.users(id), unique (workspace_id, id),
  foreign key (workspace_id, system_id) references public.technical_systems(workspace_id, id),
  foreign key (workspace_id, asset_id) references public.assets(workspace_id, id),
  foreign key (workspace_id, apartment_id) references public.apartments(workspace_id, id)
);

create table public.maintenance_records (
  id uuid primary key default gen_random_uuid(), workspace_id uuid not null references public.workspaces(id) on delete cascade,
  asset_id uuid, system_id uuid, issue_id uuid,
  title text not null check (length(trim(title)) between 1 and 180), scheduled_at date, completed_at date, vendor text,
  cost bigint check (cost is null or cost >= 0), status text not null default 'planned'
    check (status in ('planned', 'in_progress', 'completed', 'cancelled')), notes text,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(), deleted_at timestamptz,
  deleted_by uuid references auth.users(id), unique (workspace_id, id),
  foreign key (workspace_id, asset_id) references public.assets(workspace_id, id),
  foreign key (workspace_id, system_id) references public.technical_systems(workspace_id, id),
  foreign key (workspace_id, issue_id) references public.issues(workspace_id, id)
);
create table public.attachments (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  object_key text not null unique,
  file_name text not null check (length(trim(file_name)) between 1 and 240),
  content_type text not null,
  size_bytes bigint not null check (size_bytes between 1 and 10485760),
  checksum_sha256 text not null check (checksum_sha256 ~ '^[a-f0-9]{64}$'),
  related_entity_type text,
  related_entity_id uuid,
  created_by uuid references auth.users(id), updated_by uuid references auth.users(id),
  created_at timestamptz not null default now(), updated_at timestamptz not null default now(),
  deleted_at timestamptz, deleted_by uuid references auth.users(id), unique (workspace_id, id)
);
create table public.backup_jobs (
  id uuid primary key default gen_random_uuid(),
  workspace_id uuid not null references public.workspaces(id) on delete cascade,
  initiated_by uuid not null references auth.users(id),
  status public.backup_status not null default 'running',
  object_key text,
  checksum_sha256 text,
  size_bytes bigint,
  schema_version integer,
  error_code text,
  created_at timestamptz not null default now(),
  completed_at timestamptz,
  unique (workspace_id, id),
  check (status <> 'completed' or (object_key is not null and checksum_sha256 is not null and size_bytes > 0 and schema_version is not null))
);
create or replace function app_private.audit_backup_job()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  if tg_op = 'INSERT' or new.status is distinct from old.status then
    insert into public.audit_events(workspace_id, actor_id, event_type, target_type, target_id)
    values (new.workspace_id, new.initiated_by, 'backup.' || new.status::text, 'backup_job', new.id::text);
  end if;
  return new;
end;
$$;
create trigger backup_job_audit after insert or update on public.backup_jobs
for each row execute function app_private.audit_backup_job();
revoke all on function app_private.audit_backup_job() from public;

alter table public.maintenance_spending
  add constraint maintenance_spending_system_fk foreign key (workspace_id, system_id) references public.technical_systems(workspace_id, id),
  add constraint maintenance_spending_asset_fk foreign key (workspace_id, asset_id) references public.assets(workspace_id, id);

create or replace function app_private.ensure_tower_floors()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  if auth.role() = 'service_role' then return new; end if;
  if tg_op = 'UPDATE' and new.total_floors < old.total_floors and exists (
    select 1 from public.floors f where f.workspace_id = new.workspace_id and f.tower_id = new.id and f.floor_number > new.total_floors
  ) then raise exception 'Cannot reduce total floors while higher floor records exist'; end if;
  insert into public.floors(workspace_id, tower_id, floor_number)
  select new.workspace_id, new.id, floor_no from generate_series(1, new.total_floors) as floor_no
  on conflict (tower_id, floor_number) do nothing;
  return new;
end;
$$;
create trigger tower_create_floors after insert or update of total_floors on public.towers
for each row execute function app_private.ensure_tower_floors();

create or replace function app_private.refresh_apartment_codes_for_tower()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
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
create trigger tower_refresh_apartment_codes after update of code on public.towers
for each row execute function app_private.refresh_apartment_codes_for_tower();

create or replace function app_private.generate_apartment_code()
returns trigger language plpgsql security definer set search_path = public
as $$
declare tower_code text; floor_no integer; stack_uuid uuid;
begin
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
create trigger apartment_generate_code
before insert or update of workspace_id, tower_id, floor_id, apartment_number
on public.apartments for each row execute function app_private.generate_apartment_code();

create or replace function app_private.guard_task_assignee()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  if new.assigned_to is not null and not exists (
    select 1 from public.workspace_members m
    where m.workspace_id = new.workspace_id and m.user_id = new.assigned_to and m.status = 'active'
  ) then raise exception 'Assignee must be an active member of this workspace'; end if;
  return new;
end;
$$;
create trigger task_assignee_guard before insert or update of workspace_id, assigned_to on public.tasks
for each row execute function app_private.guard_task_assignee();

create or replace function app_private.stamp_task_completion()
returns trigger language plpgsql
as $$
begin
  if new.status = 'completed' and new.completed_at is null then new.completed_at := now(); end if;
  if new.status <> 'completed' and tg_op = 'UPDATE' and old.status = 'completed' and new.completed_at is not distinct from old.completed_at then
    new.completed_at := null;
  end if;
  return new;
end;
$$;
create trigger task_completion_timestamp before insert or update of status on public.tasks
for each row execute function app_private.stamp_task_completion();

create or replace function app_private.guard_fund_transaction()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  if not exists (
    select 1 from public.funds f
    where f.workspace_id = new.workspace_id and f.id = new.fund_id
      and f.kind in ('operation', 'board') and f.deleted_at is null
  ) then raise exception 'Transactions are only supported for Operation and Board funds'; end if;
  return new;
end;
$$;
create trigger fund_transaction_kind_guard before insert or update of workspace_id, fund_id
on public.fund_transactions for each row execute function app_private.guard_fund_transaction();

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

create or replace function app_private.audit_domain_record()
returns trigger language plpgsql security definer set search_path = public, auth
as $$
begin
  if auth.uid() is not null then
    insert into public.audit_events(workspace_id, actor_id, event_type, target_type, target_id)
    values (new.workspace_id, auth.uid(), tg_table_name || '.' || lower(tg_op), tg_table_name, new.id::text);
  end if;
  return new;
end;
$$;

do $$
declare item record;
begin
  for item in select * from (values
    ('building_profile','building'), ('towers','building'), ('floors','building'),
    ('apartment_stacks','building'), ('apartments','building'), ('management_board_members','building'),
    ('funds','finance'), ('maintenance_limits','finance'), ('maintenance_spending','finance'),
    ('fund_transactions','finance'), ('tasks','tasks'), ('technical_systems','operations'),
    ('assets','operations'), ('issues','operations'), ('maintenance_records','operations'), ('attachments','attachments')
  ) as t(table_name, module_name)
  loop
    execute format('create trigger %I_domain_guard before insert or update or delete on public.%I for each row execute function app_private.guard_domain_record(%L)', item.table_name, item.table_name, item.module_name);
    execute format('create trigger %I_domain_audit after insert or update on public.%I for each row execute function app_private.audit_domain_record()', item.table_name, item.table_name);
    execute format('alter table public.%I enable row level security', item.table_name);
    execute format('revoke all on public.%I from public, anon', item.table_name);
    execute format('grant select, insert, update on public.%I to authenticated', item.table_name);
    execute format('create policy %I on public.%I for select to authenticated using (deleted_at is null and app_private.has_workspace_permission(workspace_id, %L, ''view''))', item.table_name || '_read', item.table_name, item.module_name);
    execute format('create policy %I on public.%I for insert to authenticated with check (app_private.has_workspace_permission(workspace_id, %L, ''create''))', item.table_name || '_create', item.table_name, item.module_name);
    execute format('create policy %I on public.%I for update to authenticated using (app_private.has_workspace_permission(workspace_id, %L, ''update'') or app_private.has_workspace_permission(workspace_id, %L, ''delete'')) with check (app_private.has_workspace_permission(workspace_id, %L, ''update'') or app_private.has_workspace_permission(workspace_id, %L, ''delete''))', item.table_name || '_update', item.table_name, item.module_name, item.module_name, item.module_name, item.module_name);
  end loop;
end;
$$;

create index floors_workspace_tower_idx on public.floors(workspace_id, tower_id, floor_number) where deleted_at is null;
create index apartments_workspace_tower_floor_idx on public.apartments(workspace_id, tower_id, floor_id) where deleted_at is null;
create index tasks_workspace_status_due_idx on public.tasks(workspace_id, status, due_date) where deleted_at is null;
create index fund_transactions_workspace_date_idx on public.fund_transactions(workspace_id, transaction_date desc) where deleted_at is null;
create index maintenance_spending_workspace_date_idx on public.maintenance_spending(workspace_id, spending_date desc) where deleted_at is null;
create index issues_workspace_status_idx on public.issues(workspace_id, status) where deleted_at is null;
create index attachments_workspace_created_idx on public.attachments(workspace_id, created_at desc) where deleted_at is null;
create index backup_jobs_workspace_created_idx on public.backup_jobs(workspace_id, created_at desc);

revoke all on function app_private.guard_domain_record() from public;
revoke all on function app_private.audit_domain_record() from public;
revoke all on function app_private.ensure_tower_floors() from public;
revoke all on function app_private.generate_apartment_code() from public;
alter table public.backup_jobs enable row level security;
revoke all on public.backup_jobs from public, anon, authenticated;

insert into public.funds(workspace_id, kind, opening_balance)
select w.id, k.kind::public.fund_kind, 0
from public.workspaces w cross join (values ('maintenance'), ('operation'), ('board')) as k(kind)
on conflict (workspace_id, kind) do nothing;

insert into public.building_profile(workspace_id, name)
select id, name from public.workspaces
on conflict (workspace_id) do nothing;

create or replace function app_private.seed_workspace_business_defaults()
returns trigger language plpgsql security definer set search_path = public
as $$
begin
  insert into public.building_profile(workspace_id, name) values (new.id, new.name);
  insert into public.funds(workspace_id, kind) values
    (new.id, 'maintenance'), (new.id, 'operation'), (new.id, 'board');
  return new;
end;
$$;
create trigger workspace_seed_business_defaults after insert on public.workspaces
for each row execute function app_private.seed_workspace_business_defaults();
revoke all on function app_private.seed_workspace_business_defaults() from public;

create or replace function public.finance_summary(p_workspace_id uuid, p_year integer)
returns jsonb
language sql
stable
security invoker
set search_path = public
as $$
  select jsonb_build_object(
    'funds', coalesce((
      select jsonb_agg(jsonb_build_object(
        'id', f.id,
        'kind', f.kind,
        'openingBalance', f.opening_balance,
        'openingBalanceDate', f.opening_balance_date,
        'totalIncome', coalesce(t.income, 0),
        'totalExpense', coalesce(t.expense, 0),
        'currentBalance', f.opening_balance + coalesce(t.income, 0) - coalesce(t.expense, 0)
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
    'maintenance', jsonb_build_object(
      'annualLimit', coalesce((
        select ml.annual_limit from public.maintenance_limits ml
        where ml.workspace_id = p_workspace_id and ml.year = p_year and ml.deleted_at is null
        limit 1
      ), 0),
      'actualSpent', coalesce((
        select sum(ms.amount) from public.maintenance_spending ms
        where ms.workspace_id = p_workspace_id and extract(year from ms.spending_date) = p_year
          and ms.status = 'spent' and ms.deleted_at is null
      ), 0),
      'planned', coalesce((
        select sum(ms.amount) from public.maintenance_spending ms
        where ms.workspace_id = p_workspace_id and extract(year from ms.spending_date) = p_year
          and ms.status = 'planned' and ms.deleted_at is null
      ), 0),
      'year', p_year
    )
  );
$$;
revoke all on function public.finance_summary(uuid, integer) from public, anon;
grant execute on function public.finance_summary(uuid, integer) to authenticated;

create or replace function public.dashboard_summary(p_workspace_id uuid)
returns jsonb
language sql
stable
security invoker
set search_path = public
as $$
  select jsonb_build_object(
    'building', jsonb_build_object(
      'apartments', count(*) filter (where a.id is not null),
      'notHandedOver', count(*) filter (where a.status = 'not_handed_over'),
      'ownerOccupied', count(*) filter (where a.status = 'owner_occupied'),
      'rented', count(*) filter (where a.status = 'rented'),
      'vacant', count(*) filter (where a.status = 'vacant'),
      'unknown', count(*) filter (where a.status = 'unknown')
    ),
    'tasks', jsonb_build_object(
      'open', (select count(*) from public.tasks t where t.workspace_id = p_workspace_id and t.deleted_at is null and t.status in ('todo','in_progress','waiting')),
      'completed', (select count(*) from public.tasks t where t.workspace_id = p_workspace_id and t.deleted_at is null and t.status = 'completed'),
      'overdue', (select count(*) from public.tasks t where t.workspace_id = p_workspace_id and t.deleted_at is null and t.status in ('todo','in_progress','waiting') and t.due_date < (now() at time zone 'Asia/Ho_Chi_Minh')::date)
    ),
    'openIssues', (select count(*) from public.issues i where i.workspace_id = p_workspace_id and i.deleted_at is null and i.status in ('open','in_progress','waiting'))
  )
  from public.apartments a
  where a.workspace_id = p_workspace_id and a.deleted_at is null;
$$;
revoke all on function public.dashboard_summary(uuid) from public, anon;
grant execute on function public.dashboard_summary(uuid) to authenticated;
revoke all on function app_private.guard_fund_transaction() from public;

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
    'schemaVersion', 1,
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
set search_path = pg_catalog, public, auth
as $$
declare table_name text;
begin
  if auth.role() <> 'service_role' then raise exception 'Service role required'; end if;
  if not exists (
    select 1 from public.workspace_members m
    where m.workspace_id = p_workspace_id and m.user_id = p_actor_id and m.status = 'active' and m.role in ('owner','admin')
  ) then raise exception 'Owner/Admin membership required'; end if;
  if p_snapshot->>'schemaVersion' <> '1' or p_snapshot->>'workspaceId' <> p_workspace_id::text then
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

  delete from public.maintenance_records where workspace_id = p_workspace_id;
  delete from public.issues where workspace_id = p_workspace_id;
  delete from public.fund_transactions where workspace_id = p_workspace_id;
  delete from public.maintenance_spending where workspace_id = p_workspace_id;
  delete from public.tasks where workspace_id = p_workspace_id;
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

  insert into public.building_profile select * from jsonb_populate_recordset(null::public.building_profile, p_snapshot #> '{tables,building_profile}');
  insert into public.towers select * from jsonb_populate_recordset(null::public.towers, p_snapshot #> '{tables,towers}');
  insert into public.floors select * from jsonb_populate_recordset(null::public.floors, p_snapshot #> '{tables,floors}');
  insert into public.apartment_stacks select * from jsonb_populate_recordset(null::public.apartment_stacks, p_snapshot #> '{tables,apartment_stacks}');
  insert into public.apartments select * from jsonb_populate_recordset(null::public.apartments, p_snapshot #> '{tables,apartments}');
  insert into public.management_board_members select * from jsonb_populate_recordset(null::public.management_board_members, p_snapshot #> '{tables,management_board_members}');
  insert into public.funds select * from jsonb_populate_recordset(null::public.funds, p_snapshot #> '{tables,funds}');
  insert into public.maintenance_limits select * from jsonb_populate_recordset(null::public.maintenance_limits, p_snapshot #> '{tables,maintenance_limits}');
  insert into public.maintenance_spending select * from jsonb_populate_recordset(null::public.maintenance_spending, p_snapshot #> '{tables,maintenance_spending}');
  insert into public.fund_transactions select * from jsonb_populate_recordset(null::public.fund_transactions, p_snapshot #> '{tables,fund_transactions}');
  insert into public.tasks select * from jsonb_populate_recordset(null::public.tasks, p_snapshot #> '{tables,tasks}');
  insert into public.technical_systems select * from jsonb_populate_recordset(null::public.technical_systems, p_snapshot #> '{tables,technical_systems}');
  insert into public.assets select * from jsonb_populate_recordset(null::public.assets, p_snapshot #> '{tables,assets}');
  insert into public.issues select * from jsonb_populate_recordset(null::public.issues, p_snapshot #> '{tables,issues}');
  insert into public.maintenance_records select * from jsonb_populate_recordset(null::public.maintenance_records, p_snapshot #> '{tables,maintenance_records}');
  insert into public.attachments select * from jsonb_populate_recordset(null::public.attachments, p_snapshot #> '{tables,attachments}');

  insert into public.audit_events(workspace_id, actor_id, event_type, target_type, target_id)
  values (p_workspace_id, p_actor_id, 'workspace.restored', 'backup', p_snapshot->>'createdAt');
  return jsonb_build_object('restored', true, 'workspaceId', p_workspace_id, 'schemaVersion', 1);
end;
$$;
revoke all on function public.workspace_snapshot(uuid, uuid) from public, anon, authenticated;
revoke all on function public.restore_workspace_snapshot(uuid, uuid, jsonb) from public, anon, authenticated;
grant execute on function public.workspace_snapshot(uuid, uuid) to service_role;
grant execute on function public.restore_workspace_snapshot(uuid, uuid, jsonb) to service_role;
