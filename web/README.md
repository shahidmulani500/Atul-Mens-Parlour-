# Atul Salon — Web App & Capacitor Play Store Packaging

Production booking web app and Capacitor Android wrapper for **Atul Salon** (Owner: **Atul Tathe** · Mobile: **9028502770** · **Daund, Pune, Maharashtra, Pin - 413801**).

## Run on Localhost

Open a terminal inside this `web/` folder and run one of these commands:

- **Python 3:** `python3 -m http.server 8000`
- **Node.js:** `npx serve -l 8000 .`
- **macOS/Linux script:** `bash start-localhost.sh`

Then open **`http://localhost:8000`** in your browser.

## Features Included

- Exact 35-service menu across 7 categories (`Hair cut`, `Beard`, `Massage`, `Hair spa`, `Face Mask`, `Hair Color`, `Facial`)
- English, Marathi, and Hindi language selection on first launch and in Profile & Settings
- Alabaster Light & Pitch-Black (`#000000` / `#121212` / Gold `#D49A3A`) Dark themes + System mode
- Real Google Pay QR (`assets/gpay_qr_code.png`) & UPI ID (`shahidmulani500@oksbi`) with manual UTR verification and Cash at Shop
- Privacy-safe Live Slot Board (Available / Pending / Booked + customer first name only)
- Admin Portal (`Atul2026` username login via Supabase Auth): bookings, walk-ins, WhatsApp/SMS alerts, services, banners/offers, working hours, holidays, shop contact/UPI, and EN/MR/HI app text overrides
- Google Play compliance pages (`privacy.html`, `delete-account.html`) and Capacitor Android config (`PLAY_STORE_GUIDE.md`)

## Connect to Supabase (`vhvjedixzuwscenohveo`)

See `PLAY_STORE_GUIDE.md` for full Supabase SQL setup, `Atul2026` admin promotion, Firebase Cloud Messaging setup, Capacitor Android packaging (target API 36), and signed `.aab` Play Store release instructions.
