-- Migration 0004: Track tower rented service area and community room rental/booking details.

alter table public.towers
  add column if not exists rented_service_area_sqm numeric(14,2) not null default 0 check (rented_service_area_sqm >= 0),
  add column if not exists community_room_status text not null default 'free'
    check (community_room_status in ('free', 'rented', 'scheduled')),
  add column if not exists community_tenant_name text,
  add column if not exists community_tenant_phone text,
  add column if not exists community_rent_from_month text,
  add column if not exists community_rent_to_month text,
  add column if not exists community_rent_price bigint check (community_rent_price is null or community_rent_price >= 0),
  add column if not exists community_event_name text,
  add column if not exists community_booker_apartment_id uuid,
  add column if not exists community_booker_name text,
  add column if not exists community_booker_apartment_code text,
  add column if not exists community_event_date date,
  add column if not exists community_booked_date date;

alter table public.towers
  drop constraint if exists towers_rented_service_le_total_chk,
  add constraint towers_rented_service_le_total_chk
    check (service_area_sqm is null or rented_service_area_sqm <= service_area_sqm);

alter table public.towers
  drop constraint if exists towers_community_booker_apartment_fk,
  add constraint towers_community_booker_apartment_fk
    foreign key (workspace_id, community_booker_apartment_id)
    references public.apartments(workspace_id, id)
    deferrable initially deferred;
