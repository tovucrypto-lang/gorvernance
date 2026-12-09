-- Add counterparty ("Nhận từ ai / Gửi đến ai") and status ("Trạng thái") to fund_transactions,
-- and enrich finance_summary RPC with maintenance fund balance + latest spending.

alter table public.fund_transactions
  add column if not exists counterparty text,
  add column if not exists status text not null default 'completed'
    check (status in ('completed', 'pending', 'cancelled'));

create or replace function public.finance_summary(p_workspace_id uuid, p_year integer)
returns jsonb
language sql
stable
security invoker
set search_path = public
as $$
  with today_vn as (
    select (now() at time zone 'Asia/Ho_Chi_Minh')::date as d
  ),
  maint as (
    select
      mf.id as fund_id,
      coalesce(mf.opening_balance, 0) as opening_balance,
      mf.opening_balance_date,
      mf.updated_at as fund_updated_at,
      coalesce((
        select sum(ms.amount) from public.maintenance_spending ms
        where ms.workspace_id = p_workspace_id
          and ms.status = 'spent'
          and ms.deleted_at is null
          and (mf.opening_balance_date is null or ms.spending_date >= mf.opening_balance_date)
      ), 0) as spent_since_opening,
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
    from public.funds mf
    where mf.workspace_id = p_workspace_id and mf.kind = 'maintenance' and mf.deleted_at is null
    limit 1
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
        'pendingIncome', coalesce(t.pending_income, 0),
        'pendingExpense', coalesce(t.pending_expense, 0),
        'currentBalance', f.opening_balance + coalesce(t.income, 0) - coalesce(t.expense, 0),
        'latestTransaction', (
          select jsonb_build_object(
            'id', lt.id,
            'transactionType', lt.transaction_type,
            'amount', lt.amount,
            'transactionDate', lt.transaction_date,
            'sourceOrPurpose', lt.source_or_purpose,
            'counterparty', lt.counterparty,
            'status', lt.status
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
          sum(amount) filter (where transaction_type = 'income' and coalesce(status, 'completed') = 'completed') as income,
          sum(amount) filter (where transaction_type = 'expense' and coalesce(status, 'completed') = 'completed') as expense,
          sum(amount) filter (where transaction_type = 'income' and status = 'pending') as pending_income,
          sum(amount) filter (where transaction_type = 'expense' and status = 'pending') as pending_expense
        from public.fund_transactions ft
        where ft.workspace_id = f.workspace_id and ft.fund_id = f.id
          and ft.deleted_at is null
      ) t on true
      where f.workspace_id = p_workspace_id and f.deleted_at is null and f.kind in ('operation', 'board')
    ), '[]'::jsonb),
    'maintenance', (
      select jsonb_build_object(
        'fundId', m.fund_id,
        'openingBalance', m.opening_balance,
        'openingBalanceDate', m.opening_balance_date,
        'fundUpdatedAt', m.fund_updated_at,
        'currentBalance', m.opening_balance - m.spent_since_opening,
        'annualLimit', m.annual_limit,
        'actualSpent', m.actual_spent,
        'planned', m.planned,
        'remainingLimit', m.annual_limit - m.actual_spent,
        'usagePercent', case when m.annual_limit > 0 then round((m.actual_spent::numeric * 100.0) / m.annual_limit, 1) else 0 end,
        'year', p_year,
        'latestSpending', (
          select jsonb_build_object(
            'id', ls.id,
            'title', ls.title,
            'amount', ls.amount,
            'spendingDate', ls.spending_date,
            'status', ls.status,
            'vendor', ls.vendor
          )
          from public.maintenance_spending ls, today_vn
          where ls.workspace_id = p_workspace_id and ls.deleted_at is null
            and extract(year from ls.spending_date) = p_year
          order by (case when ls.status = 'spent' or ls.spending_date <= today_vn.d then 0 else 1 end) asc,
            ls.spending_date desc, ls.created_at desc
          limit 1
        )
      ) from maint m
    )
  );
$$;
