-- =============================================================================
-- ATUL SALON — COMPLETE PRODUCTION SUPABASE SQL SCHEMA (v2 SECURITY + OTP)
-- Owner / Admin: Atul Tathe | Mobile: 9028502770 | Shop: Atul Salon
-- Location: Hutatma Chowk, Daund, Pune - 413801
-- Default UPI ID: shahidmulani500@oksbi | Timezone: Asia/Kolkata | Currency: ₹
-- =============================================================================
-- Run this ENTIRE script once in Supabase Dashboard -> SQL Editor -> New Query.
-- =============================================================================

-- 1. EXTENSIONS
create extension if not exists pgcrypto with schema extensions;
create extension if not exists btree_gist;

-- 2. PROFILES (role, phone_verified & is_blocked cannot be escalated by client)
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  username text unique,
  full_name text not null check (char_length(trim(full_name)) >= 2),
  first_name text not null,
  mobile text not null check (mobile ~ '^[6-9][0-9]{9}$'),
  email text not null default '',
  auth_email text not null default '',
  phone_verified boolean not null default false,
  firebase_uid text,
  is_blocked boolean not null default false,
  blocked_reason text,
  role text not null default 'customer' check (role in ('customer', 'admin')),
  preferred_language text not null default 'en' check (preferred_language in ('en', 'mr', 'hi')),
  theme_mode text not null default 'system' check (theme_mode in ('light', 'dark', 'system')),
  accent_color text not null default '#D49A3A',
  notifications_enabled boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

alter table public.profiles add column if not exists username text;
alter table public.profiles add column if not exists auth_email text not null default '';
alter table public.profiles add column if not exists phone_verified boolean not null default false;
alter table public.profiles add column if not exists firebase_uid text;
alter table public.profiles add column if not exists is_blocked boolean not null default false;
alter table public.profiles add column if not exists blocked_reason text;
alter table public.profiles add column if not exists preferred_language text not null default 'en';
alter table public.profiles add column if not exists avatar_url text;
do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'profiles_username_key') then
    alter table public.profiles add constraint profiles_username_key unique (username);
  end if;
exception when duplicate_object then null;
end $$;
do $$
begin
  alter table public.profiles drop constraint if exists profiles_mobile_key;
exception when others then null;
end $$;
alter table public.profiles drop constraint if exists profiles_preferred_language_check;
alter table public.profiles
  add constraint profiles_preferred_language_check check (preferred_language in ('en', 'mr', 'hi'));

-- Backfill auth_email from authoritative auth.users.email (fixes Invalid Credentials from stale auth_email)
update public.profiles p
set auth_email = u.email
from auth.users u
where p.id = u.id
  and coalesce(u.email, '') <> ''
  and lower(coalesce(p.auth_email, '')) <> lower(u.email);

update public.profiles
set auth_email = email
where coalesce(auth_email, '') = '' and coalesce(email, '') <> '';

-- Ensure existing admin accounts linked to auth.users have confirmed emails so GoTrue login is not blocked
update auth.users u
set email_confirmed_at = coalesce(u.email_confirmed_at, now())
from public.profiles p
where p.id = u.id
  and p.role = 'admin'
  and u.email_confirmed_at is null;

-- 3. SHOP SETTINGS (single row id = 1)
create table if not exists public.shop_settings (
  id integer primary key default 1 check (id = 1),
  shop_name text not null default 'Atul Salon',
  owner_name text not null default 'Atul Tathe',
  owner_mobile text not null default '9028502770',
  whatsapp_number text not null default '9028502770',
  contact_email text not null default '',
  upi_id text not null default 'shahidmulani500@oksbi',
  upi_payee_name text not null default 'Atul Salon',
  timezone text not null default 'Asia/Kolkata',
  slot_interval_minutes integer not null default 30 check (slot_interval_minutes in (15, 20, 30, 45, 60)),
  cancellation_window_hours integer not null default 2 check (cancellation_window_hours >= 0 and cancellation_window_hours <= 72),
  address text not null default 'Hutatma Chowk, Daund, Pune - 413801',
  i18n_overrides jsonb not null default '{}'::jsonb,
  updated_at timestamptz not null default now()
);

alter table public.shop_settings add column if not exists whatsapp_number text not null default '9028502770';
alter table public.shop_settings add column if not exists contact_email text not null default '';
alter table public.shop_settings add column if not exists i18n_overrides jsonb not null default '{}'::jsonb;
alter table public.shop_settings add column if not exists salon_description text not null default '';
alter table public.shop_settings add column if not exists salon_logo_url text not null default '';
alter table public.shop_settings add column if not exists maps_url text not null default '';
alter table public.shop_settings add column if not exists directions_info text not null default '';
alter table public.shop_settings add column if not exists max_advance_days integer not null default 30;
alter table public.shop_settings add column if not exists reschedule_window_hours integer not null default 2;
alter table public.shop_settings add column if not exists lunch_break_enabled boolean not null default true;
alter table public.shop_settings add column if not exists lunch_break_start time not null default '14:00';
alter table public.shop_settings add column if not exists lunch_break_end time not null default '17:00';
alter table public.shop_settings add column if not exists lunch_break_label text not null default 'LUNCH & REST BREAK – 2:00 PM to 5:00 PM';
alter table public.shop_settings add column if not exists weekly_holiday_note text not null default '';
alter table public.shop_settings add column if not exists cash_enabled boolean not null default true;
alter table public.shop_settings add column if not exists upi_enabled boolean not null default true;
alter table public.shop_settings add column if not exists payment_instructions text not null default '';
alter table public.shop_settings add column if not exists default_language text not null default 'en';
alter table public.shop_settings add column if not exists registration_enabled boolean not null default true;
alter table public.shop_settings add column if not exists notifications_enabled boolean not null default true;

do $$
begin
  if not exists (select 1 from pg_constraint where conname = 'chk_shop_lunch_order') then
    alter table public.shop_settings
      add constraint chk_shop_lunch_order check (lunch_break_end > lunch_break_start);
  end if;
  if not exists (select 1 from pg_constraint where conname = 'chk_shop_max_advance') then
    alter table public.shop_settings
      add constraint chk_shop_max_advance check (max_advance_days between 1 and 90);
  end if;
  if not exists (select 1 from pg_constraint where conname = 'chk_shop_reschedule_window') then
    alter table public.shop_settings
      add constraint chk_shop_reschedule_window check (reschedule_window_hours between 0 and 72);
  end if;
  if not exists (select 1 from pg_constraint where conname = 'chk_shop_default_language') then
    alter table public.shop_settings
      add constraint chk_shop_default_language check (default_language in ('en', 'mr', 'hi'));
  end if;
exception when duplicate_object then null;
end $$;

insert into public.shop_settings (id, address)
values (1, 'Hutatma Chowk, Daund, Pune - 413801')
on conflict (id) do update
set address = case
  when public.shop_settings.address = 'Daund, Pune, Maharashtra, Pin - 413801'
    then 'Hutatma Chowk, Daund, Pune - 413801'
  else public.shop_settings.address
end;

-- 4. WORKING HOURS (0 = Sunday, 1 = Monday ... 6 = Saturday)
create table if not exists public.working_hours (
  day_of_week integer primary key check (day_of_week between 0 and 6),
  day_name text not null,
  is_open boolean not null default true,
  open_time time not null default '09:00',
  close_time time not null default '21:00'
);

insert into public.working_hours (day_of_week, day_name, is_open, open_time, close_time) values
  (0, 'Sunday',    true, '09:00', '21:00'),
  (1, 'Monday',    true, '09:00', '21:00'),
  (2, 'Tuesday',   true, '09:00', '21:00'),
  (3, 'Wednesday', true, '09:00', '21:00'),
  (4, 'Thursday',  true, '09:00', '21:00'),
  (5, 'Friday',    true, '09:00', '21:00'),
  (6, 'Saturday',  true, '09:00', '21:30')
on conflict (day_of_week) do nothing;

-- 5. HOLIDAYS & BLOCKED TIME
create table if not exists public.holidays_blocked_slots (
  id uuid primary key default gen_random_uuid(),
  block_date date not null,
  is_full_day boolean not null default true,
  start_time time,
  end_time time,
  reason text not null default 'Shop Closed',
  created_at timestamptz not null default now(),
  constraint chk_blocked_times check (
    is_full_day = true or (start_time is not null and end_time is not null and end_time > start_time)
  )
);

-- 6. SERVICES (editable by admin)
create table if not exists public.services (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  category text not null check (category in ('Hair cut', 'Beard', 'Massage', 'Hair spa', 'Face Mask', 'Hair Color', 'Facial', 'Cleanup')),
  description text not null default '',
  duration_minutes integer not null check (duration_minutes >= 10 and duration_minutes <= 240),
  price_inr integer not null check (price_inr >= 0),
  image_key text not null default 'haircut',
  photo_url text,
  is_popular boolean not null default false,
  is_active boolean not null default true,
  sort_order integer not null default 0,
  created_at timestamptz not null default now()
);

alter table public.services add column if not exists photo_url text;
alter table public.services drop constraint if exists services_category_check;
alter table public.services
  add constraint services_category_check
  check (category in ('Hair cut', 'Beard', 'Massage', 'Hair spa', 'Face Mask', 'Hair Color', 'Facial', 'Cleanup'));

-- 7. OFFERS (editable by admin)
create table if not exists public.offers (
  id uuid primary key default gen_random_uuid(),
  code text not null default 'ATUL',
  title text not null,
  subtitle text not null default '',
  discount_percent integer not null check (discount_percent between 1 and 80),
  valid_from date not null,
  valid_to date not null,
  service_id uuid references public.services(id) on delete set null,
  is_active boolean not null default true,
  created_at timestamptz not null default now(),
  constraint chk_offer_dates check (valid_to >= valid_from)
);
alter table public.offers add column if not exists code text not null default 'ATUL';

-- 8. BOOKINGS (with database-level anti-overlap exclusion constraint!)
create table if not exists public.bookings (
  id uuid primary key default gen_random_uuid(),
  booking_code text not null unique,
  customer_id uuid references public.profiles(id) on delete set null,
  walk_in_name text,
  walk_in_mobile text,
  service_id uuid references public.services(id) on delete set null,
  service_name_snapshot text not null,
  price_inr_snapshot integer not null check (price_inr_snapshot >= 0),
  duration_minutes_snapshot integer not null check (duration_minutes_snapshot > 0),
  offer_id uuid references public.offers(id) on delete set null,
  discount_inr_snapshot integer not null default 0 check (discount_inr_snapshot >= 0),
  final_price_inr integer not null check (final_price_inr >= 0),
  booking_date date not null,
  start_time time not null,
  end_time time not null,
  slot_range tstzrange not null,
  status text not null default 'pending' check (
    status in ('pending', 'confirmed', 'completed', 'rejected', 'cancelled', 'no_show')
  ),
  payment_method text not null check (payment_method in ('cash', 'upi')),
  payment_status text not null default 'unpaid' check (
    payment_status in ('unpaid', 'verification_pending', 'paid', 'refunded')
  ),
  utr_reference text,
  rejection_reason text,
  customer_note text,
  requested_reschedule_date date,
  requested_reschedule_time time,
  is_walk_in boolean not null default false,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now(),
  constraint chk_booking_time_order check (end_time > start_time)
);

do $$
begin
  if not exists (
    select 1 from pg_constraint where conname = 'no_overlapping_active_bookings'
  ) then
    alter table public.bookings
      add constraint no_overlapping_active_bookings
      exclude using gist (slot_range with &&)
      where (status in ('pending', 'confirmed'));
  end if;
end $$;

create index if not exists idx_bookings_date on public.bookings(booking_date);
create index if not exists idx_bookings_customer on public.bookings(customer_id);
create index if not exists idx_bookings_status on public.bookings(status);

-- 9. SAFE PUBLIC SLOT BOARD TABLE (ONLY date, time, status, first_name!)
create table if not exists public.slot_board (
  id uuid primary key default gen_random_uuid(),
  booking_id uuid not null unique references public.bookings(id) on delete cascade,
  booking_date date not null,
  start_time time not null,
  end_time time not null,
  status text not null check (status in ('pending', 'booked')),
  first_name text not null,
  updated_at timestamptz not null default now()
);
create index if not exists idx_slot_board_date on public.slot_board(booking_date);

-- 10. PAYMENTS LEDGER
create table if not exists public.payments (
  id uuid primary key default gen_random_uuid(),
  booking_id uuid not null unique references public.bookings(id) on delete cascade,
  customer_id uuid references public.profiles(id) on delete set null,
  customer_name text not null,
  amount_inr integer not null check (amount_inr >= 0),
  method text not null check (method in ('cash', 'upi')),
  status text not null default 'unpaid' check (
    status in ('unpaid', 'verification_pending', 'paid', 'refunded')
  ),
  utr_reference text,
  verified_by uuid references public.profiles(id) on delete set null,
  verified_at timestamptz,
  created_at timestamptz not null default now()
);

-- 11. NOTIFICATIONS
create table if not exists public.notifications (
  id uuid primary key default gen_random_uuid(),
  recipient_id uuid references public.profiles(id) on delete cascade,
  recipient_role text check (recipient_role in ('customer', 'admin')),
  booking_id uuid references public.bookings(id) on delete cascade,
  title text not null,
  message text not null,
  type text not null default 'booking',
  is_read boolean not null default false,
  created_at timestamptz not null default now()
);
create index if not exists idx_notifications_recipient on public.notifications(recipient_id, created_at desc);

-- 12. PUSH TOKENS
create table if not exists public.push_tokens (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  platform text not null check (platform in ('android', 'ios', 'web')),
  token_or_subscription text not null,
  created_at timestamptz not null default now(),
  unique (user_id, token_or_subscription)
);

-- 13. AUTH RATE LIMITS (server-only tracking for OTP, customer login, admin 5-attempt lock)
create table if not exists public.auth_rate_limits (
  id uuid primary key default gen_random_uuid(),
  identifier text not null,
  action_type text not null check (action_type in ('login', 'admin_login', 'otp', 'pin')),
  attempts_count integer not null default 0,
  window_started_at timestamptz not null default now(),
  locked_until timestamptz,
  updated_at timestamptz not null default now(),
  unique (identifier, action_type)
);

-- 14. ADMIN AUDIT LOGS (immutable security trail of every admin action)
create table if not exists public.admin_audit_logs (
  id uuid primary key default gen_random_uuid(),
  admin_id uuid references public.profiles(id) on delete set null,
  admin_name text not null default 'Admin',
  action text not null,
  target_table text not null,
  target_id text,
  details jsonb not null default '{}'::jsonb,
  created_at timestamptz not null default now()
);
create index if not exists idx_admin_audit_created on public.admin_audit_logs(created_at desc);

-- =============================================================================
-- HELPER FUNCTIONS & TRIGGERS
-- =============================================================================

create or replace function public.is_admin()
returns boolean
language sql
stable
security definer
set search_path = public
as $$
  select exists (
    select 1 from public.profiles
    where id = auth.uid()
      and role = 'admin'
      and is_blocked = false
  );
$$;

create or replace function public.extract_first_name(p_full_name text)
returns text
language sql
immutable
as $$
  select coalesce(nullif(split_part(trim(p_full_name), ' ', 1), ''), 'Guest');
$$;

create or replace function public.log_admin_action(
  p_action text,
  p_target_table text,
  p_target_id text default null,
  p_details jsonb default '{}'::jsonb
)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_name text;
begin
  select full_name into v_name from public.profiles where id = v_uid;
  insert into public.admin_audit_logs (admin_id, admin_name, action, target_table, target_id, details)
  values (v_uid, coalesce(v_name, 'Admin'), p_action, p_target_table, p_target_id, coalesce(p_details, '{}'::jsonb));
end;
$$;

create or replace function public.touch_updated_at()
returns trigger language plpgsql as $$
begin
  new.updated_at := now();
  return new;
end;
$$;

drop trigger if exists trg_profiles_touch on public.profiles;
create trigger trg_profiles_touch before update on public.profiles
  for each row execute function public.touch_updated_at();

drop trigger if exists trg_bookings_touch on public.bookings;
create trigger trg_bookings_touch before update on public.bookings
  for each row execute function public.touch_updated_at();

create or replace function public.compute_booking_slot_range()
returns trigger language plpgsql as $$
begin
  new.slot_range := tstzrange(
    ((new.booking_date + new.start_time) at time zone 'Asia/Kolkata'),
    ((new.booking_date + new.end_time)   at time zone 'Asia/Kolkata'),
    '[)'
  );
  return new;
end;
$$;

drop trigger if exists trg_bookings_range on public.bookings;
create trigger trg_bookings_range before insert or update of booking_date, start_time, end_time on public.bookings
  for each row execute function public.compute_booking_slot_range();

-- Auto-create profile with STRICT 'customer' role on signup
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_name text;
  v_mobile text;
  v_phone_verified boolean;
  v_firebase_uid text;
  v_optional_email text;
begin
  v_name := coalesce(nullif(trim(new.raw_user_meta_data->>'full_name'), ''), split_part(coalesce(new.email, 'Guest'), '@', 1));
  v_mobile := coalesce(nullif(trim(new.raw_user_meta_data->>'mobile'), ''), '9000000000');
  if v_mobile !~ '^[6-9][0-9]{9}$' then
    v_mobile := '9000000000';
  end if;

  -- Ensure mobile uniqueness if a unique constraint/index still exists on profiles
  while exists (select 1 from public.profiles where mobile = v_mobile and id <> new.id) loop
    v_mobile := '9' || lpad(floor(random() * 900000000 + 100000000)::text, 9, '0');
  end loop;

  v_phone_verified := true; -- OTP removed: email/mobile/password signup is immediately active
  v_firebase_uid := nullif(trim(coalesce(new.raw_user_meta_data->>'firebase_uid', '')), '');
  v_optional_email := coalesce(nullif(trim(new.raw_user_meta_data->>'optional_email'), ''), '');
  if v_optional_email = '' and coalesce(new.email, '') not like '%@atulsalon.com' then
    v_optional_email := coalesce(new.email, '');
  end if;

  insert into public.profiles (
    id, full_name, first_name, mobile, email, auth_email, phone_verified, firebase_uid, role
  )
  values (
    new.id,
    v_name,
    public.extract_first_name(v_name),
    v_mobile,
    v_optional_email,
    coalesce(new.email, ''),
    v_phone_verified,
    v_firebase_uid,
    'customer'
  )
  on conflict (id) do update set
    phone_verified = true,
    firebase_uid = coalesce(public.profiles.firebase_uid, excluded.firebase_uid),
    auth_email = case when public.profiles.auth_email = '' then excluded.auth_email else public.profiles.auth_email end;

  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- Prevent client-side escalation of role, phone_verified, is_blocked, username, auth_email, or id
create or replace function public.prevent_role_escalation()
returns trigger
language plpgsql
as $$
declare
  v_jwt_role text := current_setting('request.jwt.claim.role', true);
  v_is_privileged boolean := (v_jwt_role = 'service_role') or (current_user = 'postgres');
begin
  if not v_is_privileged then
    if new.id is distinct from old.id then
      raise exception 'Account ID cannot be changed.';
    end if;
    if new.role is distinct from old.role then
      raise exception 'Role cannot be changed by client requests.';
    end if;
    if new.phone_verified is distinct from old.phone_verified then
      raise exception 'Phone verification cannot be changed manually.';
    end if;
    if (new.is_blocked is distinct from old.is_blocked or new.blocked_reason is distinct from old.blocked_reason)
       and not public.is_admin() then
      raise exception 'Only admins can block or unblock accounts.';
    end if;
    if new.firebase_uid is distinct from old.firebase_uid then
      raise exception 'Firebase link cannot be changed manually.';
    end if;
    if new.username is distinct from old.username and not public.is_admin() then
      raise exception 'Username cannot be changed by customers.';
    end if;
    if new.auth_email is distinct from old.auth_email then
      raise exception 'Authentication email is managed automatically.';
    end if;
    if new.created_at is distinct from old.created_at then
      raise exception 'Account creation date cannot be changed.';
    end if;
  end if;
  new.first_name := public.extract_first_name(new.full_name);
  return new;
end;
$$;

drop trigger if exists trg_prevent_role_escalation on public.profiles;
create trigger trg_prevent_role_escalation
  before update on public.profiles
  for each row execute function public.prevent_role_escalation();

-- Automatically audit admin edits on catalog/settings tables
create or replace function public.audit_admin_table_change()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_row_id text;
begin
  if auth.uid() is null then
    return coalesce(new, old);
  end if;
  v_row_id := case
    when tg_table_name = 'shop_settings' then '1'
    when tg_table_name = 'working_hours' then coalesce((to_jsonb(coalesce(new, old))->>'day_of_week'), '')
    else coalesce((to_jsonb(coalesce(new, old))->>'id'), '')
  end;
  perform public.log_admin_action(
    lower(tg_op) || '_' || tg_table_name,
    tg_table_name,
    v_row_id,
    jsonb_build_object('op', tg_op)
  );
  return coalesce(new, old);
end;
$$;

drop trigger if exists trg_audit_services on public.services;
create trigger trg_audit_services after insert or update or delete on public.services
  for each row execute function public.audit_admin_table_change();

drop trigger if exists trg_audit_offers on public.offers;
create trigger trg_audit_offers after insert or update or delete on public.offers
  for each row execute function public.audit_admin_table_change();

drop trigger if exists trg_audit_shop_settings on public.shop_settings;
create trigger trg_audit_shop_settings after update on public.shop_settings
  for each row execute function public.audit_admin_table_change();

drop trigger if exists trg_audit_working_hours on public.working_hours;
create trigger trg_audit_working_hours after update on public.working_hours
  for each row execute function public.audit_admin_table_change();

drop trigger if exists trg_audit_holidays on public.holidays_blocked_slots;
create trigger trg_audit_holidays after insert or delete on public.holidays_blocked_slots
  for each row execute function public.audit_admin_table_change();

-- Automatically sync public SAFE slot_board table
create or replace function public.sync_slot_board()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_first_name text;
begin
  if (tg_op = 'DELETE') then
    delete from public.slot_board where booking_id = old.id;
    return old;
  end if;

  if new.status in ('pending', 'confirmed') then
    if new.is_walk_in then
      v_first_name := public.extract_first_name(coalesce(new.walk_in_name, 'Guest'));
    else
      select first_name into v_first_name from public.profiles where id = new.customer_id;
      v_first_name := coalesce(v_first_name, 'Guest');
    end if;

    insert into public.slot_board (booking_id, booking_date, start_time, end_time, status, first_name, updated_at)
    values (
      new.id,
      new.booking_date,
      new.start_time,
      new.end_time,
      case when new.status = 'confirmed' then 'booked' else 'pending' end,
      v_first_name,
      now()
    )
    on conflict (booking_id) do update set
      booking_date = excluded.booking_date,
      start_time   = excluded.start_time,
      end_time     = excluded.end_time,
      status       = excluded.status,
      first_name   = excluded.first_name,
      updated_at   = now();
  else
    delete from public.slot_board where booking_id = new.id;
  end if;

  return new;
end;
$$;

drop trigger if exists trg_sync_slot_board on public.bookings;
create trigger trg_sync_slot_board
  after insert or update or delete on public.bookings
  for each row execute function public.sync_slot_board();

create or replace function public.notify_admins(p_booking_id uuid, p_title text, p_message text, p_type text default 'booking')
returns void
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.notifications (recipient_id, recipient_role, booking_id, title, message, type)
  select id, 'admin', p_booking_id, p_title, p_message, p_type
  from public.profiles
  where role = 'admin' and is_blocked = false;
end;
$$;

-- =============================================================================
-- SERVER-SIDE SECURE RPCs
-- =============================================================================

-- 0. Check & record auth/OTP rate limit attempts (5 wrong attempts locks admin for 30m)
create or replace function public.check_auth_lock_status(p_identifier text, p_action text)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_id text := lower(trim(coalesce(p_identifier, '')));
  v_row public.auth_rate_limits;
  v_max integer := case
    when p_action = 'admin_login' then 5
    when p_action = 'otp' then 5
    else 6
  end;
begin
  if v_id = '' then
    return jsonb_build_object('is_locked', false, 'remaining_attempts', v_max, 'locked_until', null);
  end if;

  select * into v_row from public.auth_rate_limits
  where identifier = v_id and action_type = p_action;

  if not found then
    return jsonb_build_object('is_locked', false, 'remaining_attempts', v_max, 'locked_until', null);
  end if;

  if v_row.locked_until is not null and v_row.locked_until > now() then
    return jsonb_build_object(
      'is_locked', true,
      'remaining_attempts', 0,
      'locked_until', v_row.locked_until
    );
  end if;

  if v_row.window_started_at < now() - interval '30 minutes' then
    return jsonb_build_object('is_locked', false, 'remaining_attempts', v_max, 'locked_until', null);
  end if;

  return jsonb_build_object(
    'is_locked', false,
    'remaining_attempts', greatest(0, v_max - v_row.attempts_count),
    'locked_until', null
  );
end;
$$;
grant execute on function public.check_auth_lock_status(text, text) to anon, authenticated;

create or replace function public.record_auth_attempt(p_identifier text, p_action text, p_success boolean)
returns jsonb
language plpgsql
security definer
set search_path = public
as $$
declare
  v_id text := lower(trim(coalesce(p_identifier, '')));
  v_row public.auth_rate_limits;
  v_max integer := case
    when p_action = 'admin_login' then 5
    when p_action = 'otp' then 5
    else 6
  end;
  v_lock_mins integer := case
    when p_action = 'admin_login' then 30
    when p_action = 'otp' then 30
    else 15
  end;
  v_attempts integer;
  v_locked timestamptz;
begin
  if v_id = '' or p_action not in ('login', 'admin_login', 'otp', 'pin') then
    return jsonb_build_object('is_locked', false, 'remaining_attempts', v_max);
  end if;

  if p_success then
    delete from public.auth_rate_limits where identifier = v_id and action_type = p_action;
    return jsonb_build_object('is_locked', false, 'remaining_attempts', v_max, 'locked_until', null);
  end if;

  select * into v_row from public.auth_rate_limits
  where identifier = v_id and action_type = p_action;

  if not found or v_row.window_started_at < now() - interval '30 minutes'
     or (v_row.locked_until is not null and v_row.locked_until <= now()) then
    v_attempts := 1;
    v_locked := null;
    insert into public.auth_rate_limits (identifier, action_type, attempts_count, window_started_at, locked_until, updated_at)
    values (v_id, p_action, v_attempts, now(), null, now())
    on conflict (identifier, action_type) do update set
      attempts_count = excluded.attempts_count,
      window_started_at = now(),
      locked_until = null,
      updated_at = now();
  else
    v_attempts := v_row.attempts_count + 1;
    if v_attempts >= v_max then
      v_locked := now() + make_interval(mins => v_lock_mins);
    else
      v_locked := null;
    end if;
    update public.auth_rate_limits set
      attempts_count = v_attempts,
      locked_until = v_locked,
      updated_at = now()
    where id = v_row.id;
  end if;

  return jsonb_build_object(
    'is_locked', v_locked is not null,
    'remaining_attempts', greatest(0, v_max - v_attempts),
    'locked_until', v_locked
  );
end;
$$;
grant execute on function public.record_auth_attempt(text, text, boolean) to anon, authenticated;

-- Helper: Collision-safe unique booking code using built-in CSPRNG gen_random_uuid()
-- Eliminates dependency on pgcrypto schema resolution while preserving strong uniqueness.
create or replace function public.generate_booking_code(p_prefix text default 'AT')
returns text
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_clean_prefix text := upper(coalesce(nullif(trim(p_prefix), ''), 'AT'));
  v_code text;
  v_tries integer := 0;
begin
  loop
    v_tries := v_tries + 1;
    v_code := v_clean_prefix || '-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 6));
    if not exists (select 1 from public.bookings where booking_code = v_code) then
      return v_code;
    end if;
    if v_tries >= 10 then
      return v_clean_prefix || '-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 10));
    end if;
  end loop;
end;
$$;
grant execute on function public.generate_booking_code(text) to authenticated, service_role;

-- Helper: Salon-wide Lunch & Rest Break validation (default 2:00 PM – 5:00 PM)
create or replace function public.is_in_lunch_break(p_start time, p_end time)
returns boolean
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_enabled boolean := true;
  v_lunch_start time := '14:00'::time;
  v_lunch_end time := '17:00'::time;
begin
  select
    coalesce(lunch_break_enabled, true),
    coalesce(lunch_break_start, '14:00'::time),
    coalesce(lunch_break_end, '17:00'::time)
  into v_enabled, v_lunch_start, v_lunch_end
  from public.shop_settings
  where id = 1;

  if not coalesce(v_enabled, true) then
    return false;
  end if;

  return p_start < v_lunch_end and p_end > v_lunch_start;
end;
$$;
grant execute on function public.is_in_lunch_break(time, time) to anon, authenticated, service_role;

create or replace function public.lunch_break_error_message()
returns text
language plpgsql
stable
security definer
set search_path = public
as $$
declare
  v_lunch_start time := '14:00'::time;
  v_lunch_end time := '17:00'::time;
begin
  select
    coalesce(lunch_break_start, '14:00'::time),
    coalesce(lunch_break_end, '17:00'::time)
  into v_lunch_start, v_lunch_end
  from public.shop_settings
  where id = 1;

  return 'Atul Salon is closed for lunch and rest between '
    || trim(leading '0' from to_char(v_lunch_start, 'HH12:MI AM'))
    || ' and '
    || trim(leading '0' from to_char(v_lunch_end, 'HH12:MI AM'))
    || '. Please select another appointment time.';
end;
$$;
grant execute on function public.lunch_break_error_message() to anon, authenticated, service_role;

-- Database-level trigger preventing ANY new booking or reschedule into the lunch break
-- Existing overlapping bookings are preserved and can still be completed/cancelled/rejected.
create or replace function public.enforce_booking_lunch_break()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if new.status in ('pending', 'confirmed') then
    if tg_op = 'INSERT'
       or new.booking_date is distinct from old.booking_date
       or new.start_time is distinct from old.start_time
       or new.end_time is distinct from old.end_time then
      if public.is_in_lunch_break(new.start_time, new.end_time) then
        raise exception '%', public.lunch_break_error_message();
      end if;
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists trg_enforce_lunch_break on public.bookings;
create trigger trg_enforce_lunch_break
  before insert or update of booking_date, start_time, end_time, status on public.bookings
  for each row execute function public.enforce_booking_lunch_break();

-- Read-only admin audit RPC reporting any existing active bookings overlapping the lunch break
create or replace function public.admin_find_lunch_overlap_bookings()
returns setof public.bookings
language plpgsql
stable
security definer
set search_path = public
as $$
begin
  if not public.is_admin() then
    raise exception 'Admin access required.';
  end if;
  return query
  select b.*
  from public.bookings b
  where b.status in ('pending', 'confirmed')
    and public.is_in_lunch_break(b.start_time, b.end_time)
  order by b.booking_date asc, b.start_time asc;
end;
$$;
grant execute on function public.admin_find_lunch_overlap_bookings() to authenticated, service_role;

-- 1. Create booking securely (enforces blocked status, lunch break, max 2 pending bookings, atomic overlap exclusion!)
create or replace function public.create_booking_secure(
  p_service_id uuid,
  p_booking_date date,
  p_start_time time,
  p_payment_method text,
  p_utr_reference text default null,
  p_customer_note text default null,
  p_offer_id uuid default null
)
returns public.bookings
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_uid uuid := auth.uid();
  v_profile public.profiles;
  v_service public.services;
  v_offer public.offers;
  v_hours public.working_hours;
  v_end_time time;
  v_start_ts timestamptz;
  v_dow integer;
  v_discount integer := 0;
  v_final_price integer;
  v_payment_status text;
  v_clean_utr text;
  v_code text;
  v_pending_count integer;
  v_booking public.bookings;
begin
  if v_uid is null then
    raise exception 'Please sign in to book an appointment.';
  end if;

  select * into v_profile from public.profiles where id = v_uid;
  if not found then
    raise exception 'User profile not found.';
  end if;

  if v_profile.is_blocked then
    raise exception 'Your account is restricted. Contact Atul Salon.';
  end if;

  if p_payment_method not in ('cash', 'upi') then
    raise exception 'Invalid payment method.';
  end if;

  select * into v_service from public.services where id = p_service_id and is_active = true;
  if not found then
    raise exception 'Selected service is unavailable.';
  end if;

  v_end_time := p_start_time + make_interval(mins => v_service.duration_minutes);
  v_start_ts := ((p_booking_date + p_start_time) at time zone 'Asia/Kolkata');

  if v_start_ts <= now() then
    raise exception 'Cannot book a past time slot.';
  end if;

  v_dow := extract(dow from p_booking_date)::integer;
  select * into v_hours from public.working_hours where day_of_week = v_dow;
  if not found or v_hours.is_open = false then
    raise exception 'Atul Salon is closed on the selected day.';
  end if;

  if p_start_time < v_hours.open_time or v_end_time > v_hours.close_time then
    raise exception 'Selected slot is outside working hours.';
  end if;

  if public.is_in_lunch_break(p_start_time, v_end_time) then
    raise exception '%', public.lunch_break_error_message();
  end if;

  if exists (
    select 1 from public.holidays_blocked_slots h
    where h.block_date = p_booking_date
      and (
        h.is_full_day = true
        or (p_start_time < h.end_time and v_end_time > h.start_time)
      )
  ) then
    raise exception 'Selected time slot is blocked or a holiday.';
  end if;

  if p_offer_id is not null then
    select * into v_offer from public.offers
    where id = p_offer_id
      and is_active = true
      and p_booking_date between valid_from and valid_to
      and (service_id is null or service_id = v_service.id);
    if found then
      v_discount := floor((v_service.price_inr * v_offer.discount_percent) / 100.0)::integer;
    end if;
  end if;

  v_final_price := greatest(0, v_service.price_inr - v_discount);

  v_clean_utr := nullif(trim(coalesce(p_utr_reference, '')), '');
  if p_payment_method = 'upi' then
    if v_clean_utr is null or char_length(v_clean_utr) < 6 then
      raise exception 'Please enter a valid UPI UTR / transaction reference (at least 6 characters).';
    end if;
    v_payment_status := 'verification_pending';
  else
    v_payment_status := 'unpaid';
    v_clean_utr := null;
  end if;

  -- Atomic insert with unique booking_code retry and overlap exclusion handling
  for v_try in 1..3 loop
    v_code := public.generate_booking_code('AT');
    begin
      insert into public.bookings (
        booking_code, customer_id, service_id, service_name_snapshot,
        price_inr_snapshot, duration_minutes_snapshot, offer_id,
        discount_inr_snapshot, final_price_inr,
        booking_date, start_time, end_time,
        status, payment_method, payment_status, utr_reference, customer_note, is_walk_in
      ) values (
        v_code, v_uid, v_service.id, v_service.name,
        v_service.price_inr, v_service.duration_minutes, v_offer.id,
        v_discount, v_final_price,
        p_booking_date, p_start_time, v_end_time,
        'pending', p_payment_method, v_payment_status, v_clean_utr, nullif(trim(coalesce(p_customer_note, '')), ''), false
      )
      returning * into v_booking;
      exit;
    exception
      when exclusion_violation then
        raise exception 'This appointment slot has already been booked. Please pick another available slot.';
      when unique_violation then
        if v_try >= 3 then
          raise exception 'Unable to generate a unique booking reference. Please try again.';
        end if;
    end;
  end loop;

  insert into public.payments (
    booking_id, customer_id, customer_name, amount_inr, method, status, utr_reference
  ) values (
    v_booking.id, v_uid, v_profile.full_name, v_final_price, p_payment_method, v_payment_status, v_clean_utr
  );

  perform public.notify_admins(
    v_booking.id,
    'New Booking Request',
    v_profile.first_name || ' requested ' || v_service.name || ' on ' || to_char(p_booking_date, 'DD Mon') || ' at ' || to_char(p_start_time, 'HH12:MI AM') || ' (₹' || v_final_price || ').',
    'new_booking'
  );

  return v_booking;
end;
$$;

-- 2. Admin: Create walk-in booking (with audit log)
create or replace function public.create_walk_in_booking(
  p_customer_name text,
  p_customer_mobile text,
  p_service_id uuid,
  p_booking_date date,
  p_start_time time,
  p_payment_method text default 'cash',
  p_mark_paid boolean default false
)
returns public.bookings
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_service public.services;
  v_end_time time;
  v_code text;
  v_booking public.bookings;
  v_pay_status text := case when p_mark_paid then 'paid' else 'unpaid' end;
begin
  if not public.is_admin() then
    raise exception 'Admin access required.';
  end if;

  if char_length(trim(coalesce(p_customer_name, ''))) < 2 then
    raise exception 'Please enter walk-in customer name.';
  end if;

  select * into v_service from public.services where id = p_service_id;
  if not found then
    raise exception 'Service not found.';
  end if;

  v_end_time := p_start_time + make_interval(mins => v_service.duration_minutes);
  if public.is_in_lunch_break(p_start_time, v_end_time) then
    raise exception '%', public.lunch_break_error_message();
  end if;
  for v_try in 1..3 loop
    v_code := public.generate_booking_code('WK');
    begin
      insert into public.bookings (
        booking_code, walk_in_name, walk_in_mobile, service_id, service_name_snapshot,
        price_inr_snapshot, duration_minutes_snapshot, discount_inr_snapshot, final_price_inr,
        booking_date, start_time, end_time,
        status, payment_method, payment_status, is_walk_in
      ) values (
        v_code, trim(p_customer_name), trim(coalesce(p_customer_mobile, '')), v_service.id, v_service.name,
        v_service.price_inr, v_service.duration_minutes, 0, v_service.price_inr,
        p_booking_date, p_start_time, v_end_time,
        'confirmed', case when p_payment_method in ('cash','upi') then p_payment_method else 'cash' end,
        v_pay_status, true
      )
      returning * into v_booking;
      exit;
    exception
      when exclusion_violation then
        raise exception 'This appointment slot has already been booked.';
      when unique_violation then
        if v_try >= 3 then
          raise exception 'Unable to generate a unique booking reference. Please try again.';
        end if;
    end;
  end loop;

  insert into public.payments (
    booking_id, customer_id, customer_name, amount_inr, method, status,
    verified_by, verified_at
  ) values (
    v_booking.id, null, trim(p_customer_name), v_service.price_inr, v_booking.payment_method, v_pay_status,
    case when p_mark_paid then auth.uid() else null end,
    case when p_mark_paid then now() else null end
  );

  perform public.log_admin_action('create_walk_in', 'bookings', v_booking.id::text, jsonb_build_object('code', v_code, 'service', v_service.name));

  return v_booking;
end;
$$;

-- 3. Admin: Accept, Reject, Reschedule, Complete, or No-Show (with audit log)
create or replace function public.admin_update_booking_status(
  p_booking_id uuid,
  p_new_status text,
  p_reason text default null,
  p_new_date date default null,
  p_new_start_time time default null
)
returns public.bookings
language plpgsql
security definer
set search_path = public
as $$
declare
  v_booking public.bookings;
  v_end_time time;
  v_title text;
  v_msg text;
begin
  if not public.is_admin() then
    raise exception 'Admin access required.';
  end if;

  if p_new_status not in ('confirmed', 'rejected', 'completed', 'no_show', 'cancelled', 'reschedule') then
    raise exception 'Invalid status action.';
  end if;

  select * into v_booking from public.bookings where id = p_booking_id;
  if not found then
    raise exception 'Booking not found.';
  end if;

  if p_new_status = 'rejected' and char_length(trim(coalesce(p_reason, ''))) < 3 then
    raise exception 'Please provide a rejection reason.';
  end if;

  if p_new_status = 'reschedule' then
    if p_new_date is null or p_new_start_time is null then
      raise exception 'New date and time are required to reschedule.';
    end if;
    v_end_time := p_new_start_time + make_interval(mins => v_booking.duration_minutes_snapshot);
    if public.is_in_lunch_break(p_new_start_time, v_end_time) then
      raise exception '%', public.lunch_break_error_message();
    end if;
    begin
      update public.bookings set
        booking_date = p_new_date,
        start_time = p_new_start_time,
        end_time = v_end_time,
        status = 'confirmed',
        requested_reschedule_date = null,
        requested_reschedule_time = null
      where id = p_booking_id
      returning * into v_booking;
    exception when exclusion_violation then
      raise exception 'The new slot overlaps another booking.';
    end;
    v_title := 'Booking Rescheduled';
    v_msg := 'Your ' || v_booking.service_name_snapshot || ' is now on ' || to_char(p_new_date, 'DD Mon') || ' at ' || to_char(p_new_start_time, 'HH12:MI AM') || '.';
  else
    update public.bookings set
      status = p_new_status,
      rejection_reason = case when p_new_status = 'rejected' then trim(p_reason) else rejection_reason end
    where id = p_booking_id
    returning * into v_booking;

    v_title := case p_new_status
      when 'confirmed' then 'Booking Accepted'
      when 'rejected'  then 'Booking Rejected'
      when 'completed' then 'Visit Completed'
      when 'no_show'   then 'Marked No-Show'
      else 'Booking Cancelled'
    end;
    v_msg := case p_new_status
      when 'confirmed' then 'Atul Salon accepted your ' || v_booking.service_name_snapshot || ' on ' || to_char(v_booking.booking_date, 'DD Mon') || ' at ' || to_char(v_booking.start_time, 'HH12:MI AM') || '.'
      when 'rejected'  then 'Reason: ' || trim(p_reason)
      when 'completed' then 'Thank you for visiting Atul Salon!'
      when 'no_show'   then 'You were marked as no-show for ' || v_booking.service_name_snapshot || '.'
      else 'Your booking ' || v_booking.booking_code || ' was cancelled.'
    end;
  end if;

  if v_booking.customer_id is not null then
    insert into public.notifications (recipient_id, recipient_role, booking_id, title, message, type)
    values (v_booking.customer_id, 'customer', v_booking.id, v_title, v_msg, 'status_update');
  end if;

  perform public.log_admin_action(
    'booking_' || p_new_status,
    'bookings',
    v_booking.id::text,
    jsonb_build_object('code', v_booking.booking_code, 'reason', coalesce(p_reason, ''))
  );

  return v_booking;
end;
$$;

-- 4. Admin: Confirm UPI or Cash payment (with audit log)
create or replace function public.admin_verify_payment(
  p_booking_id uuid,
  p_status text
)
returns public.payments
language plpgsql
security definer
set search_path = public
as $$
declare
  v_payment public.payments;
begin
  if not public.is_admin() then
    raise exception 'Admin access required.';
  end if;

  if p_status not in ('paid', 'unpaid', 'refunded') then
    raise exception 'Invalid payment status.';
  end if;

  update public.bookings set payment_status = p_status where id = p_booking_id;

  update public.payments set
    status = p_status,
    verified_by = case when p_status = 'paid' then auth.uid() else null end,
    verified_at = case when p_status = 'paid' then now() else null end
  where booking_id = p_booking_id
  returning * into v_payment;

  if not found then
    raise exception 'Payment record not found.';
  end if;

  if p_status = 'paid' and v_payment.customer_id is not null then
    insert into public.notifications (recipient_id, recipient_role, booking_id, title, message, type)
    values (v_payment.customer_id, 'customer', p_booking_id, 'Payment Confirmed', 'Your payment of ₹' || v_payment.amount_inr || ' has been verified by Atul Salon.', 'payment');
  end if;

  perform public.log_admin_action(
    'verify_payment_' || p_status,
    'payments',
    v_payment.id::text,
    jsonb_build_object('booking_id', p_booking_id, 'amount_inr', v_payment.amount_inr)
  );

  return v_payment;
end;
$$;

-- 5. Admin: Block or Unblock abusive customer (with audit log)
create or replace function public.admin_toggle_user_block(
  p_user_id uuid,
  p_blocked boolean,
  p_reason text default null
)
returns public.profiles
language plpgsql
security definer
set search_path = public
as $$
declare
  v_target public.profiles;
begin
  if not public.is_admin() then
    raise exception 'Admin access required.';
  end if;

  select * into v_target from public.profiles where id = p_user_id;
  if not found then
    raise exception 'Customer not found.';
  end if;

  if v_target.role = 'admin' then
    raise exception 'Admin accounts cannot be blocked here.';
  end if;

  update public.profiles set
    is_blocked = p_blocked,
    blocked_reason = case when p_blocked then nullif(trim(coalesce(p_reason, 'Blocked by admin')), '') else null end
  where id = p_user_id
  returning * into v_target;

  perform public.log_admin_action(
    case when p_blocked then 'block_user' else 'unblock_user' end,
    'profiles',
    p_user_id::text,
    jsonb_build_object('mobile', v_target.mobile, 'reason', coalesce(p_reason, ''))
  );

  return v_target;
end;
$$;
grant execute on function public.admin_toggle_user_block(uuid, boolean, text) to authenticated;

-- 6. Customer: Cancel own booking
create or replace function public.customer_cancel_booking(p_booking_id uuid)
returns public.bookings
language plpgsql
security definer
set search_path = public
as $$
declare
  v_booking public.bookings;
  v_window integer;
  v_start_ts timestamptz;
begin
  select * into v_booking from public.bookings
  where id = p_booking_id and customer_id = auth.uid();
  if not found then
    raise exception 'Booking not found.';
  end if;

  if v_booking.status not in ('pending', 'confirmed') then
    raise exception 'This booking can no longer be cancelled.';
  end if;

  select cancellation_window_hours into v_window from public.shop_settings where id = 1;
  v_start_ts := ((v_booking.booking_date + v_booking.start_time) at time zone 'Asia/Kolkata');

  if v_booking.status = 'confirmed' and (v_start_ts - now()) < make_interval(hours => coalesce(v_window, 2)) then
    raise exception 'Confirmed bookings must be cancelled at least % hours in advance.', coalesce(v_window, 2);
  end if;

  update public.bookings set status = 'cancelled' where id = p_booking_id returning * into v_booking;

  perform public.notify_admins(
    v_booking.id,
    'Booking Cancelled',
    'Booking ' || v_booking.booking_code || ' (' || v_booking.service_name_snapshot || ') was cancelled by the customer.',
    'cancelled'
  );

  return v_booking;
end;
$$;

-- 7. Customer: Request reschedule
create or replace function public.customer_request_reschedule(
  p_booking_id uuid,
  p_new_date date,
  p_new_time time
)
returns public.bookings
language plpgsql
security definer
set search_path = public
as $$
declare
  v_booking public.bookings;
begin
  select * into v_booking from public.bookings
  where id = p_booking_id and customer_id = auth.uid();
  if not found then
    raise exception 'Booking not found.';
  end if;

  if v_booking.status not in ('pending', 'confirmed') then
    raise exception 'Only pending or confirmed bookings can be rescheduled.';
  end if;

  if ((p_new_date + p_new_time) at time zone 'Asia/Kolkata') <= now() then
    raise exception 'Please choose a future date and time.';
  end if;

  if public.is_in_lunch_break(p_new_time, p_new_time + make_interval(mins => v_booking.duration_minutes_snapshot)) then
    raise exception '%', public.lunch_break_error_message();
  end if;

  update public.bookings set
    requested_reschedule_date = p_new_date,
    requested_reschedule_time = p_new_time
  where id = p_booking_id
  returning * into v_booking;

  perform public.notify_admins(
    v_booking.id,
    'Reschedule Request',
    'Booking ' || v_booking.booking_code || ' requested reschedule to ' || to_char(p_new_date, 'DD Mon') || ' at ' || to_char(p_new_time, 'HH12:MI AM') || '.',
    'reschedule'
  );

  return v_booking;
end;
$$;

-- 8. Delete own account safely
create or replace function public.delete_my_account()
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
begin
  if v_uid is null then
    raise exception 'Not authenticated.';
  end if;
  delete from auth.users where id = v_uid;
end;
$$;

-- 9. Resolve mobile, username ('Atul2026'), or email -> authoritative auth.users.email for login
create or replace function public.resolve_login_email(p_identifier text)
returns text
language plpgsql
security definer
set search_path = public, auth
as $$
declare
  v_clean text := trim(coalesce(p_identifier, ''));
  v_auth_email text;
  v_digits text;
begin
  if v_clean = '' then
    return null;
  end if;
  if position('@' in v_clean) > 0 then
    select coalesce(nullif(u.email, ''), nullif(p.auth_email, ''), nullif(p.email, ''))
    into v_auth_email
    from public.profiles p
    left join auth.users u on u.id = p.id
    where lower(p.email) = lower(v_clean) or lower(p.auth_email) = lower(v_clean)
    limit 1;
    if v_auth_email is null then
      select u.email into v_auth_email
      from auth.users u
      where lower(u.email) = lower(v_clean)
      limit 1;
    end if;
    return coalesce(v_auth_email, lower(v_clean));
  end if;

  v_digits := regexp_replace(v_clean, '\D', '', 'g');
  if length(v_digits) = 12 and left(v_digits, 2) = '91' then
    v_digits := substr(v_digits, 3);
  end if;
  if v_digits ~ '^[6-9][0-9]{9}$' then
    select coalesce(nullif(u.email, ''), nullif(p.auth_email, ''), nullif(p.email, ''))
    into v_auth_email
    from public.profiles p
    left join auth.users u on u.id = p.id
    where p.mobile = v_digits
    order by (case when p.role = 'admin' then 0 else 1 end), p.created_at asc
    limit 1;
    return v_auth_email;
  end if;

  select coalesce(nullif(u.email, ''), nullif(p.auth_email, ''), nullif(p.email, ''))
  into v_auth_email
  from public.profiles p
  left join auth.users u on u.id = p.id
  where p.username is not null
    and lower(p.username) = lower(v_clean)
  limit 1;
  return v_auth_email;
end;
$$;
grant execute on function public.resolve_login_email(text) to anon, authenticated;

-- 10. Register FCM push token
create or replace function public.register_push_token(p_platform text, p_token text)
returns void
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_clean_token text := trim(coalesce(p_token, ''));
begin
  if v_uid is null then
    raise exception 'Not authenticated.';
  end if;
  if p_platform not in ('android', 'ios', 'web') then
    raise exception 'Invalid platform.';
  end if;
  if char_length(v_clean_token) < 10 then
    raise exception 'Invalid push token.';
  end if;

  insert into public.push_tokens (user_id, platform, token_or_subscription)
  values (v_uid, p_platform, v_clean_token)
  on conflict (user_id, token_or_subscription)
  do update set platform = excluded.platform;
end;
$$;
grant execute on function public.register_push_token(text, text) to authenticated;

-- =============================================================================
-- ROW LEVEL SECURITY (RLS) POLICIES
-- =============================================================================

alter table public.profiles enable row level security;
alter table public.shop_settings enable row level security;
alter table public.working_hours enable row level security;
alter table public.holidays_blocked_slots enable row level security;
alter table public.services enable row level security;
alter table public.offers enable row level security;
alter table public.bookings enable row level security;
alter table public.slot_board enable row level security;
alter table public.payments enable row level security;
alter table public.notifications enable row level security;
alter table public.push_tokens enable row level security;
alter table public.auth_rate_limits enable row level security;
alter table public.admin_audit_logs enable row level security;

drop policy if exists profiles_select_own_or_admin on public.profiles;
create policy profiles_select_own_or_admin on public.profiles for select
  using (auth.uid() = id or public.is_admin());

drop policy if exists profiles_update_own on public.profiles;
create policy profiles_update_own on public.profiles for update
  using (auth.uid() = id and is_blocked = false)
  with check (auth.uid() = id and is_blocked = false);

drop policy if exists shop_settings_read on public.shop_settings;
create policy shop_settings_read on public.shop_settings for select using (true);
drop policy if exists shop_settings_admin_write on public.shop_settings;
create policy shop_settings_admin_write on public.shop_settings for all
  using (public.is_admin()) with check (public.is_admin());

drop policy if exists working_hours_read on public.working_hours;
create policy working_hours_read on public.working_hours for select using (true);
drop policy if exists working_hours_admin_write on public.working_hours;
create policy working_hours_admin_write on public.working_hours for all
  using (public.is_admin()) with check (public.is_admin());

drop policy if exists holidays_read on public.holidays_blocked_slots;
create policy holidays_read on public.holidays_blocked_slots for select using (true);
drop policy if exists holidays_admin_write on public.holidays_blocked_slots;
create policy holidays_admin_write on public.holidays_blocked_slots for all
  using (public.is_admin()) with check (public.is_admin());

drop policy if exists services_read on public.services;
create policy services_read on public.services for select
  using (is_active = true or public.is_admin());
drop policy if exists services_admin_write on public.services;
create policy services_admin_write on public.services for all
  using (public.is_admin()) with check (public.is_admin());

drop policy if exists offers_read on public.offers;
create policy offers_read on public.offers for select
  using (is_active = true or public.is_admin());
drop policy if exists offers_admin_write on public.offers;
create policy offers_admin_write on public.offers for all
  using (public.is_admin()) with check (public.is_admin());

drop policy if exists bookings_select_own_or_admin on public.bookings;
create policy bookings_select_own_or_admin on public.bookings for select
  using (auth.uid() = customer_id or public.is_admin());
drop policy if exists bookings_admin_write on public.bookings;
create policy bookings_admin_write on public.bookings for all
  using (public.is_admin()) with check (public.is_admin());

drop policy if exists slot_board_public_read on public.slot_board;
create policy slot_board_public_read on public.slot_board for select using (true);

drop policy if exists payments_select_own_or_admin on public.payments;
create policy payments_select_own_or_admin on public.payments for select
  using (auth.uid() = customer_id or public.is_admin());
drop policy if exists payments_admin_write on public.payments;
create policy payments_admin_write on public.payments for all
  using (public.is_admin()) with check (public.is_admin());

drop policy if exists notifications_select_own on public.notifications;
create policy notifications_select_own on public.notifications for select
  using (auth.uid() = recipient_id);
drop policy if exists notifications_update_own on public.notifications;
create policy notifications_update_own on public.notifications for update
  using (auth.uid() = recipient_id) with check (auth.uid() = recipient_id);

drop policy if exists push_tokens_own on public.push_tokens;
create policy push_tokens_own on public.push_tokens for all
  using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- Admin audit logs: read-only for admins; inserted exclusively inside SECURITY DEFINER functions/triggers
drop policy if exists admin_audit_read on public.admin_audit_logs;
create policy admin_audit_read on public.admin_audit_logs for select
  using (public.is_admin());

-- =============================================================================
-- ENABLE REALTIME REPLICATION
-- =============================================================================
do $$ begin alter publication supabase_realtime add table public.slot_board; exception when duplicate_object then null; end $$;
do $$ begin alter publication supabase_realtime add table public.bookings; exception when duplicate_object then null; end $$;
do $$ begin alter publication supabase_realtime add table public.notifications; exception when duplicate_object then null; end $$;
do $$ begin alter publication supabase_realtime add table public.services; exception when duplicate_object then null; end $$;
do $$ begin alter publication supabase_realtime add table public.offers; exception when duplicate_object then null; end $$;
do $$ begin alter publication supabase_realtime add table public.shop_settings; exception when duplicate_object then null; end $$;

-- =============================================================================
-- ATUL SALON SERVICES SEED (8 EDITABLE CORE SERVICES)
-- =============================================================================
insert into public.services (name, category, description, duration_minutes, price_inr, image_key, is_popular, sort_order)
select * from (values
  ('Haircut',      'Hair cut',   'Tailored scissor and clipper haircut with styling.',   30, 150, 'haircut',      true,  1),
  ('Beard Trim',   'Beard',      'Precision machine trim and clean cheek line-up.',      20, 80,  'beard',        true,  2),
  ('Shave',        'Beard',      'Hot towel lather straight-razor smooth shave.',        20, 70,  'shave',        true,  3),
  ('Hair Wash',    'Hair spa',   'Refreshing shampoo rinse and conditioning wash.',      15, 100, 'hair_wash',    false, 4),
  ('Head Massage', 'Massage',    'Relaxing scalp and neck acupressure oil massage.',     25, 150, 'head_massage', true,  5),
  ('Hair Colour',  'Hair Color', 'Full coverage natural shade hair colouring.',          45, 400, 'hair_colour',  false, 6),
  ('Facial',       'Facial',     'Deep pore glow facial and soothing skin ritual.',      45, 500, 'facial',       true,  7),
  ('Cleanup',      'Cleanup',    'Gentle steam pore cleanse and cooling face pack.',     30, 300, 'cleanup',      false, 8)
) as v(name, category, description, duration_minutes, price_inr, image_key, is_popular, sort_order)
where not exists (select 1 from public.services);

-- =============================================================================
-- ATUL SALON V2 UPGRADES: STYLISTS, GALLERY, REVIEWS, MULTI-SERVICE,
-- FIRESTORE SERVER SYNC QUEUE, REMINDERS & ERROR LOGGING
-- =============================================================================

drop index if exists public.idx_profiles_mobile_unique;

-- Admin alert mobile (9890717399) & app update version fields
alter table public.shop_settings add column if not exists admin_alert_mobile text not null default '9890717399';
alter table public.shop_settings add column if not exists latest_app_version text not null default '1.0';
alter table public.shop_settings add column if not exists min_app_version text not null default '1.0';
update public.shop_settings
set whatsapp_number = '9890717399',
    admin_alert_mobile = '9890717399',
    address = 'Hutatma Chowk, Daund, Pune - 413801'
where id = 1;

-- Stylists table ("Any" is always available in UI)
create table if not exists public.stylists (
  id uuid primary key default gen_random_uuid(),
  name text not null,
  specialty text not null default 'Hair & Grooming',
  is_active boolean not null default true,
  sort_order integer not null default 0,
  created_at timestamptz not null default now()
);

insert into public.stylists (name, specialty, is_active, sort_order)
select 'Atul Tathe', 'Master Stylist & Owner', true, 1
where not exists (select 1 from public.stylists);

-- Gallery photos table (managed by admin)
create table if not exists public.gallery_photos (
  id uuid primary key default gen_random_uuid(),
  title text not null,
  caption text not null default '',
  image_url text not null,
  sort_order integer not null default 0,
  is_active boolean not null default true,
  created_at timestamptz not null default now()
);

-- Customer reviews (strictly completed bookings only; ZERO invented reviews)
create table if not exists public.reviews (
  id uuid primary key default gen_random_uuid(),
  booking_id uuid not null unique references public.bookings(id) on delete cascade,
  customer_id uuid not null references public.profiles(id) on delete cascade,
  customer_name text not null,
  rating integer not null check (rating between 1 and 5),
  comment text not null default '',
  is_visible boolean not null default true,
  created_at timestamptz not null default now()
);

-- Extra booking columns for stylists, multi-service bookings, and reminders
alter table public.bookings add column if not exists stylist_id uuid references public.stylists(id) on delete set null;
alter table public.bookings add column if not exists stylist_name text not null default 'Any Stylist';
alter table public.bookings add column if not exists service_ids text[] not null default '{}';
alter table public.bookings add column if not exists customer_reminder_sent boolean not null default false;
alter table public.bookings add column if not exists admin_reminder_sent boolean not null default false;

-- Server-side Firestore sync queue (drained by sync-to-firestore Edge Function)
create table if not exists public.firestore_sync_queue (
  id uuid primary key default gen_random_uuid(),
  entity_type text not null check (entity_type in ('profile', 'booking')),
  entity_id text not null,
  payload jsonb not null,
  status text not null default 'pending' check (status in ('pending', 'synced', 'failed')),
  attempts integer not null default 0,
  last_error text,
  next_retry_at timestamptz not null default now(),
  synced_at timestamptz,
  created_at timestamptz not null default now()
);

create index if not exists idx_firestore_sync_pending
  on public.firestore_sync_queue (status, next_retry_at)
  where status in ('pending', 'failed');

-- Crash & error logging table
create table if not exists public.app_error_logs (
  id uuid primary key default gen_random_uuid(),
  platform text not null default 'android',
  screen text not null default '',
  error_message text not null,
  stack_trace text not null default '',
  app_version text not null default '1.0',
  user_id uuid references public.profiles(id) on delete set null,
  created_at timestamptz not null default now()
);

-- Sync triggers (sanitized payload — never contains passwords)
create or replace function public.enqueue_profile_firestore_sync()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.firestore_sync_queue (entity_type, entity_id, payload)
  values (
    'profile',
    new.id::text,
    jsonb_build_object(
      'id', new.id,
      'full_name', new.full_name,
      'first_name', new.first_name,
      'mobile', new.mobile,
      'email', new.email,
      'role', new.role,
      'is_blocked', new.is_blocked,
      'preferred_language', new.preferred_language,
      'updated_at', now()
    )
  );
  return new;
end;
$$;

drop trigger if exists trg_profiles_firestore_sync on public.profiles;
create trigger trg_profiles_firestore_sync
  after insert or update on public.profiles
  for each row execute function public.enqueue_profile_firestore_sync();

create or replace function public.enqueue_booking_firestore_sync()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.firestore_sync_queue (entity_type, entity_id, payload)
  values (
    'booking',
    new.id::text,
    jsonb_build_object(
      'id', new.id,
      'booking_code', new.booking_code,
      'customer_id', new.customer_id,
      'service_name', new.service_name_snapshot,
      'service_ids', new.service_ids,
      'stylist_name', new.stylist_name,
      'final_price_inr', new.final_price_inr,
      'booking_date', new.booking_date,
      'start_time', new.start_time,
      'end_time', new.end_time,
      'status', new.status,
      'payment_method', new.payment_method,
      'payment_status', new.payment_status,
      'is_walk_in', new.is_walk_in,
      'updated_at', now()
    )
  );
  return new;
end;
$$;

drop trigger if exists trg_bookings_firestore_sync on public.bookings;
create trigger trg_bookings_firestore_sync
  after insert or update on public.bookings
  for each row execute function public.enqueue_booking_firestore_sync();

-- Submit review strictly for a COMPLETED booking owned by the caller
create or replace function public.submit_booking_review(
  p_booking_id uuid,
  p_rating integer,
  p_comment text default ''
)
returns public.reviews
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_booking public.bookings;
  v_profile public.profiles;
  v_review public.reviews;
begin
  if v_uid is null then
    raise exception 'Please sign in to submit a review.';
  end if;
  if p_rating < 1 or p_rating > 5 then
    raise exception 'Rating must be between 1 and 5.';
  end if;
  select * into v_booking from public.bookings where id = p_booking_id;
  if not found or v_booking.customer_id <> v_uid then
    raise exception 'Booking not found.';
  end if;
  if v_booking.status <> 'completed' then
    raise exception 'Only completed bookings can be reviewed.';
  end if;
  select * into v_profile from public.profiles where id = v_uid;
  insert into public.reviews (booking_id, customer_id, customer_name, rating, comment)
  values (p_booking_id, v_uid, coalesce(v_profile.full_name, 'Customer'), p_rating, trim(coalesce(p_comment, '')))
  on conflict (booking_id) do update set
    rating = excluded.rating,
    comment = excluded.comment
  returning * into v_review;
  return v_review;
end;
$$;
grant execute on function public.submit_booking_review(uuid, integer, text) to authenticated;

-- Multi-service + stylist secure booking RPC
create or replace function public.create_multi_booking_secure(
  p_service_ids uuid[],
  p_stylist_id uuid default null,
  p_booking_date date default current_date,
  p_start_time time default '10:00',
  p_payment_method text default 'cash',
  p_utr_reference text default null,
  p_customer_note text default null,
  p_offer_id uuid default null
)
returns public.bookings
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_uid uuid := auth.uid();
  v_profile public.profiles;
  v_pending_count integer;
  v_total_price integer := 0;
  v_total_duration integer := 0;
  v_names text := '';
  v_first_service uuid;
  v_stylist_name text := 'Any Stylist';
  v_end_time time;
  v_start_ts timestamptz;
  v_dow integer;
  v_hours public.working_hours;
  v_offer public.offers;
  v_discount integer := 0;
  v_final_price integer;
  v_payment_status text;
  v_clean_utr text;
  v_code text;
  v_booking public.bookings;
begin
  if v_uid is null then
    raise exception 'Please sign in to book an appointment.';
  end if;
  if coalesce(array_length(p_service_ids, 1), 0) = 0 then
    raise exception 'Please select at least one service.';
  end if;
  select * into v_profile from public.profiles where id = v_uid;
  if not found then
    raise exception 'User profile not found.';
  end if;
  if v_profile.is_blocked then
    raise exception 'Your account is restricted. Contact Atul Salon.';
  end if;

  select
    coalesce(sum(price_inr), 0),
    coalesce(sum(duration_minutes), 0),
    coalesce(string_agg(name, ' + ' order by sort_order, name), ''),
    (array_agg(id order by sort_order, name))[1]
  into v_total_price, v_total_duration, v_names, v_first_service
  from public.services
  where id = any(p_service_ids) and is_active = true;

  if v_total_duration <= 0 then
    raise exception 'Selected services are unavailable.';
  end if;

  if p_stylist_id is not null then
    select name into v_stylist_name from public.stylists where id = p_stylist_id and is_active = true;
    v_stylist_name := coalesce(v_stylist_name, 'Any Stylist');
  end if;

  v_end_time := p_start_time + make_interval(mins => v_total_duration);
  v_start_ts := ((p_booking_date + p_start_time) at time zone 'Asia/Kolkata');
  if v_start_ts <= now() then
    raise exception 'Cannot book a past time slot.';
  end if;

  v_dow := extract(dow from p_booking_date)::integer;
  select * into v_hours from public.working_hours where day_of_week = v_dow;
  if not found or v_hours.is_open = false then
    raise exception 'Atul Salon is closed on the selected day.';
  end if;
  if p_start_time < v_hours.open_time or v_end_time > v_hours.close_time then
    raise exception 'Selected slot is outside working hours.';
  end if;

  if public.is_in_lunch_break(p_start_time, v_end_time) then
    raise exception '%', public.lunch_break_error_message();
  end if;

  if exists (
    select 1 from public.holidays_blocked_slots h
    where h.block_date = p_booking_date
      and (h.is_full_day = true or (p_start_time < h.end_time and v_end_time > h.start_time))
  ) then
    raise exception 'Selected time slot is blocked or a holiday.';
  end if;

  if p_offer_id is not null then
    select * into v_offer from public.offers
    where id = p_offer_id and is_active = true and p_booking_date between valid_from and valid_to;
    if found then
      v_discount := floor((v_total_price * v_offer.discount_percent) / 100.0)::integer;
    end if;
  end if;
  v_final_price := greatest(0, v_total_price - v_discount);

  if p_payment_method not in ('cash', 'upi') then
    raise exception 'Invalid payment method.';
  end if;

  v_clean_utr := nullif(trim(coalesce(p_utr_reference, '')), '');
  if p_payment_method = 'upi' then
    if v_clean_utr is null or char_length(v_clean_utr) < 6 then
      raise exception 'Please enter a valid UPI UTR / transaction reference (at least 6 characters).';
    end if;
    v_payment_status := 'verification_pending';
  else
    v_payment_status := 'unpaid';
    v_clean_utr := null;
  end if;

  for v_try in 1..3 loop
    v_code := public.generate_booking_code('AT');
    begin
      insert into public.bookings (
        booking_code, customer_id, service_id, service_ids, service_name_snapshot,
        stylist_id, stylist_name, price_inr_snapshot, duration_minutes_snapshot, offer_id,
        discount_inr_snapshot, final_price_inr, booking_date, start_time, end_time,
        status, payment_method, payment_status, utr_reference, customer_note, is_walk_in
      ) values (
        v_code, v_uid, v_first_service, p_service_ids::text[], v_names,
        p_stylist_id, v_stylist_name, v_total_price, v_total_duration, v_offer.id,
        v_discount, v_final_price, p_booking_date, p_start_time, v_end_time,
        'pending', p_payment_method, v_payment_status, v_clean_utr,
        nullif(trim(coalesce(p_customer_note, '')), ''), false
      )
      returning * into v_booking;
      exit;
    exception
      when exclusion_violation then
        raise exception 'This appointment slot has already been booked. Please pick another available slot.';
      when unique_violation then
        if v_try >= 3 then
          raise exception 'Unable to generate a unique booking reference. Please try again.';
        end if;
    end;
  end loop;

  insert into public.payments (
    booking_id, customer_id, customer_name, amount_inr, method, status, utr_reference
  ) values (
    v_booking.id, v_uid, v_profile.full_name, v_final_price, p_payment_method, v_payment_status, v_clean_utr
  );

  perform public.notify_admins(
    v_booking.id,
    'New Booking Request',
    v_profile.first_name || ' requested ' || v_names || ' on ' || to_char(p_booking_date, 'DD Mon') || ' at ' || to_char(p_start_time, 'HH12:MI AM') || ' (₹' || v_final_price || ').',
    'new_booking'
  );

  return v_booking;
end;
$$;
grant execute on function public.create_multi_booking_secure(uuid[], uuid, date, time, text, text, text, uuid) to authenticated;

-- RLS policies for new tables
alter table public.stylists enable row level security;
alter table public.gallery_photos enable row level security;
alter table public.reviews enable row level security;
alter table public.firestore_sync_queue enable row level security;
alter table public.app_error_logs enable row level security;

drop policy if exists stylists_public_read on public.stylists;
create policy stylists_public_read on public.stylists for select using (true);
drop policy if exists stylists_admin_write on public.stylists;
create policy stylists_admin_write on public.stylists for all using (public.is_admin()) with check (public.is_admin());

drop policy if exists gallery_public_read on public.gallery_photos;
create policy gallery_public_read on public.gallery_photos for select using (is_active = true or public.is_admin());
drop policy if exists gallery_admin_write on public.gallery_photos;
create policy gallery_admin_write on public.gallery_photos for all using (public.is_admin()) with check (public.is_admin());

drop policy if exists reviews_public_read on public.reviews;
create policy reviews_public_read on public.reviews for select using (is_visible = true or public.is_admin());
drop policy if exists reviews_admin_write on public.reviews;
create policy reviews_admin_write on public.reviews for all using (public.is_admin()) with check (public.is_admin());

drop policy if exists firestore_sync_admin_read on public.firestore_sync_queue;
create policy firestore_sync_admin_read on public.firestore_sync_queue for select using (public.is_admin());

drop policy if exists error_logs_insert_any on public.app_error_logs;
create policy error_logs_insert_any on public.app_error_logs for insert with check (true);
drop policy if exists error_logs_admin_read on public.app_error_logs;
create policy error_logs_admin_read on public.app_error_logs for select using (public.is_admin());

do $$ begin alter publication supabase_realtime add table public.stylists; exception when duplicate_object then null; end $$;
do $$ begin alter publication supabase_realtime add table public.gallery_photos; exception when duplicate_object then null; end $$;
do $$ begin alter publication supabase_realtime add table public.reviews; exception when duplicate_object then null; end $$;

-- =============================================================================
-- ASSIGN ADMIN USERNAME 'Atul2026' & ROLE 'admin'
-- 1. Create the admin account in Supabase Dashboard -> Authentication -> Users
--    (e.g., atul2026@atulsalon.in) with a >= 8-character password set ONLY in Supabase Dashboard.
-- 2. Run this SQL once in SQL Editor:
--    UPDATE public.profiles
--    SET role = 'admin',
--        username = 'Atul2026',
--        full_name = 'Atul Tathe',
--        mobile = '9890717399',
--        phone_verified = true
--    WHERE email = 'atul2026@atulsalon.in';
-- =============================================================================
-- Helper function to instantly confirm user email on signup (bypassing email verification requirement)
create or replace function public.confirm_user_by_email(p_email text)
returns boolean
language plpgsql
security definer
set search_path = public
as $$
begin
  update auth.users
  set email_confirmed_at = coalesce(email_confirmed_at, now())
  where email = p_email;
  return true;
end;
$$;
grant execute on function public.confirm_user_by_email(text) to anon, authenticated, service_role;

create or replace function public.drop_mobile_unique_constraint()
returns boolean
language plpgsql
security definer
set search_path = public
as $$
begin
  alter table public.profiles drop constraint if exists profiles_mobile_key;
  alter table public.profiles drop constraint if exists profiles_mobiles_key;
  drop index if exists public.idx_profiles_mobile_unique;
  return true;
end;
$$;
grant execute on function public.drop_mobile_unique_constraint() to anon, authenticated, service_role;

select public.drop_mobile_unique_constraint();

-- Unlimited, rate-limit-free customer signup directly provisioning auth.users & public.profiles
-- Bypasses GoTrue emailer to eliminate all email rate limits completely
-- 1. Extensions & Table constraints
create extension if not exists pgcrypto with schema extensions;

do $$
begin
  alter table public.profiles drop constraint if exists profiles_mobile_key;
  alter table public.profiles drop constraint if exists profiles_mobiles_key;
  drop index if exists public.idx_profiles_mobile_unique;
exception when others then null;
end $$;

-- 2. Direct customer registration function
create or replace function public.register_customer(
  p_full_name text,
  p_mobile text,
  p_email text,
  p_password text
)
returns jsonb
language plpgsql
security definer
set search_path = public, auth, extensions
as $$
declare
  v_clean_name text := trim(coalesce(p_full_name, ''));
  v_clean_mobile text := regexp_replace(trim(coalesce(p_mobile, '')), '\D', '', 'g');
  v_clean_email text := lower(trim(coalesce(p_email, '')));
  v_user_id uuid;
  v_enc_pw text;
begin
  if length(v_clean_mobile) = 12 and left(v_clean_mobile, 2) = '91' then
    v_clean_mobile := substr(v_clean_mobile, 3);
  end if;

  if v_clean_name = '' then
    v_clean_name := 'Guest';
  end if;

  if v_clean_email = '' then
    v_clean_email := v_clean_mobile || '@atulsalon.com';
  end if;

  if not coalesce((select registration_enabled from public.shop_settings where id = 1), true) then
    raise exception 'Customer registration is temporarily paused by the salon administrator.';
  end if;

  if length(coalesce(p_password, '')) < 8 then
    raise exception 'Password must be at least 8 characters.';
  end if;

  v_enc_pw := extensions.crypt(p_password, extensions.gen_salt('bf'));

  -- Check duplicate email in auth.users or profiles
  if exists (select 1 from auth.users where lower(email) = v_clean_email) or
     exists (select 1 from public.profiles where lower(email) = v_clean_email or lower(auth_email) = v_clean_email) then
    raise exception 'An account with this email address already exists. Please log in or use another email.';
  end if;

  -- Check duplicate mobile in profiles
  if exists (select 1 from public.profiles where mobile = v_clean_mobile) then
    raise exception 'This mobile number is already registered. Please log in or use another mobile number.';
  end if;

  v_user_id := gen_random_uuid();
  insert into auth.users (
    id,
    instance_id,
    aud,
    role,
    email,
    encrypted_password,
    email_confirmed_at,
    raw_app_meta_data,
    raw_user_meta_data,
    created_at,
    updated_at,
    confirmation_token,
    email_change,
    email_change_token_new,
    recovery_token
  )
  values (
        v_user_id,
        '00000000-0000-0000-0000-000000000000'::uuid,
        'authenticated',
        'authenticated',
        v_clean_email,
        v_enc_pw,
        now(),
        '{"provider":"email","providers":["email"]}'::jsonb,
        jsonb_build_object(
          'full_name', v_clean_name,
          'mobile', v_clean_mobile,
          'optional_email', v_clean_email
        ),
        now(),
        now(),
        '',
        '',
        '',
        ''
      );

      -- Identity link in auth.identities
      begin
        insert into auth.identities (
          id, user_id, identity_data, provider, provider_id, last_sign_in_at, created_at, updated_at
        )
        values (
          v_user_id::text,
          v_user_id,
          jsonb_build_object('sub', v_user_id::text, 'email', v_clean_email),
          'email',
          v_user_id::text,
          now(),
          now(),
          now()
        )
        on conflict do nothing;
      exception when others then
        begin
          insert into auth.identities (
            id, user_id, identity_data, provider, provider_id, last_sign_in_at, created_at, updated_at
          )
          values (
            v_user_id,
            v_user_id,
            jsonb_build_object('sub', v_user_id::text, 'email', v_clean_email),
            'email',
            v_user_id::text,
            now(),
            now(),
            now()
          )
          on conflict do nothing;
        exception when others then null;
        end;
      end;

      -- Ensure profile exists in public.profiles
      insert into public.profiles (
        id, full_name, first_name, mobile, email, auth_email, phone_verified, role
      )
      values (
        v_user_id,
        v_clean_name,
        public.extract_first_name(v_clean_name),
        v_clean_mobile,
        v_clean_email,
        v_clean_email,
        true,
        'customer'
      )
      on conflict (id) do update set
        full_name = excluded.full_name,
        first_name = excluded.first_name,
        mobile = excluded.mobile,
        email = excluded.email,
        auth_email = excluded.auth_email,
        phone_verified = true;

  return jsonb_build_object(
    'success', true,
    'user_id', v_user_id,
    'email', v_clean_email,
    'mobile', v_clean_mobile
  );
end;
$$;
grant execute on function public.register_customer(text, text, text, text) to anon, authenticated, service_role;

-- 3. Admin: Promote/demote user role safely (prevents self-demotion & writes audit log)
create or replace function public.admin_set_user_role(
  p_user_id uuid,
  p_role text
)
returns public.profiles
language plpgsql
security definer
set search_path = public, auth, extensions
as $$
declare
  v_clean_role text := lower(trim(coalesce(p_role, '')));
  v_profile public.profiles;
begin
  if not public.is_admin() then
    raise exception 'Admin access required.';
  end if;

  if v_clean_role not in ('customer', 'admin') then
    raise exception 'Invalid role. Must be customer or admin.';
  end if;

  if p_user_id = auth.uid() and v_clean_role <> 'admin' then
    raise exception 'You cannot remove admin access from your own account.';
  end if;

  update public.profiles
  set role = v_clean_role
  where id = p_user_id
  returning * into v_profile;

  if not found then
    raise exception 'User profile not found.';
  end if;

  perform public.log_admin_action(
    case when v_clean_role = 'admin' then 'promote_admin' else 'demote_admin' end,
    'profiles',
    p_user_id::text,
    jsonb_build_object('role', v_clean_role, 'mobile', v_profile.mobile, 'email', v_profile.email)
  );

  return v_profile;
end;
$$;
grant execute on function public.admin_set_user_role(uuid, text) to authenticated, service_role;

-- 4. Admin: Create a new admin account directly without email verification
create or replace function public.admin_create_admin(
  p_full_name text,
  p_mobile text,
  p_email text,
  p_password text
)
returns public.profiles
language plpgsql
security definer
set search_path = public, auth, extensions
as $$
declare
  v_clean_name text := trim(coalesce(p_full_name, ''));
  v_clean_mobile text := regexp_replace(trim(coalesce(p_mobile, '')), '\D', '', 'g');
  v_clean_email text := lower(trim(coalesce(p_email, '')));
  v_user_id uuid;
  v_enc_pw text;
  v_profile public.profiles;
begin
  if not public.is_admin() then
    raise exception 'Admin access required.';
  end if;

  if length(v_clean_mobile) = 12 and left(v_clean_mobile, 2) = '91' then
    v_clean_mobile := substr(v_clean_mobile, 3);
  end if;

  if char_length(v_clean_name) < 2 then
    raise exception 'Please enter a valid full name.';
  end if;

  if v_clean_mobile !~ '^[6-9][0-9]{9}$' then
    raise exception 'Please enter a valid 10-digit Indian mobile number.';
  end if;

  if v_clean_email = '' or v_clean_email !~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' then
    raise exception 'Please enter a valid email address.';
  end if;

  if length(coalesce(p_password, '')) < 8 then
    raise exception 'Password must be at least 8 characters.';
  end if;

  if exists (select 1 from auth.users where lower(email) = v_clean_email) or
     exists (select 1 from public.profiles where lower(email) = v_clean_email or lower(auth_email) = v_clean_email) then
    raise exception 'An account with this email address already exists.';
  end if;

  if exists (select 1 from public.profiles where mobile = v_clean_mobile) then
    raise exception 'This mobile number is already registered.';
  end if;

  v_enc_pw := extensions.crypt(p_password, extensions.gen_salt('bf'));
  v_user_id := gen_random_uuid();

  insert into auth.users (
    id, instance_id, aud, role, email, encrypted_password, email_confirmed_at,
    raw_app_meta_data, raw_user_meta_data, created_at, updated_at,
    confirmation_token, email_change, email_change_token_new, recovery_token
  ) values (
    v_user_id,
    '00000000-0000-0000-0000-000000000000'::uuid,
    'authenticated',
    'authenticated',
    v_clean_email,
    v_enc_pw,
    now(),
    '{"provider":"email","providers":["email"]}'::jsonb,
    jsonb_build_object('full_name', v_clean_name, 'mobile', v_clean_mobile, 'optional_email', v_clean_email),
    now(), now(), '', '', '', ''
  );

  begin
    insert into auth.identities (
      id, user_id, identity_data, provider, provider_id, last_sign_in_at, created_at, updated_at
    ) values (
      v_user_id::text, v_user_id,
      jsonb_build_object('sub', v_user_id::text, 'email', v_clean_email),
      'email', v_user_id::text, now(), now(), now()
    ) on conflict do nothing;
  exception when others then
    begin
      insert into auth.identities (
        id, user_id, identity_data, provider, provider_id, last_sign_in_at, created_at, updated_at
      ) values (
        v_user_id, v_user_id,
        jsonb_build_object('sub', v_user_id::text, 'email', v_clean_email),
        'email', v_user_id::text, now(), now(), now()
      ) on conflict do nothing;
    exception when others then null;
    end;
  end;

  insert into public.profiles (
    id, full_name, first_name, mobile, email, auth_email, phone_verified, role
  ) values (
    v_user_id, v_clean_name, public.extract_first_name(v_clean_name),
    v_clean_mobile, v_clean_email, v_clean_email, true, 'admin'
  )
  on conflict (id) do update set
    full_name = excluded.full_name,
    first_name = excluded.first_name,
    mobile = excluded.mobile,
    email = excluded.email,
    auth_email = excluded.auth_email,
    phone_verified = true,
    role = 'admin'
  returning * into v_profile;

  perform public.log_admin_action(
    'create_admin',
    'profiles',
    v_user_id::text,
    jsonb_build_object('mobile', v_clean_mobile, 'email', v_clean_email, 'full_name', v_clean_name)
  );

  return v_profile;
end;
$$;
grant execute on function public.admin_create_admin(text, text, text, text) to authenticated, service_role;

-- =============================================================================
-- ATUL SALON V3 UPGRADES:
-- 1. Selected Hairstyle Booking Fields + Private Hairstyle Preferences (RLS)
-- 2. Atomic Max-2 Pending Booking Enforcement (Advisory Lock + Trigger + RPCs)
-- 3. Customer Feedback & Review Moderation Workflow (Pending -> Approved/Rejected)
-- 4. Email Update Sync Trigger (auth.users -> public.profiles) & Availability Check
-- =============================================================================

alter table public.bookings add column if not exists selected_hairstyle text;
alter table public.bookings add column if not exists hairstyle_notes text;

create or replace function public.enqueue_booking_firestore_sync()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  insert into public.firestore_sync_queue (entity_type, entity_id, payload)
  values (
    'booking',
    new.id::text,
    jsonb_build_object(
      'id', new.id,
      'booking_code', new.booking_code,
      'customer_id', new.customer_id,
      'service_name', new.service_name_snapshot,
      'service_ids', new.service_ids,
      'stylist_name', new.stylist_name,
      'selected_hairstyle', new.selected_hairstyle,
      'hairstyle_notes', new.hairstyle_notes,
      'final_price_inr', new.final_price_inr,
      'booking_date', new.booking_date,
      'start_time', new.start_time,
      'end_time', new.end_time,
      'status', new.status,
      'payment_method', new.payment_method,
      'payment_status', new.payment_status,
      'is_walk_in', new.is_walk_in,
      'updated_at', now()
    )
  );
  return new;
end;
$$;

-- Booking request limit completely removed: customers can submit unlimited valid appointment requests.
drop trigger if exists trg_enforce_max_two_pending on public.bookings;
drop function if exists public.enforce_max_two_pending_bookings();

-- Private customer hairstyle preferences (no raw selfie image stored by default)
create table if not exists public.hairstyle_preferences (
  id uuid primary key default gen_random_uuid(),
  customer_id uuid not null references public.profiles(id) on delete cascade,
  face_shape text not null default '',
  selected_hairstyle text not null,
  recommended_service_id uuid references public.services(id) on delete set null,
  hairstyle_notes text not null default '',
  is_favorite boolean not null default true,
  created_at timestamptz not null default now()
);

alter table public.hairstyle_preferences enable row level security;
drop policy if exists hairstyle_prefs_own_all on public.hairstyle_preferences;
create policy hairstyle_prefs_own_all on public.hairstyle_preferences
  for all
  using (auth.uid() = customer_id or public.is_admin())
  with check (auth.uid() = customer_id);

-- Drop old ambiguous signatures before redefining with optional hairstyle fields
drop function if exists public.create_booking_secure(uuid, date, time, text, text, text, uuid);
drop function if exists public.create_multi_booking_secure(uuid[], uuid, date, time, text, text, text, uuid);

create or replace function public.create_booking_secure(
  p_service_id uuid,
  p_booking_date date,
  p_start_time time,
  p_payment_method text,
  p_utr_reference text default null,
  p_customer_note text default null,
  p_offer_id uuid default null,
  p_selected_hairstyle text default null,
  p_hairstyle_notes text default null
)
returns public.bookings
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_uid uuid := auth.uid();
  v_profile public.profiles;
  v_service public.services;
  v_offer public.offers;
  v_hours public.working_hours;
  v_end_time time;
  v_start_ts timestamptz;
  v_dow integer;
  v_discount integer := 0;
  v_final_price integer;
  v_payment_status text;
  v_clean_utr text;
  v_code text;
  v_pending_count integer;
  v_booking public.bookings;
  v_clean_style text := nullif(trim(coalesce(p_selected_hairstyle, '')), '');
  v_clean_style_notes text := nullif(trim(coalesce(p_hairstyle_notes, '')), '');
begin
  if v_uid is null then
    raise exception 'Please sign in to book an appointment.';
  end if;

  select * into v_profile from public.profiles where id = v_uid;
  if not found then
    raise exception 'User profile not found.';
  end if;
  if v_profile.is_blocked then
    raise exception 'Your account is restricted. Contact Atul Salon.';
  end if;

  perform pg_advisory_xact_lock(hashtext('slot_date:' || p_booking_date::text));

  if p_payment_method not in ('cash', 'upi') then
    raise exception 'Invalid payment method.';
  end if;

  select * into v_service from public.services where id = p_service_id and is_active = true;
  if not found then
    raise exception 'Selected service is unavailable.';
  end if;

  v_end_time := p_start_time + make_interval(mins => v_service.duration_minutes);
  v_start_ts := ((p_booking_date + p_start_time) at time zone 'Asia/Kolkata');

  if v_start_ts <= now() then
    raise exception 'Cannot book a past time slot.';
  end if;

  v_dow := extract(dow from p_booking_date)::integer;
  select * into v_hours from public.working_hours where day_of_week = v_dow;
  if not found or v_hours.is_open = false then
    raise exception 'Atul Salon is closed on the selected day.';
  end if;

  if p_start_time < v_hours.open_time or v_end_time > v_hours.close_time then
    raise exception 'Selected slot is outside working hours.';
  end if;

  if public.is_in_lunch_break(p_start_time, v_end_time) then
    raise exception '%', public.lunch_break_error_message();
  end if;

  if exists (
    select 1 from public.holidays_blocked_slots h
    where h.block_date = p_booking_date
      and (h.is_full_day = true or (p_start_time < h.end_time and v_end_time > h.start_time))
  ) then
    raise exception 'Selected time slot is blocked or a holiday.';
  end if;

  if p_offer_id is not null then
    select * into v_offer from public.offers
    where id = p_offer_id
      and is_active = true
      and p_booking_date between valid_from and valid_to
      and (service_id is null or service_id = v_service.id);
    if found then
      v_discount := floor((v_service.price_inr * v_offer.discount_percent) / 100.0)::integer;
    end if;
  end if;

  v_final_price := greatest(0, v_service.price_inr - v_discount);
  v_clean_utr := nullif(trim(coalesce(p_utr_reference, '')), '');
  if p_payment_method = 'upi' then
    if v_clean_utr is null or char_length(v_clean_utr) < 6 then
      raise exception 'Please enter a valid UPI UTR / transaction reference (at least 6 characters).';
    end if;
    v_payment_status := 'verification_pending';
  else
    v_payment_status := 'unpaid';
    v_clean_utr := null;
  end if;

  for v_try in 1..3 loop
    v_code := public.generate_booking_code('AT');
    begin
      insert into public.bookings (
        booking_code, customer_id, service_id, service_name_snapshot,
        price_inr_snapshot, duration_minutes_snapshot, offer_id,
        discount_inr_snapshot, final_price_inr,
        booking_date, start_time, end_time,
        status, payment_method, payment_status, utr_reference, customer_note,
        selected_hairstyle, hairstyle_notes, is_walk_in
      ) values (
        v_code, v_uid, v_service.id, v_service.name,
        v_service.price_inr, v_service.duration_minutes, v_offer.id,
        v_discount, v_final_price,
        p_booking_date, p_start_time, v_end_time,
        'pending', p_payment_method, v_payment_status, v_clean_utr,
        nullif(trim(coalesce(p_customer_note, '')), ''),
        v_clean_style, v_clean_style_notes, false
      )
      returning * into v_booking;
      exit;
    exception
      when exclusion_violation then
        raise exception 'This appointment slot has already been booked. Please pick another available slot.';
      when unique_violation then
        if v_try >= 3 then
          raise exception 'Unable to generate a unique booking reference. Please try again.';
        end if;
    end;
  end loop;

  insert into public.payments (
    booking_id, customer_id, customer_name, amount_inr, method, status, utr_reference
  ) values (
    v_booking.id, v_uid, v_profile.full_name, v_final_price, p_payment_method, v_payment_status, v_clean_utr
  );

  perform public.notify_admins(
    v_booking.id,
    'New Booking Request',
    v_profile.first_name || ' requested ' || v_service.name ||
      case when v_clean_style is not null then ' (' || v_clean_style || ')' else '' end ||
      ' on ' || to_char(p_booking_date, 'DD Mon') || ' at ' || to_char(p_start_time, 'HH12:MI AM') || ' (₹' || v_final_price || ').',
    'new_booking'
  );

  return v_booking;
end;
$$;
grant execute on function public.create_booking_secure(uuid, date, time, text, text, text, uuid, text, text) to authenticated;

create or replace function public.create_multi_booking_secure(
  p_service_ids uuid[],
  p_stylist_id uuid default null,
  p_booking_date date default current_date,
  p_start_time time default '10:00',
  p_payment_method text default 'cash',
  p_utr_reference text default null,
  p_customer_note text default null,
  p_offer_id uuid default null,
  p_selected_hairstyle text default null,
  p_hairstyle_notes text default null
)
returns public.bookings
language plpgsql
security definer
set search_path = public, extensions
as $$
declare
  v_uid uuid := auth.uid();
  v_profile public.profiles;
  v_pending_count integer;
  v_total_price integer := 0;
  v_total_duration integer := 0;
  v_names text := '';
  v_first_service uuid;
  v_stylist_name text := 'Any Stylist';
  v_end_time time;
  v_start_ts timestamptz;
  v_dow integer;
  v_hours public.working_hours;
  v_offer public.offers;
  v_discount integer := 0;
  v_final_price integer;
  v_payment_status text;
  v_clean_utr text;
  v_code text;
  v_booking public.bookings;
  v_clean_style text := nullif(trim(coalesce(p_selected_hairstyle, '')), '');
  v_clean_style_notes text := nullif(trim(coalesce(p_hairstyle_notes, '')), '');
begin
  if v_uid is null then
    raise exception 'Please sign in to book an appointment.';
  end if;
  if coalesce(array_length(p_service_ids, 1), 0) = 0 then
    raise exception 'Please select at least one service.';
  end if;
  select * into v_profile from public.profiles where id = v_uid;
  if not found then
    raise exception 'User profile not found.';
  end if;
  if v_profile.is_blocked then
    raise exception 'Your account is restricted. Contact Atul Salon.';
  end if;

  perform pg_advisory_xact_lock(hashtext('slot_date:' || p_booking_date::text));

  select
    coalesce(sum(price_inr), 0),
    coalesce(sum(duration_minutes), 0),
    coalesce(string_agg(name, ' + ' order by sort_order, name), ''),
    (array_agg(id order by sort_order, name))[1]
  into v_total_price, v_total_duration, v_names, v_first_service
  from public.services
  where id = any(p_service_ids) and is_active = true;

  if v_total_duration <= 0 then
    raise exception 'Selected services are unavailable.';
  end if;

  if p_stylist_id is not null then
    select name into v_stylist_name from public.stylists where id = p_stylist_id and is_active = true;
    v_stylist_name := coalesce(v_stylist_name, 'Any Stylist');
  end if;

  v_end_time := p_start_time + make_interval(mins => v_total_duration);
  v_start_ts := ((p_booking_date + p_start_time) at time zone 'Asia/Kolkata');
  if v_start_ts <= now() then
    raise exception 'Cannot book a past time slot.';
  end if;

  v_dow := extract(dow from p_booking_date)::integer;
  select * into v_hours from public.working_hours where day_of_week = v_dow;
  if not found or v_hours.is_open = false then
    raise exception 'Atul Salon is closed on the selected day.';
  end if;
  if p_start_time < v_hours.open_time or v_end_time > v_hours.close_time then
    raise exception 'Selected slot is outside working hours.';
  end if;

  if public.is_in_lunch_break(p_start_time, v_end_time) then
    raise exception '%', public.lunch_break_error_message();
  end if;

  if exists (
    select 1 from public.holidays_blocked_slots h
    where h.block_date = p_booking_date
      and (h.is_full_day = true or (p_start_time < h.end_time and v_end_time > h.start_time))
  ) then
    raise exception 'Selected time slot is blocked or a holiday.';
  end if;

  if p_offer_id is not null then
    select * into v_offer from public.offers
    where id = p_offer_id and is_active = true and p_booking_date between valid_from and valid_to;
    if found then
      v_discount := floor((v_total_price * v_offer.discount_percent) / 100.0)::integer;
    end if;
  end if;
  v_final_price := greatest(0, v_total_price - v_discount);

  if p_payment_method not in ('cash', 'upi') then
    raise exception 'Invalid payment method.';
  end if;

  v_clean_utr := nullif(trim(coalesce(p_utr_reference, '')), '');
  if p_payment_method = 'upi' then
    if v_clean_utr is null or char_length(v_clean_utr) < 6 then
      raise exception 'Please enter a valid UPI UTR / transaction reference (at least 6 characters).';
    end if;
    v_payment_status := 'verification_pending';
  else
    v_payment_status := 'unpaid';
    v_clean_utr := null;
  end if;

  for v_try in 1..3 loop
    v_code := public.generate_booking_code('AT');
    begin
      insert into public.bookings (
        booking_code, customer_id, service_id, service_ids, service_name_snapshot,
        stylist_id, stylist_name, price_inr_snapshot, duration_minutes_snapshot, offer_id,
        discount_inr_snapshot, final_price_inr, booking_date, start_time, end_time,
        status, payment_method, payment_status, utr_reference, customer_note,
        selected_hairstyle, hairstyle_notes, is_walk_in
      ) values (
        v_code, v_uid, v_first_service, p_service_ids::text[], v_names,
        p_stylist_id, v_stylist_name, v_total_price, v_total_duration, v_offer.id,
        v_discount, v_final_price, p_booking_date, p_start_time, v_end_time,
        'pending', p_payment_method, v_payment_status, v_clean_utr,
        nullif(trim(coalesce(p_customer_note, '')), ''),
        v_clean_style, v_clean_style_notes, false
      )
      returning * into v_booking;
      exit;
    exception
      when exclusion_violation then
        raise exception 'This appointment slot has already been booked. Please pick another available slot.';
      when unique_violation then
        if v_try >= 3 then
          raise exception 'Unable to generate a unique booking reference. Please try again.';
        end if;
    end;
  end loop;

  insert into public.payments (
    booking_id, customer_id, customer_name, amount_inr, method, status, utr_reference
  ) values (
    v_booking.id, v_uid, v_profile.full_name, v_final_price, p_payment_method, v_payment_status, v_clean_utr
  );

  perform public.notify_admins(
    v_booking.id,
    'New Booking Request',
    v_profile.first_name || ' requested ' || v_names ||
      case when v_clean_style is not null then ' (' || v_clean_style || ')' else '' end ||
      ' on ' || to_char(p_booking_date, 'DD Mon') || ' at ' || to_char(p_start_time, 'HH12:MI AM') || ' (₹' || v_final_price || ').',
    'new_booking'
  );

  return v_booking;
end;
$$;
grant execute on function public.create_multi_booking_secure(uuid[], uuid, date, time, text, text, text, uuid, text, text) to authenticated;

-- 3. Upgrade reviews table for moderation & rich structured feedback
alter table public.reviews alter column booking_id drop not null;
alter table public.reviews add column if not exists approval_status text not null default 'pending';
alter table public.reviews add column if not exists service_id uuid references public.services(id) on delete set null;
alter table public.reviews add column if not exists service_name text not null default '';
alter table public.reviews add column if not exists stylist_name text not null default '';
alter table public.reviews add column if not exists service_experience text not null default '';
alter table public.reviews add column if not exists stylist_rating integer;
alter table public.reviews add column if not exists suggestions text not null default '';
alter table public.reviews add column if not exists moderation_note text;
alter table public.reviews add column if not exists updated_at timestamptz not null default now();

alter table public.reviews drop constraint if exists reviews_approval_status_check;
alter table public.reviews
  add constraint reviews_approval_status_check check (approval_status in ('pending', 'approved', 'rejected'));

alter table public.reviews drop constraint if exists reviews_stylist_rating_check;
alter table public.reviews
  add constraint reviews_stylist_rating_check check (stylist_rating is null or stylist_rating between 1 and 5);

drop trigger if exists trg_reviews_touch on public.reviews;
create trigger trg_reviews_touch before update on public.reviews
  for each row execute function public.touch_updated_at();

create or replace function public.enforce_review_moderation_guard()
returns trigger
language plpgsql
as $$
begin
  if not public.is_admin() then
    if tg_op = 'INSERT' then
      new.approval_status := 'pending';
      new.is_visible := true;
      new.moderation_note := null;
    elsif tg_op = 'UPDATE' then
      if new.approval_status is distinct from old.approval_status
         or new.is_visible is distinct from old.is_visible
         or new.moderation_note is distinct from old.moderation_note then
        raise exception 'Only salon admins can moderate or approve reviews.';
      end if;
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists trg_reviews_moderation_guard on public.reviews;
create trigger trg_reviews_moderation_guard
  before insert or update on public.reviews
  for each row execute function public.enforce_review_moderation_guard();

drop policy if exists reviews_public_read on public.reviews;
create policy reviews_public_read on public.reviews
  for select
  using ((approval_status = 'approved' and is_visible = true) or auth.uid() = customer_id or public.is_admin());

drop policy if exists reviews_admin_write on public.reviews;
create policy reviews_admin_write on public.reviews
  for all
  using (public.is_admin())
  with check (public.is_admin());

drop function if exists public.submit_booking_review(uuid, integer, text);
create or replace function public.submit_booking_review(
  p_booking_id uuid default null,
  p_rating integer default 5,
  p_comment text default '',
  p_service_id uuid default null,
  p_service_name text default '',
  p_stylist_name text default '',
  p_service_experience text default '',
  p_stylist_rating integer default null,
  p_suggestions text default ''
)
returns public.reviews
language plpgsql
security definer
set search_path = public
as $$
declare
  v_uid uuid := auth.uid();
  v_booking public.bookings;
  v_profile public.profiles;
  v_review public.reviews;
  v_svc_id uuid := p_service_id;
  v_svc_name text := trim(coalesce(p_service_name, ''));
  v_sty_name text := trim(coalesce(p_stylist_name, ''));
  v_sty_rating integer := case when p_stylist_rating between 1 and 5 then p_stylist_rating else null end;
begin
  if v_uid is null then
    raise exception 'Please sign in to submit a review.';
  end if;
  if p_rating < 1 or p_rating > 5 then
    raise exception 'Rating must be between 1 and 5.';
  end if;
  if char_length(trim(coalesce(p_comment, ''))) < 3 then
    raise exception 'Please share a short comment about your visit.';
  end if;

  if p_booking_id is not null then
    select * into v_booking from public.bookings where id = p_booking_id;
    if not found or v_booking.customer_id <> v_uid then
      raise exception 'Booking not found.';
    end if;
    if v_booking.status <> 'completed' then
      raise exception 'Only completed bookings can be reviewed.';
    end if;
    if exists (select 1 from public.reviews where booking_id = p_booking_id) then
      raise exception 'You have already submitted feedback for this booking.';
    end if;
    v_svc_id := coalesce(v_svc_id, v_booking.service_id);
    if v_svc_name = '' then
      v_svc_name := coalesce(v_booking.service_name_snapshot, '');
    end if;
    if v_sty_name = '' then
      v_sty_name := coalesce(v_booking.stylist_name, '');
    end if;
  else
    if not exists (select 1 from public.bookings where customer_id = v_uid and status = 'completed') then
      raise exception 'You can submit feedback after completing a salon appointment.';
    end if;
  end if;

  select * into v_profile from public.profiles where id = v_uid;

  insert into public.reviews (
    booking_id, customer_id, customer_name, rating, comment,
    service_id, service_name, stylist_name, service_experience,
    stylist_rating, suggestions, approval_status, is_visible
  )
  values (
    p_booking_id,
    v_uid,
    coalesce(v_profile.full_name, 'Customer'),
    p_rating,
    trim(p_comment),
    v_svc_id,
    v_svc_name,
    v_sty_name,
    trim(coalesce(p_service_experience, '')),
    v_sty_rating,
    trim(coalesce(p_suggestions, '')),
    'pending',
    true
  )
  returning * into v_review;

  perform public.notify_admins(
    p_booking_id,
    'New Customer Review Pending',
    coalesce(v_profile.first_name, 'Customer') || ' left a ' || p_rating || '-star review awaiting approval.',
    'review_moderation'
  );

  return v_review;
end;
$$;
grant execute on function public.submit_booking_review(uuid, integer, text, uuid, text, text, text, integer, text) to authenticated;

create or replace function public.admin_moderate_review(
  p_review_id uuid,
  p_approval_status text,
  p_is_visible boolean default null,
  p_moderation_note text default null
)
returns public.reviews
language plpgsql
security definer
set search_path = public
as $$
declare
  v_clean_status text := lower(trim(coalesce(p_approval_status, '')));
  v_review public.reviews;
begin
  if not public.is_admin() then
    raise exception 'Admin access required.';
  end if;
  if v_clean_status not in ('pending', 'approved', 'rejected') then
    raise exception 'Invalid moderation status.';
  end if;

  update public.reviews set
    approval_status = v_clean_status,
    is_visible = coalesce(p_is_visible, case when v_clean_status = 'rejected' then false else is_visible end),
    moderation_note = nullif(trim(coalesce(p_moderation_note, '')), '')
  where id = p_review_id
  returning * into v_review;

  if not found then
    raise exception 'Review not found.';
  end if;

  perform public.log_admin_action(
    'moderate_review_' || v_clean_status,
    'reviews',
    p_review_id::text,
    jsonb_build_object('approval_status', v_clean_status, 'is_visible', v_review.is_visible)
  );

  return v_review;
end;
$$;
grant execute on function public.admin_moderate_review(uuid, text, boolean, text) to authenticated, service_role;

-- 4. Email Availability Check + Authoritative Email Sync (auth.users -> public.profiles)
create or replace function public.check_email_available(p_email text)
returns boolean
language plpgsql
security definer
set search_path = public, auth
as $$
declare
  v_clean text := lower(trim(coalesce(p_email, '')));
  v_uid uuid := auth.uid();
begin
  if v_clean = '' or v_clean !~ '^[^@\s]+@[^@\s]+\.[^@\s]+$' then
    return false;
  end if;
  if exists (
    select 1 from auth.users
    where lower(email) = v_clean
      and (v_uid is null or id <> v_uid)
  ) then
    return false;
  end if;
  if exists (
    select 1 from public.profiles
    where (lower(email) = v_clean or lower(auth_email) = v_clean)
      and (v_uid is null or id <> v_uid)
  ) then
    return false;
  end if;
  return true;
end;
$$;
grant execute on function public.check_email_available(text) to authenticated;

create or replace function public.sync_auth_email_to_profile()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
begin
  if new.email is distinct from old.email and coalesce(new.email, '') <> '' then
    update public.profiles
    set email = lower(new.email),
        auth_email = lower(new.email)
    where id = new.id;
  end if;
  return new;
end;
$$;

drop trigger if exists on_auth_user_email_updated on auth.users;
create trigger on_auth_user_email_updated
  after update of email on auth.users
  for each row execute function public.sync_auth_email_to_profile();

create or replace function public.sync_my_auth_email()
returns public.profiles
language plpgsql
security definer
set search_path = public, auth
as $$
declare
  v_uid uuid := auth.uid();
  v_email text;
  v_profile public.profiles;
begin
  if v_uid is null then
    raise exception 'Not authenticated.';
  end if;
  select email into v_email from auth.users where id = v_uid;
  if coalesce(v_email, '') <> '' then
    update public.profiles
    set email = lower(v_email),
        auth_email = lower(v_email)
    where id = v_uid
    returning * into v_profile;
  else
    select * into v_profile from public.profiles where id = v_uid;
  end if;
  return v_profile;
end;
$$;
grant execute on function public.sync_my_auth_email() to authenticated;

-- Refresh PostgREST schema cache immediately so tables and functions are visible right away
notify pgrst, 'reload schema';
