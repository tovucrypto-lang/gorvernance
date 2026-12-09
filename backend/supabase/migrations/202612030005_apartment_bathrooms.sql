-- Migration 0005: Add bathroom_count to apartment_stacks and bathroom_count_override to apartments.

alter table public.apartment_stacks
  add column if not exists bathroom_count integer check (bathroom_count is null or bathroom_count between 0 and 20);

alter table public.apartments
  add column if not exists bathroom_count_override integer check (bathroom_count_override is null or bathroom_count_override between 0 and 20);
