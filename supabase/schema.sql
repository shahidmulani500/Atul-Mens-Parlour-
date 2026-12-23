-- =============================================================================
-- ATUL SALOON — COMPLETE PRODUCTION SUPABASE SQL SCHEMA
-- Owner / Admin: Atul Tathe | Mobile: 9028502770 | Shop: Atul Saloon
-- Location: Daund, Pune, Maharashtra, Pin - 413801
-- Default UPI ID: shahidmulani500@oksbi | Timezone: Asia/Kolkata | Currency: ₹
-- =============================================================================
-- Run this ENTIRE script once in Supabase Dashboard -> SQL Editor -> New Query.
-- =============================================================================

-- 1. EXTENSIONS
create extension if not exists pgcrypto;
create extension if not exists btree_gist;

-- 2. PROFILES (role strictly defaults to 'customer' and cannot be escalated by users)
create table if not exists public.profiles (
  id uuid primary key references auth.users(id) on delete cascade,
  full_name text not null check (char_length(trim(full_name)) >= 2),
  first_name text not null,
  mobile text not null check (mobile ~ '^[6-9][0-9]{9}$'),
  email text not null,
  role text not null default 'customer' check (role in ('customer', 'admin')),
  theme_mode text not null default 'system' check (theme_mode in ('light', 'dark', 'system')),
  accent_color text not null default '#EE8E2E',
  notifications_enabled boolean not null default true,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

-- 3. SHOP SETTINGS (single row id = 1)
create table if not exists public.shop_settings (
  id integer primary key default 1 check (id = 1),
  shop_name text not null default 'Atul Saloon',
  owner_name text not null default 'Atul Tathe',
  owner_mobile text not null default '9028502770',
  upi_id text not null default 'shahidmulani500@oksbi',
  upi_payee_name text not null default 'Atul Saloon',
  timezone text not null default 'Asia/Kolkata',
  slot_interval_minutes integer not null default 30 check (slot_interval_minutes in (15, 20, 30, 45, 60)),
  cancellation_window_hours integer not null default 2 check (cancellation_window_hours >= 0 and cancellation_window_hours <= 72),
  address text not null default 'Daund, Pune, Maharashtra, Pin - 413801',
  updated_at timestamptz not null default now()
);

insert into public.shop_settings (id)
values (1)
on conflict (id) do nothing;

-- 4. WORKING HOURS (0 = Sunday, 1 = Monday ... 6 = Saturday)
create table if not exists public.working_hours (
  day_of_week integer primary key check (day_of_week between 0 and 6),
  day_name text not null,
  is_open boolean not null default true,
  open_time time not null default '09:00',
  close_time time not null default '21:00'
);

insert into public.working_hours (day_of_week, day_name, is_open, open_time, close_time) values
  (0, 'Sunday',    true,  '09:00', '21:00'),
  (1, 'Monday',    true,  '09:00', '21:00'),
  (2, 'Tuesday',   false, '09:00', '21:00'),
  (3, 'Wednesday', true,  '09:00', '21:00'),
  (4, 'Thursday',  true,  '09:00', '21:00'),
  (5, 'Friday',    true,  '09:00', '21:00'),
  (6, 'Saturday',  true,  '09:00', '21:30')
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
  category text not null check (category in ('Haircuts', 'Beard', 'Facial', 'Hair Colour', 'Spa', 'Combo')),
  description text not null default '',
  duration_minutes integer not null check (duration_minutes >= 10 and duration_minutes <= 240),
  price_inr integer not null check (price_inr >= 0),
  image_key text not null default 'haircut',
  is_popular boolean not null default false,
  is_active boolean not null default true,
  sort_order integer not null default 0,
  created_at timestamptz not null default now()
);

-- 7. OFFERS (editable by admin)
create table if not exists public.offers (
  id uuid primary key default gen_random_uuid(),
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

-- Prevent ANY overlapping pending or confirmed booking, even under simultaneous requests!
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

-- 11. NOTIFICATIONS (realtime in-app alerts)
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

-- 12. PUSH TOKENS (optional web/device push subscription registry)
create table if not exists public.push_tokens (
  id uuid primary key default gen_random_uuid(),
  user_id uuid not null references public.profiles(id) on delete cascade,
  platform text not null check (platform in ('android', 'ios', 'web')),
  token_or_subscription text not null,
  created_at timestamptz not null default now(),
  unique (user_id, token_or_subscription)
);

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
    where id = auth.uid() and role = 'admin'
  );
$$;

create or replace function public.extract_first_name(p_full_name text)
returns text
language sql
immutable
as $$
  select coalesce(nullif(split_part(trim(p_full_name), ' ', 1), ''), 'Guest');
$$;

-- Trigger: compute updated_at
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

-- Trigger: compute slot_range in Asia/Kolkata timezone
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

-- Trigger: auto-create profile with STRICT 'customer' role on signup
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = public
as $$
declare
  v_name text;
  v_mobile text;
begin
  v_name := coalesce(nullif(trim(new.raw_user_meta_data->>'full_name'), ''), split_part(new.email, '@', 1));
  v_mobile := coalesce(nullif(trim(new.raw_user_meta_data->>'mobile'), ''), '9000000000');
  if v_mobile !~ '^[6-9][0-9]{9}$' then
    v_mobile := '9000000000';
  end if;

  insert into public.profiles (id, full_name, first_name, mobile, email, role)
  values (
    new.id,
    v_name,
    public.extract_first_name(v_name),
    v_mobile,
    coalesce(new.email, ''),
    'customer' -- NEVER accept role from client metadata!
  )
  on conflict (id) do nothing;

  return new;
end;
$$;

drop trigger if exists on_auth_user_created on auth.users;
create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();

-- Trigger: prevent client-side privilege escalation of profiles.role
create or replace function public.prevent_role_escalation()
returns trigger
language plpgsql
as $$
begin
  if new.role is distinct from old.role then
    if current_setting('request.jwt.claim.role', true) is distinct from 'service_role'
       and current_user <> 'postgres' then
      raise exception 'Role cannot be changed by client requests.';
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

-- Trigger: automatically sync public SAFE slot_board table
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

-- Helper: notify all admins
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
  where role = 'admin';
end;
$$;

-- =============================================================================
-- SERVER-SIDE SECURE RPCs
-- =============================================================================

-- 1. Create booking securely (server calculates price, validates hours/past/conflicts!)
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
set search_path = public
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
  v_booking public.bookings;
begin
  if v_uid is null then
    raise exception 'Please sign in to book an appointment.';
  end if;

  select * into v_profile from public.profiles where id = v_uid;
  if not found then
    raise exception 'User profile not found.';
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
    raise exception 'Atul Saloon is closed on the selected day.';
  end if;

  if p_start_time < v_hours.open_time or v_end_time > v_hours.close_time then
    raise exception 'Selected slot is outside working hours.';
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

  -- Server-side discount calculation (never trust client price!)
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

  -- NEVER mark UPI as paid automatically!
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

  v_code := 'AT-' || upper(substr(encode(gen_random_bytes(4), 'hex'), 1, 6));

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
  exception when exclusion_violation then
    raise exception 'This time slot was just reserved by someone else. Please pick another free slot.';
  end;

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

-- 2. Admin: Create walk-in booking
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
set search_path = public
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
  v_code := 'WK-' || upper(substr(encode(gen_random_bytes(4), 'hex'), 1, 6));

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
  exception when exclusion_violation then
    raise exception 'That slot overlaps an existing booking.';
  end;

  insert into public.payments (
    booking_id, customer_id, customer_name, amount_inr, method, status,
    verified_by, verified_at
  ) values (
    v_booking.id, null, trim(p_customer_name), v_service.price_inr, v_booking.payment_method, v_pay_status,
    case when p_mark_paid then auth.uid() else null end,
    case when p_mark_paid then now() else null end
  );

  return v_booking;
end;
$$;

-- 3. Admin: Accept, Reject (with reason), Reschedule, Complete, or No-Show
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
      when 'confirmed' then 'Atul Saloon accepted your ' || v_booking.service_name_snapshot || ' on ' || to_char(v_booking.booking_date, 'DD Mon') || ' at ' || to_char(v_booking.start_time, 'HH12:MI AM') || '.'
      when 'rejected'  then 'Reason: ' || trim(p_reason)
      when 'completed' then 'Thank you for visiting Atul Saloon!'
      when 'no_show'   then 'You were marked as no-show for ' || v_booking.service_name_snapshot || '.'
      else 'Your booking ' || v_booking.booking_code || ' was cancelled.'
    end;
  end if;

  if v_booking.customer_id is not null then
    insert into public.notifications (recipient_id, recipient_role, booking_id, title, message, type)
    values (v_booking.customer_id, 'customer', v_booking.id, v_title, v_msg, 'status_update');
  end if;

  return v_booking;
end;
$$;

-- 4. Admin: Confirm UPI or mark Cash payment paid (never auto-marked!)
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
    values (v_payment.customer_id, 'customer', p_booking_id, 'Payment Confirmed', 'Your payment of ₹' || v_payment.amount_inr || ' has been verified by Atul Saloon.', 'payment');
  end if;

  return v_payment;
end;
$$;

-- 5. Customer: Cancel own booking (enforces cancellation window)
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

-- 6. Customer: Request reschedule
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

-- 7. Delete own account safely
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

-- Profiles: own read/update, admin read all
drop policy if exists profiles_select_own_or_admin on public.profiles;
create policy profiles_select_own_or_admin on public.profiles for select
  using (auth.uid() = id or public.is_admin());

drop policy if exists profiles_update_own on public.profiles;
create policy profiles_update_own on public.profiles for update
  using (auth.uid() = id) with check (auth.uid() = id);

-- Shop settings: public read, admin write
drop policy if exists shop_settings_read on public.shop_settings;
create policy shop_settings_read on public.shop_settings for select using (true);
drop policy if exists shop_settings_admin_write on public.shop_settings;
create policy shop_settings_admin_write on public.shop_settings for all
  using (public.is_admin()) with check (public.is_admin());

-- Working hours: public read, admin write
drop policy if exists working_hours_read on public.working_hours;
create policy working_hours_read on public.working_hours for select using (true);
drop policy if exists working_hours_admin_write on public.working_hours;
create policy working_hours_admin_write on public.working_hours for all
  using (public.is_admin()) with check (public.is_admin());

-- Holidays/blocked: public read, admin write
drop policy if exists holidays_read on public.holidays_blocked_slots;
create policy holidays_read on public.holidays_blocked_slots for select using (true);
drop policy if exists holidays_admin_write on public.holidays_blocked_slots;
create policy holidays_admin_write on public.holidays_blocked_slots for all
  using (public.is_admin()) with check (public.is_admin());

-- Services: public read active (admin all), admin write
drop policy if exists services_read on public.services;
create policy services_read on public.services for select
  using (is_active = true or public.is_admin());
drop policy if exists services_admin_write on public.services;
create policy services_admin_write on public.services for all
  using (public.is_admin()) with check (public.is_admin());

-- Offers: public read active (admin all), admin write
drop policy if exists offers_read on public.offers;
create policy offers_read on public.offers for select
  using (is_active = true or public.is_admin());
drop policy if exists offers_admin_write on public.offers;
create policy offers_admin_write on public.offers for all
  using (public.is_admin()) with check (public.is_admin());

-- Bookings: customer sees ONLY own, admin sees/updates all (inserts go through RPC!)
drop policy if exists bookings_select_own_or_admin on public.bookings;
create policy bookings_select_own_or_admin on public.bookings for select
  using (auth.uid() = customer_id or public.is_admin());
drop policy if exists bookings_admin_write on public.bookings;
create policy bookings_admin_write on public.bookings for all
  using (public.is_admin()) with check (public.is_admin());

-- Slot Board: SAFE PUBLIC READ ONLY (contains ONLY date, time, status, first_name)
drop policy if exists slot_board_public_read on public.slot_board;
create policy slot_board_public_read on public.slot_board for select using (true);

-- Payments: customer sees own, admin sees/writes all
drop policy if exists payments_select_own_or_admin on public.payments;
create policy payments_select_own_or_admin on public.payments for select
  using (auth.uid() = customer_id or public.is_admin());
drop policy if exists payments_admin_write on public.payments;
create policy payments_admin_write on public.payments for all
  using (public.is_admin()) with check (public.is_admin());

-- Notifications: only recipient reads/marks read
drop policy if exists notifications_select_own on public.notifications;
create policy notifications_select_own on public.notifications for select
  using (auth.uid() = recipient_id);
drop policy if exists notifications_update_own on public.notifications;
create policy notifications_update_own on public.notifications for update
  using (auth.uid() = recipient_id) with check (auth.uid() = recipient_id);

-- Push tokens: own rows only
drop policy if exists push_tokens_own on public.push_tokens;
create policy push_tokens_own on public.push_tokens for all
  using (auth.uid() = user_id) with check (auth.uid() = user_id);

-- =============================================================================
-- ENABLE REALTIME REPLICATION
-- =============================================================================
do $$
begin
  alter publication supabase_realtime add table public.slot_board;
exception when duplicate_object then null; end $$;
do $$
begin
  alter publication supabase_realtime add table public.bookings;
exception when duplicate_object then null; end $$;
do $$
begin
  alter publication supabase_realtime add table public.notifications;
exception when duplicate_object then null; end $$;
do $$
begin
  alter publication supabase_realtime add table public.services;
exception when duplicate_object then null; end $$;
do $$
begin
  alter publication supabase_realtime add table public.offers;
exception when duplicate_object then null; end $$;

-- =============================================================================
-- SAMPLE SERVICES & OFFERS FOR ATUL SALOON (editable by admin)
-- =============================================================================
insert into public.services (name, category, description, duration_minutes, price_inr, image_key, is_popular, sort_order)
select * from (values
  ('Classic Haircut',        'Haircuts',    'Precision scissor & clipper cut tailored to your face shape with wash.', 30, 150, 'haircut', true, 1),
  ('High Taper Fade',        'Haircuts',    'Sharp skin-blended taper fade finished with matte styling paste.',      40, 220, 'haircut', true, 2),
  ('Royal Beard Trim',       'Beard',       'Hot towel beard sculpting, cheek razor line-up & nourishing beard oil.', 25, 120, 'beard',   true, 3),
  ('Clean Shave & Towel',    'Beard',       'Traditional warm lather straight-razor shave with soothing balm.',       25, 100, 'beard',   false, 4),
  ('Gold Glow Facial',       'Facial',      'Deep cleanse, gentle scrub, steam, relaxing massage & brightening pack.', 45, 550, 'facial',  true, 5),
  ('Charcoal D-Tan Cleanup', 'Facial',      'Removes sun tan and excess oil for instant fresh skin tone.',            30, 350, 'facial',  false, 6),
  ('Hair Colour & Rinse',    'Hair Colour', 'Ammonia-free natural black or brown global hair colouring.',             45, 450, 'offer',   false, 7),
  ('Relaxing Head Spa',      'Spa',         'Aromatic oil massage & steam therapy to relieve stress.',                30, 300, 'facial',  false, 8),
  ('Cut + Beard Combo',      'Combo',       'Complete signature haircut paired with sharp beard grooming.',           55, 250, 'offer',   true, 9)
) as v(name, category, description, duration_minutes, price_inr, image_key, is_popular, sort_order)
where not exists (select 1 from public.services);

insert into public.offers (title, subtitle, discount_percent, valid_from, valid_to, is_active)
select 'Festive Grooming Offer', 'Flat 20% off on Haircut, Beard & Facial combos', 20, current_date, current_date + interval '45 days', true
where not exists (select 1 from public.offers);

-- =============================================================================
-- ASSIGN ATUL TATHE AS ADMIN (run AFTER Atul signs up in the app!):
-- =============================================================================
-- UPDATE public.profiles
-- SET role = 'admin'
-- WHERE email = 'atul@example.com';   -- <-- Replace with Atul's signed-up email
-- =============================================================================
