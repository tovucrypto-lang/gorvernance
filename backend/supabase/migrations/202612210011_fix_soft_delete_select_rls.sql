-- Allow soft-delete UPDATE statements (including PostgREST count/RETURNING) for actors with delete permission
-- while continuing to hide soft-deleted rows from view-only queries.

do $$
declare
  item record;
begin
  for item in select * from (values
    ('building_profile', 'building'),
    ('towers', 'building'),
    ('floors', 'building'),
    ('apartment_stacks', 'building'),
    ('apartments', 'building'),
    ('management_board_members', 'building'),
    ('funds', 'finance'),
    ('maintenance_limits', 'finance'),
    ('maintenance_spending', 'finance'),
    ('fund_transactions', 'finance'),
    ('tasks', 'tasks'),
    ('technical_systems', 'operations'),
    ('assets', 'operations'),
    ('issues', 'operations'),
    ('maintenance_records', 'operations'),
    ('attachments', 'attachments'),
    ('inspections', 'inspection'),
    ('inspection_items', 'inspection')
  ) as t(table_name, module_name)
  loop
    execute format('drop policy if exists %I on public.%I', item.table_name || '_read', item.table_name);
    execute format(
      'create policy %I on public.%I for select to authenticated using ((deleted_at is null and app_private.has_workspace_permission(workspace_id, %L, ''view'')) or app_private.has_workspace_permission(workspace_id, %L, ''delete''))',
      item.table_name || '_read',
      item.table_name,
      item.module_name,
      item.module_name
    );
  end loop;
end;
$$;

drop policy if exists workspace_catalogs_read_member on public.workspace_catalogs;
create policy workspace_catalogs_read_member
  on public.workspace_catalogs for select to authenticated
  using (
    (deleted_at is null and app_private.is_workspace_member(workspace_id))
    or app_private.is_workspace_admin(workspace_id)
  );

drop policy if exists quick_capture_drafts_read on public.quick_capture_drafts;
create policy quick_capture_drafts_read
  on public.quick_capture_drafts for select to authenticated
  using (
    (
      deleted_at is null and (
        app_private.has_workspace_permission(workspace_id, 'tasks', 'view')
        or app_private.has_workspace_permission(workspace_id, 'operations', 'view')
      )
    )
    or app_private.has_workspace_permission(workspace_id, 'tasks', 'delete')
    or app_private.has_workspace_permission(workspace_id, 'operations', 'delete')
  );
