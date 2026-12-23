# Atul Saloon — Supabase SQL Schema & Production Setup Guide

## 1. Complete Supabase SQL Script

Run this entire script once in your Supabase project's **SQL Editor**. It creates all tables, constraints, triggers, anti-double-booking exclusion rules (`Asia/Kolkata`), the privacy-safe `slot_board_public` table, Row Level Security (RLS) policies, Realtime publications, and editable sample services.

```sql
-- ============================================================================
-- ATUL SALOON — PRODUCTION DATABASE SCHEMA (SUPABASE / POSTGRESQL)
-- Timezone: Asia/Kolkata | Currency: INR (₹)
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- ----------------------------------------------------------------------------
-- 1. PROFILES (Customers + Admin; role is NEVER selectable at sign-up)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.profiles (
  id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
  full_name TEXT NOT NULL CHECK (char_length(trim(full_name)) >= 2),
  first_name TEXT GENERATED ALWAYS AS (split_part(trim(full_name), ' ', 1)) STORED,
  mobile TEXT NOT NULL UNIQUE CHECK (mobile ~ '^[0-9]{10}$'),
  email TEXT,
  role TEXT NOT NULL DEFAULT 'customer' CHECK (role IN ('customer', 'admin')),
  theme_preference TEXT NOT NULL DEFAULT 'system' CHECK (theme_preference IN ('light', 'dark', 'system')),
  accent_color TEXT NOT NULL DEFAULT '#EE8E2E',
  notifications_enabled BOOLEAN NOT NULL DEFAULT true,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Helper: check if current user is admin
CREATE OR REPLACE FUNCTION public.is_admin()
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public
AS $$
  SELECT EXISTS (
    SELECT 1 FROM public.profiles
    WHERE id = auth.uid() AND role = 'admin'
  );
$$;

-- Trigger: auto-create customer profile on auth.users sign-up (force role='customer')
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  INSERT INTO public.profiles (id, full_name, mobile, email, role)
  VALUES (
    NEW.id,
    COALESCE(NULLIF(trim(NEW.raw_user_meta_data->>'full_name'), ''), 'Guest'),
    COALESCE(NULLIF(trim(NEW.raw_user_meta_data->>'mobile'), ''), substring(NEW.id::text, 1, 10)),
    NEW.email,
    'customer' -- Always customer; admin is assigned via SQL only
  );
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
  AFTER INSERT ON auth.users
  FOR EACH ROW EXECUTE FUNCTION public.handle_new_user();

-- Prevent customers from escalating their own role
CREATE OR REPLACE FUNCTION public.prevent_role_escalation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
  IF NEW.role IS DISTINCT FROM OLD.role AND NOT public.is_admin() THEN
    RAISE EXCEPTION 'Only an administrator can change user roles.';
  END IF;
  NEW.updated_at = now();
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_prevent_role_escalation ON public.profiles;
CREATE TRIGGER trg_prevent_role_escalation
  BEFORE UPDATE ON public.profiles
  FOR EACH ROW EXECUTE FUNCTION public.prevent_role_escalation();

-- ----------------------------------------------------------------------------
-- 2. SHOP SETTINGS (Single-row configuration)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.shop_settings (
  id INT PRIMARY KEY DEFAULT 1 CHECK (id = 1),
  shop_name TEXT NOT NULL DEFAULT 'Atul Saloon',
  owner_name TEXT NOT NULL DEFAULT 'Atul Tathe',
  mobile TEXT NOT NULL DEFAULT '9028502770',
  upi_id TEXT NOT NULL DEFAULT '9028502770@upi',
  slot_interval_minutes INT NOT NULL DEFAULT 30 CHECK (slot_interval_minutes IN (15, 20, 30, 45, 60)),
  cancellation_notice_hours INT NOT NULL DEFAULT 2 CHECK (cancellation_notice_hours >= 0),
  working_hours JSONB NOT NULL DEFAULT '{
    "mon": {"open": "09:00", "close": "21:00", "closed": false},
    "tue": {"open": "09:00", "close": "21:00", "closed": false},
    "wed": {"open": "09:00", "close": "21:00", "closed": false},
    "thu": {"open": "09:00", "close": "21:00", "closed": false},
    "fri": {"open": "09:00", "close": "21:00", "closed": false},
    "sat": {"open": "09:00", "close": "21:30", "closed": false},
    "sun": {"open": "09:00", "close": "21:30", "closed": false}
  }'::jsonb,
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO public.shop_settings (id) VALUES (1) ON CONFLICT (id) DO NOTHING;

-- ----------------------------------------------------------------------------
-- 3. SERVICES & OFFERS
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.services (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  name TEXT NOT NULL,
  category TEXT NOT NULL CHECK (category IN ('Haircut', 'Beard & Shave', 'Facial & Skin', 'Hair Spa & Color', 'Packages')),
  description TEXT NOT NULL DEFAULT '',
  duration_minutes INT NOT NULL CHECK (duration_minutes >= 10 AND duration_minutes <= 240),
  price_inr INT NOT NULL CHECK (price_inr >= 0),
  is_popular BOOLEAN NOT NULL DEFAULT false,
  is_active BOOLEAN NOT NULL DEFAULT true,
  sort_order INT NOT NULL DEFAULT 0,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.offers (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  title TEXT NOT NULL,
  subtitle TEXT NOT NULL DEFAULT '',
  code TEXT UNIQUE,
  discount_percent INT CHECK (discount_percent BETWEEN 1 AND 90),
  flat_discount_inr INT CHECK (flat_discount_inr >= 0),
  valid_until DATE,
  is_active BOOLEAN NOT NULL DEFAULT true,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ----------------------------------------------------------------------------
-- 4. HOLIDAYS & BLOCKED TIME
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.blocked_times (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  block_date DATE NOT NULL,
  is_full_day BOOLEAN NOT NULL DEFAULT false,
  start_time TIME,
  end_time TIME,
  reason TEXT NOT NULL DEFAULT 'Unavailable',
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (is_full_day OR (start_time IS NOT NULL AND end_time IS NOT NULL AND end_time > start_time))
);

-- ----------------------------------------------------------------------------
-- 5. BOOKINGS (With DB-level overlap prevention & server-side price calc)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.bookings (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  customer_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
  is_walk_in BOOLEAN NOT NULL DEFAULT false,
  walk_in_name TEXT,
  walk_in_mobile TEXT,
  service_id UUID NOT NULL REFERENCES public.services(id) ON DELETE RESTRICT,
  offer_id UUID REFERENCES public.offers(id) ON DELETE SET NULL,
  booking_date DATE NOT NULL,
  start_time TIME NOT NULL,
  end_time TIME NOT NULL,
  slot_range TSTZRANGE NOT NULL,
  status TEXT NOT NULL DEFAULT 'pending'
    CHECK (status IN ('pending', 'accepted', 'rejected', 'reschedule_requested', 'completed', 'cancelled', 'no_show')),
  rejection_reason TEXT,
  reschedule_requested_date DATE,
  reschedule_requested_time TIME,
  price_inr INT NOT NULL CHECK (price_inr >= 0),
  discount_inr INT NOT NULL DEFAULT 0 CHECK (discount_inr >= 0),
  final_amount_inr INT NOT NULL CHECK (final_amount_inr >= 0),
  payment_method TEXT NOT NULL CHECK (payment_method IN ('cash', 'upi')),
  payment_status TEXT NOT NULL DEFAULT 'unpaid'
    CHECK (payment_status IN ('unpaid', 'verification_pending', 'paid')),
  utr_reference TEXT,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT no_overlapping_active_bookings
    EXCLUDE USING gist (slot_range WITH &&)
    WHERE (status IN ('pending', 'accepted', 'reschedule_requested'))
);

-- Trigger: compute end_time, slot_range (Asia/Kolkata), prevent past bookings, and calculate price from DB
CREATE OR REPLACE FUNCTION public.prepare_booking()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_duration INT;
  v_price INT;
  v_discount INT := 0;
  v_offer RECORD;
  v_start_ts TIMESTAMPTZ;
  v_end_ts TIMESTAMPTZ;
BEGIN
  SELECT duration_minutes, price_inr INTO v_duration, v_price
  FROM public.services WHERE id = NEW.service_id AND is_active = true;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'Selected service is unavailable.';
  END IF;

  v_start_ts := ((NEW.booking_date + NEW.start_time) AT TIME ZONE 'Asia/Kolkata');
  v_end_ts := v_start_ts + make_interval(mins => v_duration);

  IF TG_OP = 'INSERT' AND v_start_ts <= now() THEN
    RAISE EXCEPTION 'Cannot book a slot in the past.';
  END IF;

  NEW.end_time := (v_end_ts AT TIME ZONE 'Asia/Kolkata')::TIME;
  NEW.slot_range := tstzrange(v_start_ts, v_end_ts, '[)');

  IF NEW.offer_id IS NOT NULL THEN
    SELECT * INTO v_offer FROM public.offers
    WHERE id = NEW.offer_id AND is_active = true AND (valid_until IS NULL OR valid_until >= NEW.booking_date);
    IF FOUND THEN
      IF v_offer.discount_percent IS NOT NULL THEN
        v_discount := floor(v_price * v_offer.discount_percent / 100.0);
      ELSIF v_offer.flat_discount_inr IS NOT NULL THEN
        v_discount := LEAST(v_price, v_offer.flat_discount_inr);
      END IF;
    END IF;
  END IF;

  NEW.price_inr := v_price;
  NEW.discount_inr := v_discount;
  NEW.final_amount_inr := GREATEST(0, v_price - v_discount);

  -- UPI payments NEVER auto-mark as paid
  IF NEW.payment_method = 'upi' AND NEW.utr_reference IS NOT NULL AND length(trim(NEW.utr_reference)) > 0 THEN
    IF NEW.payment_status = 'unpaid' THEN
      NEW.payment_status := 'verification_pending';
    END IF;
  END IF;

  NEW.updated_at := now();
  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_prepare_booking ON public.bookings;
CREATE TRIGGER trg_prepare_booking
  BEFORE INSERT OR UPDATE OF service_id, offer_id, booking_date, start_time, utr_reference
  ON public.bookings
  FOR EACH ROW EXECUTE FUNCTION public.prepare_booking();

-- ----------------------------------------------------------------------------
-- 6. SAFE PUBLIC SLOT BOARD TABLE (Date, Time, Status, First Name ONLY)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.slot_board_public (
  booking_id UUID PRIMARY KEY REFERENCES public.bookings(id) ON DELETE CASCADE,
  booking_date DATE NOT NULL,
  start_time TIME NOT NULL,
  end_time TIME NOT NULL,
  status TEXT NOT NULL CHECK (status IN ('pending', 'booked')),
  first_name TEXT NOT NULL
);

CREATE OR REPLACE FUNCTION public.sync_slot_board()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
  v_first_name TEXT := 'Guest';
  v_board_status TEXT;
BEGIN
  IF TG_OP = 'DELETE' OR NEW.status IN ('rejected', 'cancelled', 'no_show') THEN
    DELETE FROM public.slot_board_public WHERE booking_id = COALESCE(NEW.id, OLD.id);
    RETURN COALESCE(NEW, OLD);
  END IF;

  IF NEW.is_walk_in THEN
    v_first_name := COALESCE(NULLIF(split_part(trim(NEW.walk_in_name), ' ', 1), ''), 'Walk-in');
  ELSIF NEW.customer_id IS NOT NULL THEN
    SELECT first_name INTO v_first_name FROM public.profiles WHERE id = NEW.customer_id;
    v_first_name := COALESCE(v_first_name, 'Guest');
  END IF;

  v_board_status := CASE WHEN NEW.status = 'pending' THEN 'pending' ELSE 'booked' END;

  INSERT INTO public.slot_board_public (booking_id, booking_date, start_time, end_time, status, first_name)
  VALUES (NEW.id, NEW.booking_date, NEW.start_time, NEW.end_time, v_board_status, v_first_name)
  ON CONFLICT (booking_id) DO UPDATE SET
    booking_date = EXCLUDED.booking_date,
    start_time = EXCLUDED.start_time,
    end_time = EXCLUDED.end_time,
    status = EXCLUDED.status,
    first_name = EXCLUDED.first_name;

  RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_sync_slot_board ON public.bookings;
CREATE TRIGGER trg_sync_slot_board
  AFTER INSERT OR UPDATE OR DELETE ON public.bookings
  FOR EACH ROW EXECUTE FUNCTION public.sync_slot_board();

-- ----------------------------------------------------------------------------
-- 7. NOTIFICATIONS & WEB PUSH SUBSCRIPTIONS
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.notifications (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  booking_id UUID REFERENCES public.bookings(id) ON DELETE CASCADE,
  title TEXT NOT NULL,
  body TEXT NOT NULL,
  is_read BOOLEAN NOT NULL DEFAULT false,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS public.push_subscriptions (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
  endpoint TEXT NOT NULL UNIQUE,
  p256dh TEXT NOT NULL,
  auth TEXT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ----------------------------------------------------------------------------
-- 8. ROW LEVEL SECURITY (RLS) POLICIES
-- ----------------------------------------------------------------------------
ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.shop_settings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.services ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.offers ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.blocked_times ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.bookings ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.slot_board_public ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.push_subscriptions ENABLE ROW LEVEL SECURITY;

-- Profiles
CREATE POLICY "Users read own profile or admin reads all"
  ON public.profiles FOR SELECT USING (auth.uid() = id OR public.is_admin());
CREATE POLICY "Users update own profile"
  ON public.profiles FOR UPDATE USING (auth.uid() = id) WITH CHECK (auth.uid() = id);
CREATE POLICY "Users delete own profile"
  ON public.profiles FOR DELETE USING (auth.uid() = id);

-- Shop Settings, Services, Offers, Blocked Times
CREATE POLICY "Public read shop settings" ON public.shop_settings FOR SELECT USING (true);
CREATE POLICY "Admin update shop settings" ON public.shop_settings FOR ALL USING (public.is_admin());

CREATE POLICY "Public read active services" ON public.services FOR SELECT USING (is_active = true OR public.is_admin());
CREATE POLICY "Admin manage services" ON public.services FOR ALL USING (public.is_admin());

CREATE POLICY "Public read active offers" ON public.offers FOR SELECT USING (is_active = true OR public.is_admin());
CREATE POLICY "Admin manage offers" ON public.offers FOR ALL USING (public.is_admin());

CREATE POLICY "Public read blocked times" ON public.blocked_times FOR SELECT USING (true);
CREATE POLICY "Admin manage blocked times" ON public.blocked_times FOR ALL USING (public.is_admin());

-- Bookings (Strict: customers see ONLY their own bookings)
CREATE POLICY "Customer reads own bookings or admin reads all"
  ON public.bookings FOR SELECT USING (auth.uid() = customer_id OR public.is_admin());
CREATE POLICY "Customer creates own booking or admin creates any"
  ON public.bookings FOR INSERT WITH CHECK (auth.uid() = customer_id OR public.is_admin());
CREATE POLICY "Customer updates own booking or admin updates any"
  ON public.bookings FOR UPDATE USING (auth.uid() = customer_id OR public.is_admin());

-- Safe Slot Board (Public read-only; no mobile, email, or payment fields exist here)
CREATE POLICY "Anyone can view safe slot board"
  ON public.slot_board_public FOR SELECT USING (true);

-- Notifications & Push Subscriptions
CREATE POLICY "User reads own notifications" ON public.notifications FOR SELECT USING (auth.uid() = user_id);
CREATE POLICY "User updates own notifications" ON public.notifications FOR UPDATE USING (auth.uid() = user_id);
CREATE POLICY "User manages own push subscriptions" ON public.push_subscriptions FOR ALL USING (auth.uid() = user_id);

-- ----------------------------------------------------------------------------
-- 9. REALTIME & SAMPLE DATA
-- ----------------------------------------------------------------------------
ALTER PUBLICATION supabase_realtime ADD TABLE public.bookings, public.slot_board_public, public.notifications;

INSERT INTO public.services (name, category, description, duration_minutes, price_inr, is_popular, sort_order)
VALUES
  ('Signature Haircut & Styling', 'Haircut', 'Precision cut, wash, and blow-dry finish', 30, 150, true, 1),
  ('Beard Trim & Hot Towel Shave', 'Beard & Shave', 'Crisp razor line-up with soothing hot towel', 20, 100, true, 2),
  ('Haircut + Beard Combo', 'Packages', 'Complete grooming session with hair wash', 45, 220, true, 3),
  ('De-Tan Charcoal Facial', 'Facial & Skin', 'Deep pore cleanse and brightening mask', 45, 350, false, 4),
  ('Keratin Hair Spa', 'Hair Spa & Color', 'Nourishing steam treatment for smooth hair', 45, 450, false, 5)
ON CONFLICT DO NOTHING;

INSERT INTO public.offers (title, subtitle, code, discount_percent, is_active)
VALUES
  ('First Visit Special', '20% off on Haircut + Beard Combo', 'ATUL20', 20, true)
ON CONFLICT (code) DO NOTHING;
```

---

## 2. Step-by-Step Setup, Secrets, Admin Account & Deploy

1. **Create Supabase Project**
   - Go to [supabase.com](https://supabase.com), create a new project in **Mumbai (`ap-south-1`)** for lowest latency in India.
   - Open **SQL Editor**, paste the entire SQL script above, and click **Run**.
   - Under **Authentication → Providers → Email**, ensure Email/Password sign-up is enabled.

2. **Add Secrets (Never expose `SERVICE_ROLE_KEY` to the browser)**
   - Client `.env` (Vite/React):
     - `VITE_SUPABASE_URL=https://<your-project>.supabase.co`
     - `VITE_SUPABASE_ANON_KEY=<your-anon-key>`
     - `VITE_VAPID_PUBLIC_KEY=<generated-vapid-public-key>`
   - Server Secrets (Node.js / Express):
     - `SUPABASE_URL=https://<your-project>.supabase.co`
     - `SUPABASE_SERVICE_ROLE_KEY=<your-service-role-key>`
     - `VAPID_PUBLIC_KEY=<generated-vapid-public-key>`
     - `VAPID_PRIVATE_KEY=<generated-vapid-private-key>`
     - `PORT=3000`
   - Generate VAPID keys once with: `npx web-push generate-vapid-keys`

3. **Create Atul's Admin Account**
   - Sign up normally in the app using Atul Tathe's email and mobile (`9028502770`).
   - Then run this single SQL command in Supabase SQL Editor:
     ```sql
     UPDATE public.profiles
     SET role = 'admin'
     WHERE mobile = '9028502770';
     ```

4. **Deploy & iOS/Android PWA**
   - Deploy the Node.js + React build to **Render**, **Railway**, or **Fly.io** with the server secrets configured in the dashboard.
   - On **Android**, Chrome prompts **"Install Atul Saloon"** automatically.
   - On **iOS (Safari)**, tap **Share → Add to Home Screen**; web push notifications activate automatically once opened from the Home Screen icon.
