# Atul Salon — Supabase, Firebase Sync/Push & Google Play Release Guide

Follow these steps to configure Supabase Auth, Edge Functions, Firebase Firestore sync & FCM push, and generate a signed Android App Bundle (`.aab`) targeting **Android API Level 36** for Google Play.

---

## Stage 1: Supabase Database Setup (`vhvjedixzuwscenohveo`)

1. Open your Supabase project (`Atul-Mens-Parlour`, ID: `vhvjedixzuwscenohveo`) → **SQL Editor**.
2. Paste and run the entire script in `supabase/schema.sql`.
   - Creates `profiles` (unique mobile number, no OTP gate, `is_blocked`), `shop_settings` (`Hutatma Chowk, Daund, Pune - 413801`, `whatsapp_number` / `admin_alert_mobile = '9890717399'`), `working_hours`, `holidays_blocked_slots`, `services`, `offers`, `stylists`, `gallery_photos`, `reviews` (completed-booking only RPC), `bookings`, `payments`, `notifications`, `push_tokens`, `slot_board`, `auth_rate_limits`, `admin_audit_logs`, `firestore_sync_queue`, and `app_error_logs`.
   - Row Level Security (RLS), unique mobile index, max 2 `pending` bookings per user, and Realtime publications are enabled automatically.
3. In **Authentication → Providers → Email**:
   - Keep Email provider **enabled**.
   - Turn **Confirm email** **OFF** (registration works immediately without email verification).
   - Set **Minimum password length** to **8**.
4. Configure **Authentication → URL Configuration** (required for **Forgot Password** links on web and Android):
   - **Site URL:** `https://<your-domain>`
   - **Redirect URLs (add all 4):**
     - `atulsalon://reset-password`
     - `https://<your-domain>/`
     - `https://<your-domain>/index.html`
     - `https://<your-domain>/reset-password`
5. Create your Admin user in **Authentication → Users → Add User**:
   - Use any email you own and set a password of **at least 8 characters** directly in the Supabase Dashboard (never put any password in code, SQL, or Firestore).
6. Promote that user to **Atul2026** admin in the SQL Editor (replace `<ADMIN_EMAIL>`):
   ```sql
   UPDATE public.profiles
   SET role = 'admin',
       username = 'Atul2026',
       full_name = 'Atul Tathe',
       mobile = '9028502770'
   WHERE lower(email) = lower('<ADMIN_EMAIL>');
   ```
   After this, sign in on the **Admin** tab using username **`Atul2026`** and your password (inputs always open blank).

---

## Stage 2: Deploy Supabase Edge Functions & Secrets

Run these commands from the project root:

```bash
supabase functions deploy mobile-login --project-ref vhvjedixzuwscenohveo
supabase functions deploy sync-to-firestore --project-ref vhvjedixzuwscenohveo
supabase functions deploy send-reminders --project-ref vhvjedixzuwscenohveo
supabase functions deploy daily-backup --project-ref vhvjedixzuwscenohveo
supabase functions deploy send-fcm-push --project-ref vhvjedixzuwscenohveo
```

Set required server-side secrets (never put `service_role` or service account keys in client code):

```bash
supabase secrets set FIREBASE_PROJECT_ID='<your-firebase-project-id>' --project-ref vhvjedixzuwscenohveo
supabase secrets set FIREBASE_SERVICE_ACCOUNT_JSON='<paste-service-account-json>' --project-ref vhvjedixzuwscenohveo
```

Optional scheduled triggers (Supabase **Database → Cron / Scheduled Functions**):
- Call `sync-to-firestore` every minute (drains `firestore_sync_queue` with retry backoff).
- Call `send-reminders` every 5 minutes (15-min admin & 1-hr customer push reminders).
- Call `daily-backup` once daily (exports JSON snapshot).

---

## Stage 3: Firebase Firestore Rules & FCM Setup

1. Open [Firebase Console](https://console.firebase.google.com/) and create/select your project for **Atul Salon**.
2. Enable **Cloud Firestore** and deploy `firestore.rules` (strict server-synced read rules; clients cannot write passwords or tamper with bookings).
   ```bash
   firebase deploy --only firestore:rules
   ```
3. Add an Android app with package name **`com.aistudio.atulsalon.kqmztx`**.
4. Download **`google-services.json`** (for **FCM push notifications only** — Phone Auth OTP is completely removed) and place it in:
   - Native Android: `app/google-services.json`
   - Capacitor Android wrapper (after Stage 4): `web/android/app/google-services.json`
5. Generate a Service Account JSON key under **Project Settings → Service Accounts** and save it as `FIREBASE_SERVICE_ACCOUNT_JSON` in Supabase secrets (Stage 2).

---

## Stage 4: Build & Package with Capacitor (Target API 36)

From `/web/`:

```bash
cd web
npm install
npx cap add android
npx cap sync android
```

1. Open `web/android/variables.gradle` and verify:
   ```groovy
   minSdkVersion = 24
   compileSdkVersion = 36
   targetSdkVersion = 36
   ```
2. Copy icons & splash into `web/android/app/src/main/res/`.
3. Verify `web/android/app/src/main/AndroidManifest.xml` declares only the minimal required permissions:
   - `android.permission.INTERNET`
   - `android.permission.ACCESS_NETWORK_STATE`
   - `android.permission.POST_NOTIFICATIONS`
   - `android.permission.USE_BIOMETRIC`
4. Run `npx cap sync android`.

---

## Stage 5: Upload Keystore & Signed `.aab`

```bash
keytool -genkey -v -keystore atul-salon-upload.jks \
  -alias atul-salon -keyalg RSA -keysize 2048 -validity 10000
```

Configure `signingConfigs.release` in `android/app/build.gradle`, then build:

```bash
cd web/android
./gradlew bundleRelease
```

Signed output: `web/android/app/build/outputs/bundle/release/app-release.aab`

---

## Stage 6: Google Play Console Checklist

- **Target API:** API 36 verified.
- **Privacy Policy URL:** `https://<your-domain>/privacy.html`
- **Terms URL:** `https://<your-domain>/terms.html`
- **Cancellation Policy URL:** `https://<your-domain>/cancellation.html`
- **Help URL:** `https://<your-domain>/help.html`
- **Account Deletion URL:** `https://<your-domain>/delete-account.html`
- **In-App Deletion:** **Profile & Settings → Delete Account**
