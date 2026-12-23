# Atul Saloon — Personalized Website

Complete, offline-ready, installable web version of the **Atul Saloon** Android app (Owner: **Atul Tathe** · Mobile: **9028502770** · **Daund, Pune, Maharashtra, Pin - 413801**).

## Run on Localhost

Open a terminal inside this `web/` folder and run **one** of these commands:

- **Python 3:** `python3 -m http.server 8000`
- **Node.js:** `npx serve -l 8000 .`
- **macOS/Linux script:** `bash start-localhost.sh`

Then open **`http://localhost:8000`** in your browser.

## Demo Accounts (Testing only)

- **Customer:** `rohan@atulsalon.test` / `User@123`
- **Admin:** `admin@atulsalon.test` / `Admin@123`

## Features Included

- Full 39-service menu & exact ₹ prices, **ATUL20** (20% off Haircut + Beard Combo), and **Full Menu** toggle
- Real Google Pay QR (`assets/gpay_qr_code.png`) & UPI ID (`shahidmulani500@oksbi`) with manual UTR verification
- Privacy-safe Live Slot Board (Free / Pending / Booked + customer first name only)
- Full overlap prevention, closing-time checks, past-slot checks, and blocked holiday/time rules
- Customer Bookings (cancel & reschedule request), Notifications, Profile, Light/Dark theme, Accent color picker
- Separate Admin Panel (Dashboard KPIs, Accept/Reject/Reschedule/Complete/No-Show, Walk-Ins, Services, Offers, Working Hours & Blocks, Shop Settings, Customers & Payment Ledger)
- Clean repository layer in `data.js` (`authRepo`, `serviceRepo`, `bookingRepo`, `notificationRepo`, `settingsRepo`) so Supabase can swap in later without changing screens.
