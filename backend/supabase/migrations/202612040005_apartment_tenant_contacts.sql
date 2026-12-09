-- Add tenant contact fields to apartments for rented status alongside owner contact

alter table public.apartments
  add column if not exists tenant_name text,
  add column if not exists tenant_phone text,
  add column if not exists tenant_email text;
