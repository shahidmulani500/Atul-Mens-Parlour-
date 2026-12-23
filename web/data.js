/* Atul Saloon — Local Data Layer & Repository Interfaces
 * Designed so Supabase can replace local repositories without changing screens.
 */
(function (global) {
  'use strict';

  const STORAGE_KEY = 'atul_saloon_web_db_v1';
  const SESSION_KEY = 'atul_saloon_web_session_v1';
  const PREFS_KEY = 'atul_saloon_web_prefs_v1';

  const DEMO_ADMIN_EMAIL = 'admin@atulsalon.test';
  const DEMO_ADMIN_PASS = 'Admin@123';
  const DEMO_CUSTOMER_EMAIL = 'rohan@atulsalon.test';
  const DEMO_CUSTOMER_PASS = 'User@123';
  const ADMIN_ID = 'user-admin-atul';
  const DEMO_CUSTOMER_ID = 'user-cust-rohan';

  const ACCENT_PRESETS = [
    { name: 'Warm Gold', light: '#B87D24', dark: '#D49A3A', hoverLight: '#9E681A', hoverDark: '#E0AB50' },
    { name: 'Copper', light: '#B05232', dark: '#DE7A58', hoverLight: '#944226', hoverDark: '#E89072' },
    { name: 'Emerald', light: '#246B4D', dark: '#4BB386', hoverLight: '#1B523B', hoverDark: '#63C49A' },
    { name: 'Royal Slate', light: '#345482', dark: '#6D94CC', hoverLight: '#284266', hoverDark: '#86A9DA' },
    { name: 'Velvet Rose', light: '#9E3F58', dark: '#D97590', hoverLight: '#7E3145', hoverDark: '#E590A7' }
  ];

  // ---- Time & Validation Helpers (Asia/Kolkata) ----

  function getIstNowParts() {
    const fmt = new Intl.DateTimeFormat('en-CA', {
      timeZone: 'Asia/Kolkata',
      year: 'numeric',
      month: '2-digit',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      hour12: false
    });
    const parts = {};
    fmt.formatToParts(new Date()).forEach((p) => { parts[p.type] = p.value; });
    const h = parts.hour === '24' ? 0 : parseInt(parts.hour, 10);
    const m = parseInt(parts.minute, 10);
    return {
      isoDate: `${parts.year}-${parts.month}-${parts.day}`,
      minutes: h * 60 + m
    };
  }

  function todayIso() {
    return getIstNowParts().isoDate;
  }

  function addDaysIso(baseIso, days) {
    const [y, m, d] = baseIso.split('-').map(Number);
    const dt = new Date(Date.UTC(y, m - 1, d + days));
    return dt.toISOString().slice(0, 10);
  }

  function dayOfWeekIndex(iso) {
    const [y, m, d] = iso.split('-').map(Number);
    return new Date(Date.UTC(y, m - 1, d)).getUTCDay();
  }

  function upcomingDateChips(count = 14) {
    const today = todayIso();
    const dayNames = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
    const monthNames = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
    const chips = [];
    for (let i = 0; i < count; i++) {
      const iso = addDaysIso(today, i);
      const [y, m, d] = iso.split('-').map(Number);
      const dow = new Date(Date.UTC(y, m - 1, d)).getUTCDay();
      chips.push({
        isoDate: iso,
        topLabel: i === 0 ? 'Today' : i === 1 ? 'Tmrw' : dayNames[dow],
        bottomLabel: `${d} ${monthNames[m - 1]}`
      });
    }
    return chips;
  }

  function friendlyDate(iso) {
    if (!iso) return '';
    const today = todayIso();
    if (iso === today) return 'Today';
    if (iso === addDaysIso(today, 1)) return 'Tomorrow';
    const [y, m, d] = iso.split('-').map(Number);
    const dayNames = ['Sun', 'Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat'];
    const monthNames = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
    const dow = new Date(Date.UTC(y, m - 1, d)).getUTCDay();
    return `${dayNames[dow]}, ${d} ${monthNames[m - 1]}`;
  }

  function timeToMinutes(t) {
    const [hh, mm] = String(t || '09:00').split(':').map(Number);
    return (Number.isFinite(hh) ? hh : 9) * 60 + (Number.isFinite(mm) ? mm : 0);
  }

  function minutesToTime24(mins) {
    const h = Math.floor(mins / 60) % 24;
    const m = mins % 60;
    return `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}`;
  }

  function formatTime12(t) {
    const mins = timeToMinutes(t);
    const h24 = Math.floor(mins / 60) % 24;
    const m = mins % 60;
    const period = h24 >= 12 ? 'PM' : 'AM';
    const h12 = h24 % 12 === 0 ? 12 : h24 % 12;
    return `${h12}:${String(m).padStart(2, '0')} ${period}`;
  }

  function hasOverlap(startA, endA, startB, endB) {
    return startA < endB && endA > startB;
  }

  function formatInr(amount) {
    return '₹' + Number(amount || 0).toLocaleString('en-IN');
  }

  function extractFirstName(fullName) {
    const first = String(fullName || '').trim().split(/\s+/)[0];
    return first || 'Guest';
  }

  function buildUpiUri(upiId, payeeName, amountInr, note) {
    const params = new URLSearchParams({
      pa: upiId || 'shahidmulani500@oksbi',
      pn: payeeName || 'Atul Saloon',
      am: Number(amountInr || 0).toFixed(2),
      cu: 'INR',
      tn: note || 'Atul Saloon Booking'
    });
    return `upi://pay?${params.toString()}`;
  }

  function computeDiscountedPrice(basePrice, offer) {
    if (!offer || !offer.isActive || !offer.discountPercent) {
      return { discount: 0, finalPrice: basePrice };
    }
    const discount = Math.floor((basePrice * offer.discountPercent) / 100);
    return { discount, finalPrice: Math.max(0, basePrice - discount) };
  }

  const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;
  const MOBILE_RE = /^[6-9]\d{9}$/;
  const UTR_RE = /^[A-Za-z0-9]{6,32}$/;
  const UPI_RE = /^[\w.\-]{2,}@[a-zA-Z]{2,}$/;

  const validators = {
    isValidEmail: (v) => EMAIL_RE.test(String(v || '').trim()),
    isValidMobile: (v) => MOBILE_RE.test(String(v || '').trim()),
    isValidName: (v) => String(v || '').trim().length >= 2,
    isValidPassword: (v) => String(v || '').length >= 6,
    isValidUtr: (v) => UTR_RE.test(String(v || '').trim()),
    isValidUpi: (v) => UPI_RE.test(String(v || '').trim())
  };

  function serviceImagePath(imageKey) {
    const k = String(imageKey || '').toLowerCase();
    if (k === 'beard') return 'assets/img_service_beard.webp';
    if (k === 'combo' || k === 'offer' || k === 'hair colour') return 'assets/img_service_combo.webp';
    if (k === 'facial' || k === 'spa' || k === 'hair spa' || k === 'massage') return 'assets/img_cat_facial.webp';
    return 'assets/img_service_haircut.webp';
  }

  async function hashPassword(password) {
    const input = `atul_saloon_salt:${password}`;
    if (global.crypto && global.crypto.subtle) {
      const buf = await global.crypto.subtle.digest('SHA-256', new TextEncoder().encode(input));
      return Array.from(new Uint8Array(buf)).map((b) => b.toString(16).padStart(2, '0')).join('');
    }
    // Lightweight deterministic fallback if Web Crypto is unavailable
    let h = 2166136261;
    for (let i = 0; i < input.length; i++) {
      h ^= input.charCodeAt(i);
      h = Math.imul(h, 16777619);
    }
    return 'fb_' + (h >>> 0).toString(16).padStart(8, '0');
  }

  function makeId(prefix) {
    return `${prefix}-${Math.random().toString(36).slice(2, 10)}`;
  }

  function makeCode(prefix = 'AT') {
    return `${prefix}-${Math.random().toString(36).slice(2, 7).toUpperCase()}`;
  }

  function nowIso() {
    return new Date().toISOString();
  }

  function computeDaySlots(isoDate, serviceDurationMinutes, intervalMinutes, workingHours, blockedSlots, slotBoardEntries, includePast = false) {
    const dow = dayOfWeekIndex(isoDate);
    const hours = workingHours.find((h) => h.dayOfWeek === dow);
    if (!hours || !hours.isOpen) return [];

    const openMin = timeToMinutes(hours.openTime);
    const closeMin = timeToMinutes(hours.closeTime);
    const duration = Math.max(10, serviceDurationMinutes || 30);
    const interval = Math.max(15, intervalMinutes || 30);

    const istNow = getIstNowParts();
    const isToday = isoDate === istNow.isoDate;
    const isPastDate = isoDate < istNow.isoDate;

    const blocks = (blockedSlots || [])
      .filter((b) => b.blockDate === isoDate)
      .map((b) => ({
        isFullDay: !!b.isFullDay,
        start: timeToMinutes(b.startTime || '00:00'),
        end: timeToMinutes(b.endTime || '23:59'),
        reason: b.reason || 'Blocked'
      }));

    const held = (slotBoardEntries || [])
      .filter((e) => e.bookingDate === isoDate)
      .map((e) => ({
        start: timeToMinutes(e.startTime),
        end: timeToMinutes(e.endTime),
        status: e.status,
        firstName: e.firstName
      }));

    const slots = [];
    for (let cursor = openMin; cursor + duration <= closeMin; cursor += interval) {
      const slotEnd = cursor + duration;
      const t24 = minutesToTime24(cursor);
      const isPast = isPastDate || (isToday && cursor <= istNow.minutes);
      if (isPast && !includePast) continue;

      const blk = blocks.find((b) => b.isFullDay || hasOverlap(cursor, slotEnd, b.start, b.end));
      const match = held.find((e) => hasOverlap(cursor, slotEnd, e.start, e.end));

      let state = 'free';
      let firstName = null;
      let reason = null;
      if (isPast) {
        state = 'past';
      } else if (blk) {
        state = 'blocked';
        reason = blk.reason;
      } else if (match) {
        state = match.status === 'booked' ? 'booked' : 'pending';
        firstName = match.firstName;
      }

      slots.push({
        time24: t24,
        displayLabel: formatTime12(t24),
        state,
        firstName,
        reason
      });
    }
    return slots;
  }

  // ---- Seed Sample Data (mirrors SampleCatalogData.kt) ----

  function createSeedState() {
    const today = todayIso();
    const tomorrow = addDaysIso(today, 1);
    const validTo = addDaysIso(today, 60);

    const services = [
      { id: 'svc-sig-cut', name: 'Signature Haircut', category: 'Haircut', description: 'Tailored scissor & clipper cut, hairline detailing, and blow-dry finish.', durationMinutes: 30, priceInr: 150, imageKey: 'haircut', isPopular: true, isActive: true, sortOrder: 1 },
      { id: 'svc-beard-shave', name: 'Beard Trim & Shave', category: 'Beard', description: 'Precision beard sculpting, warm towel compress, and straight-razor clean up.', durationMinutes: 20, priceInr: 100, imageKey: 'beard', isPopular: true, isActive: true, sortOrder: 2 },
      { id: 'svc-combo-cb', name: 'Haircut + Beard Combo', category: 'Package', description: 'Complete grooming session combining Signature Haircut with Beard Trim & Shave.', durationMinutes: 45, priceInr: 220, imageKey: 'combo', isPopular: true, isActive: true, sortOrder: 3 },
      { id: 'svc-detan-facial', name: 'De-Tan Charcoal Facial', category: 'Facial', description: 'Deep-cleansing activated charcoal ritual to remove tan and fatigue.', durationMinutes: 45, priceInr: 350, imageKey: 'facial', isPopular: true, isActive: true, sortOrder: 4 },
      { id: 'svc-keratin-spa', name: 'Keratin Hair Spa', category: 'Hair Spa', description: 'Nourishing keratin mask with scalp massage and steam for smooth hair.', durationMinutes: 45, priceInr: 450, imageKey: 'spa', isPopular: true, isActive: true, sortOrder: 5 },

      { id: 'svc-hc-basic', name: 'Basic Hair Cut', category: 'Haircut', description: 'Neat classic trimmer & scissor cut', durationMinutes: 25, priceInr: 120, imageKey: 'haircut', isPopular: false, isActive: true, sortOrder: 5 },
      { id: 'svc-hc-stylish', name: 'Stylish Hair Cut', category: 'Haircut', description: 'Fade or trendy textured styling', durationMinutes: 30, priceInr: 150, imageKey: 'haircut', isPopular: false, isActive: true, sortOrder: 6 },
      { id: 'svc-hc-kids', name: 'Kids Hair Cut', category: 'Haircut', description: 'Gentle, neat trim for kids', durationMinutes: 20, priceInr: 120, imageKey: 'haircut', isPopular: false, isActive: true, sortOrder: 7 },
      { id: 'svc-hc-head-shave', name: 'Head Shaving', category: 'Haircut', description: 'Smooth clean head shave with balm', durationMinutes: 25, priceInr: 120, imageKey: 'haircut', isPopular: false, isActive: true, sortOrder: 8 },
      { id: 'svc-hc-basic-shave', name: 'Basic Hair Cut & Shaving', category: 'Package', description: 'Classic cut paired with clean shave', durationMinutes: 40, priceInr: 160, imageKey: 'combo', isPopular: false, isActive: true, sortOrder: 9 },
      { id: 'svc-hc-stylish-shave', name: 'Stylish Hair Cut & Shaving', category: 'Package', description: 'Trendy fade with crisp shave', durationMinutes: 45, priceInr: 190, imageKey: 'combo', isPopular: false, isActive: true, sortOrder: 10 },

      { id: 'svc-bd-shaving', name: 'Shaving', category: 'Beard', description: 'Warm lather smooth clean shave', durationMinutes: 15, priceInr: 60, imageKey: 'beard', isPopular: false, isActive: true, sortOrder: 11 },
      { id: 'svc-bd-trim', name: 'Beard Trim', category: 'Beard', description: 'Even machine trim & neckline', durationMinutes: 15, priceInr: 60, imageKey: 'beard', isPopular: false, isActive: true, sortOrder: 12 },
      { id: 'svc-bd-stylish', name: 'Stylish Beard', category: 'Beard', description: 'Sharp sculpted beard & cheek line', durationMinutes: 20, priceInr: 70, imageKey: 'beard', isPopular: false, isActive: true, sortOrder: 13 },

      { id: 'svc-msg-head', name: 'Head Massage', category: 'Massage', description: 'Relaxing scalp pressure massage', durationMinutes: 20, priceInr: 150, imageKey: 'massage', isPopular: false, isActive: true, sortOrder: 14 },
      { id: 'svc-msg-menthol', name: 'Menthol Oil Massage', category: 'Massage', description: 'Cooling menthol oil relief', durationMinutes: 25, priceInr: 150, imageKey: 'massage', isPopular: false, isActive: true, sortOrder: 15 },
      { id: 'svc-msg-almond', name: 'Almond Oil Massage', category: 'Massage', description: 'Nourishing warm almond oil massage', durationMinutes: 30, priceInr: 180, imageKey: 'massage', isPopular: false, isActive: true, sortOrder: 16 },

      { id: 'svc-spa-classic', name: 'Classic Hair Spa', category: 'Hair Spa', description: 'Deep conditioning cream & steam', durationMinutes: 45, priceInr: 500, imageKey: 'spa', isPopular: false, isActive: true, sortOrder: 17 },
      { id: 'svc-spa-dandruff', name: 'Anti-Dandruff Hair Spa', category: 'Hair Spa', description: 'Scalp detox & dandruff control', durationMinutes: 60, priceInr: 750, imageKey: 'spa', isPopular: false, isActive: true, sortOrder: 18 },
      { id: 'svc-spa-straight', name: 'Hair Straightening', category: 'Hair Spa', description: 'Smooth long-lasting straightening', durationMinutes: 90, priceInr: 1500, imageKey: 'haircut', isPopular: false, isActive: true, sortOrder: 19 },

      { id: 'svc-mask-charcoal', name: 'Charcoal Face Mask', category: 'Facial', description: 'Oil & blackhead peel-off mask', durationMinutes: 25, priceInr: 150, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 20 },
      { id: 'svc-mask-orange', name: 'Orange Face Mask', category: 'Facial', description: 'Vitamin-C brightening face mask', durationMinutes: 30, priceInr: 300, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 21 },

      { id: 'svc-clr-dye', name: 'Dye Service', category: 'Hair Colour', description: 'Quick colour application', durationMinutes: 20, priceInr: 50, imageKey: 'combo', isPopular: false, isActive: true, sortOrder: 22 },
      { id: 'svc-clr-small', name: 'Small Dye', category: 'Hair Colour', description: 'Touch-up for sides & temples', durationMinutes: 15, priceInr: 50, imageKey: 'combo', isPopular: false, isActive: true, sortOrder: 23 },
      { id: 'svc-clr-beard', name: 'Beard Dye', category: 'Hair Colour', description: 'Natural even beard tint', durationMinutes: 20, priceInr: 100, imageKey: 'beard', isPopular: false, isActive: true, sortOrder: 24 },
      { id: 'svc-clr-hair', name: 'Hair Dye', category: 'Hair Colour', description: 'Full head natural black/brown dye', durationMinutes: 30, priceInr: 150, imageKey: 'combo', isPopular: false, isActive: true, sortOrder: 25 },
      { id: 'svc-clr-henna', name: 'Henna', category: 'Hair Colour', description: 'Natural conditioning henna pack', durationMinutes: 40, priceInr: 150, imageKey: 'combo', isPopular: false, isActive: true, sortOrder: 26 },
      { id: 'svc-clr-herbal', name: 'Herbal Hair Dye', category: 'Hair Colour', description: 'Gentle herbal scalp-friendly tint', durationMinutes: 40, priceInr: 180, imageKey: 'combo', isPopular: false, isActive: true, sortOrder: 27 },
      { id: 'svc-clr-ammonia', name: 'Ammonia Free Hair Color', category: 'Hair Colour', description: 'Safe rich shine colour treatment', durationMinutes: 50, priceInr: 500, imageKey: 'combo', isPopular: false, isActive: true, sortOrder: 28 },
      { id: 'svc-clr-highlight', name: 'Hair Color Highlighter', category: 'Hair Colour', description: 'Modern multi-tone hair highlights', durationMinutes: 60, priceInr: 1100, imageKey: 'combo', isPopular: false, isActive: true, sortOrder: 29 },

      { id: 'svc-fac-scrub', name: 'Scrub Massage', category: 'Facial', description: 'Exfoliating glow scrub massage', durationMinutes: 25, priceInr: 200, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 30 },
      { id: 'svc-fac-bleach', name: 'OXY - Bleach', category: 'Facial', description: 'Oxygen instant skin brightening', durationMinutes: 30, priceInr: 250, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 31 },
      { id: 'svc-fac-dtan', name: 'D - Tan', category: 'Facial', description: 'Effective sun-tan removal pack', durationMinutes: 30, priceInr: 300, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 32 },
      { id: 'svc-fac-cleanup', name: 'Face Clean Up', category: 'Facial', description: 'Deep cleanse, steam & pack', durationMinutes: 40, priceInr: 400, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 33 },
      { id: 'svc-fac-white', name: 'Face Whitening Facial', category: 'Facial', description: 'Radiant tone-evening facial', durationMinutes: 50, priceInr: 700, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 34 },
      { id: 'svc-fac-gold', name: 'Gold Facial', category: 'Facial', description: 'Luminous gold radiance treatment', durationMinutes: 60, priceInr: 1000, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 35 },
      { id: 'svc-fac-diamond', name: 'Diamond Facial', category: 'Facial', description: 'Polish & firming luxury facial', durationMinutes: 60, priceInr: 1200, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 36 },
      { id: 'svc-fac-pgold', name: 'Premium Gold Facial', category: 'Facial', description: 'Deluxe 24K gold bridal/event glow', durationMinutes: 75, priceInr: 1500, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 37 },
      { id: 'svc-fac-pplat', name: 'Premium Platinum Facial', category: 'Facial', description: 'Deep hydration platinum therapy', durationMinutes: 75, priceInr: 1500, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 38 },
      { id: 'svc-fac-pfruit', name: 'Premium Fruit Facial', category: 'Facial', description: 'Fresh fruit enzyme luxury glow', durationMinutes: 60, priceInr: 1500, imageKey: 'facial', isPopular: false, isActive: true, sortOrder: 39 }
    ];

    const bookings = [
      {
        id: 'bk-seed-1', bookingCode: 'AT-1041', customerId: 'user-cust-vikram', walkInName: 'Vikram Pawar', walkInMobile: '9822001122',
        serviceId: 'svc-sig-cut', serviceName: 'Signature Haircut', priceInr: 150, durationMinutes: 30, offerId: null, discountInr: 0, finalPriceInr: 150,
        bookingDate: today, startTime: '10:00', endTime: '10:30', status: 'confirmed', paymentMethod: 'cash', paymentStatus: 'paid',
        utrReference: null, rejectionReason: null, customerNote: null, requestedRescheduleDate: null, requestedRescheduleTime: null, isWalkIn: false, createdAt: `${today}T08:00:00Z`
      },
      {
        id: 'bk-seed-2', bookingCode: 'AT-1042', customerId: 'user-cust-aarav', walkInName: 'Aarav Kulkarni', walkInMobile: '9765443322',
        serviceId: 'svc-sig-cut', serviceName: 'Signature Haircut', priceInr: 150, durationMinutes: 30, offerId: null, discountInr: 0, finalPriceInr: 150,
        bookingDate: today, startTime: '10:30', endTime: '11:00', status: 'pending', paymentMethod: 'upi', paymentStatus: 'verification_pending',
        utrReference: '435689120457', rejectionReason: null, customerNote: null, requestedRescheduleDate: null, requestedRescheduleTime: null, isWalkIn: false, createdAt: `${today}T08:30:00Z`
      },
      {
        id: 'bk-seed-3', bookingCode: 'AT-1043', customerId: 'user-cust-siddharth', walkInName: 'Siddharth Joshi', walkInMobile: '9850112233',
        serviceId: 'svc-sig-cut', serviceName: 'Signature Haircut', priceInr: 150, durationMinutes: 30, offerId: null, discountInr: 0, finalPriceInr: 150,
        bookingDate: today, startTime: '12:00', endTime: '12:30', status: 'confirmed', paymentMethod: 'cash', paymentStatus: 'unpaid',
        utrReference: null, rejectionReason: null, customerNote: null, requestedRescheduleDate: null, requestedRescheduleTime: null, isWalkIn: false, createdAt: `${today}T09:00:00Z`
      },
      {
        id: 'bk-seed-4', bookingCode: 'AT-1044', customerId: DEMO_CUSTOMER_ID, walkInName: 'Rohan Deshmukh', walkInMobile: '9876543210',
        serviceId: 'svc-combo-cb', serviceName: 'Haircut + Beard Combo', priceInr: 220, durationMinutes: 45, offerId: 'offer-atul20', discountInr: 44, finalPriceInr: 176,
        bookingDate: tomorrow, startTime: '11:00', endTime: '11:45', status: 'confirmed', paymentMethod: 'upi', paymentStatus: 'verification_pending',
        utrReference: '435690887123', rejectionReason: null, customerNote: 'Please keep sides medium fade', requestedRescheduleDate: null, requestedRescheduleTime: null, isWalkIn: false, createdAt: `${today}T09:15:00Z`
      }
    ];

    const payments = bookings.map((b) => ({
      id: `pay-${b.id}`,
      bookingId: b.id,
      customerId: b.customerId,
      customerName: b.walkInName || 'Customer',
      amountInr: b.finalPriceInr,
      method: b.paymentMethod,
      status: b.paymentStatus,
      utrReference: b.utrReference,
      verifiedAt: b.paymentStatus === 'paid' ? b.createdAt : null,
      createdAt: b.createdAt
    }));

    return {
      shopSettings: {
        shopName: 'Atul Salon',
        ownerName: 'Atul Tathe',
        ownerMobile: '9028502770',
        upiId: 'shahidmulani500@oksbi',
        upiPayeeName: 'Atul Salon',
        timezone: 'Asia/Kolkata',
        slotIntervalMinutes: 30,
        cancellationWindowHours: 2,
        address: 'Daund, Pune, Maharashtra, Pin - 413801'
      },
      workingHours: [
        { dayOfWeek: 0, dayName: 'Sunday', isOpen: true, openTime: '09:00', closeTime: '21:00' },
        { dayOfWeek: 1, dayName: 'Monday', isOpen: true, openTime: '09:00', closeTime: '21:00' },
        { dayOfWeek: 2, dayName: 'Tuesday', isOpen: true, openTime: '09:00', closeTime: '21:00' },
        { dayOfWeek: 3, dayName: 'Wednesday', isOpen: true, openTime: '09:00', closeTime: '21:00' },
        { dayOfWeek: 4, dayName: 'Thursday', isOpen: true, openTime: '09:00', closeTime: '21:00' },
        { dayOfWeek: 5, dayName: 'Friday', isOpen: true, openTime: '09:00', closeTime: '21:00' },
        { dayOfWeek: 6, dayName: 'Saturday', isOpen: true, openTime: '09:00', closeTime: '21:30' }
      ],
      blockedSlots: [],
      services,
      offers: [
        {
          id: 'offer-atul20',
          code: 'ATUL20',
          title: '20% Off Grooming Combo',
          subtitle: 'Haircut + Beard Trim · Save ₹44 today',
          discountPercent: 20,
          validFrom: today,
          validTo,
          serviceId: 'svc-combo-cb',
          isActive: true
        }
      ],
      users: [
        { id: ADMIN_ID, fullName: 'Atul Tathe', firstName: 'Atul', mobile: '9028502770', email: DEMO_ADMIN_EMAIL, role: 'admin', createdAt: '2026-12-01T09:00:00Z' },
        { id: DEMO_CUSTOMER_ID, fullName: 'Rohan Deshmukh', firstName: 'Rohan', mobile: '9876543210', email: DEMO_CUSTOMER_EMAIL, role: 'customer', createdAt: '2026-12-10T10:00:00Z' },
        { id: 'user-cust-vikram', fullName: 'Vikram Pawar', firstName: 'Vikram', mobile: '9822001122', email: 'vikram@example.test', role: 'customer', createdAt: '2026-12-12T11:30:00Z' },
        { id: 'user-cust-aarav', fullName: 'Aarav Kulkarni', firstName: 'Aarav', mobile: '9765443322', email: 'aarav@example.test', role: 'customer', createdAt: '2026-12-15T12:15:00Z' },
        { id: 'user-cust-siddharth', fullName: 'Siddharth Joshi', firstName: 'Siddharth', mobile: '9850112233', email: 'siddharth@example.test', role: 'customer', createdAt: '2026-12-18T14:00:00Z' }
      ],
      passwordHashes: {},
      bookings,
      payments,
      notifications: [
        {
          id: 'notif-seed-admin-1',
          recipientId: ADMIN_ID,
          bookingId: 'bk-seed-2',
          title: 'New Booking Request',
          message: 'Aarav requested Signature Haircut on Today at 10:30 AM (₹150 · UPI verification pending).',
          type: 'new_booking',
          isRead: false,
          createdAt: `${today}T08:31:00Z`
        },
        {
          id: 'notif-seed-cust-1',
          recipientId: DEMO_CUSTOMER_ID,
          bookingId: 'bk-seed-4',
          title: 'Booking Accepted',
          message: 'Atul Saloon accepted your Haircut + Beard Combo for Tomorrow at 11:00 AM. UPI verification pending.',
          type: 'status_update',
          isRead: false,
          createdAt: `${today}T09:18:00Z`
        }
      ]
    };
  }

  let db = null;
  let readyPromise = null;

  async function initStore() {
    if (readyPromise) return readyPromise;
    readyPromise = (async () => {
      try {
        const raw = global.localStorage.getItem(STORAGE_KEY);
        db = raw ? JSON.parse(raw) : createSeedState();
      } catch {
        db = createSeedState();
      }
      if (!db.passwordHashes || !Object.keys(db.passwordHashes).length) {
        const adminHash = await hashPassword(DEMO_ADMIN_PASS);
        const userHash = await hashPassword(DEMO_CUSTOMER_PASS);
        db.passwordHashes = {
          [ADMIN_ID]: adminHash,
          [DEMO_CUSTOMER_ID]: userHash,
          'user-cust-vikram': userHash,
          'user-cust-aarav': userHash,
          'user-cust-siddharth': userHash
        };
        persist();
      }
    })();
    return readyPromise;
  }

  function persist() {
    try {
      global.localStorage.setItem(STORAGE_KEY, JSON.stringify(db));
    } catch {
      // Ignore quota errors gracefully
    }
  }

  function loadPrefs() {
    try {
      const p = JSON.parse(global.localStorage.getItem(PREFS_KEY) || '{}');
      return {
        themeMode: p.themeMode || 'light',
        accentHex: p.accentHex || 'Warm Gold',
        notificationsEnabled: p.notificationsEnabled !== false
      };
    } catch {
      return { themeMode: 'light', accentHex: '#EE8E2E', notificationsEnabled: true };
    }
  }

  function savePrefs(prefs) {
    try {
      global.localStorage.setItem(PREFS_KEY, JSON.stringify(prefs));
    } catch {}
  }

  function notifyAdmins(bookingId, title, message, type) {
    db.users.filter((u) => u.role === 'admin').forEach((admin) => {
      db.notifications.unshift({
        id: makeId('notif'),
        recipientId: admin.id,
        bookingId,
        title,
        message,
        type,
        isRead: false,
        createdAt: nowIso()
      });
    });
  }

  function notifyUser(userId, bookingId, title, message, type) {
    if (!userId) return;
    db.notifications.unshift({
      id: makeId('notif'),
      recipientId: userId,
      bookingId,
      title,
      message,
      type,
      isRead: false,
      createdAt: nowIso()
    });
  }

  function validateSlotRules(bookingDate, startTime, durationMinutes, ignoreBookingId = null, allowPast = false) {
    const startMin = timeToMinutes(startTime);
    const dur = Math.max(10, durationMinutes || 30);
    const endMin = startMin + dur;
    const start24 = minutesToTime24(startMin);
    const end24 = minutesToTime24(endMin);

    const dow = dayOfWeekIndex(bookingDate);
    const hours = db.workingHours.find((h) => h.dayOfWeek === dow);
    if (!hours || !hours.isOpen) {
      throw new Error(`${db.shopSettings.shopName} is closed on ${hours ? hours.dayName : 'this day'}.`);
    }

    const openMin = timeToMinutes(hours.openTime);
    const closeMin = timeToMinutes(hours.closeTime);
    if (startMin < openMin || endMin > closeMin) {
      throw new Error(`Selected service must finish before closing time (${formatTime12(hours.closeTime)}).`);
    }

    if (!allowPast) {
      const ist = getIstNowParts();
      if (bookingDate < ist.isoDate || (bookingDate === ist.isoDate && startMin <= ist.minutes)) {
        throw new Error('Cannot book a past time slot.');
      }
    }

    const blocked = db.blockedSlots.find((blk) =>
      blk.blockDate === bookingDate &&
      (blk.isFullDay || (blk.startTime && blk.endTime && hasOverlap(startMin, endMin, timeToMinutes(blk.startTime), timeToMinutes(blk.endTime))))
    );
    if (blocked) {
      throw new Error(`Slot is blocked: ${blocked.reason || 'Holiday / Unavailable'}.`);
    }

    const conflict = db.bookings.find((ex) =>
      ex.id !== ignoreBookingId &&
      ex.bookingDate === bookingDate &&
      (ex.status === 'pending' || ex.status === 'confirmed') &&
      hasOverlap(startMin, endMin, timeToMinutes(ex.startTime), timeToMinutes(ex.endTime))
    );
    if (conflict) {
      throw new Error(`This slot overlaps an existing booking (${formatTime12(conflict.startTime)}–${formatTime12(conflict.endTime)}). Pick another free slot.`);
    }

    return { start24, end24 };
  }

  // ---- Repository Interfaces ----

  const authRepo = {
    async restoreSession() {
      await initStore();
      const uid = global.localStorage.getItem(SESSION_KEY);
      if (!uid) return null;
      return db.users.find((u) => u.id === uid) || null;
    },
    async signIn(email, password) {
      await initStore();
      const cleanEmail = String(email || '').trim().toLowerCase();
      if (!validators.isValidEmail(cleanEmail)) throw new Error('Please enter a valid email address.');
      if (!validators.isValidPassword(password)) throw new Error('Password must be at least 6 characters.');
      const user = db.users.find((u) => u.email.toLowerCase() === cleanEmail);
      if (!user) throw new Error(`No account found for ${cleanEmail}.`);
      const expected = db.passwordHashes[user.id];
      const actual = await hashPassword(password);
      if (expected && expected !== actual) throw new Error('Incorrect password. Please try again.');
      global.localStorage.setItem(SESSION_KEY, user.id);
      return user;
    },
    async signUp(fullName, mobile, email, password) {
      await initStore();
      const cleanName = String(fullName || '').trim();
      const cleanMobile = String(mobile || '').trim();
      const cleanEmail = String(email || '').trim().toLowerCase();
      if (!validators.isValidName(cleanName)) throw new Error('Enter your full name (at least 2 characters).');
      if (!validators.isValidMobile(cleanMobile)) throw new Error('Enter a valid 10-digit Indian mobile number.');
      if (!validators.isValidEmail(cleanEmail)) throw new Error('Enter a valid email address.');
      if (!validators.isValidPassword(password)) throw new Error('Password must be at least 6 characters.');
      if (db.users.some((u) => u.email.toLowerCase() === cleanEmail)) throw new Error('An account with this email already exists.');
      if (db.users.some((u) => u.mobile === cleanMobile)) throw new Error('This mobile number is already registered.');

      const user = {
        id: makeId('user'),
        fullName: cleanName,
        firstName: extractFirstName(cleanName),
        mobile: cleanMobile,
        email: cleanEmail,
        role: 'customer', // Strictly customer — never selectable at sign-up
        createdAt: nowIso()
      };
      db.users.push(user);
      db.passwordHashes[user.id] = await hashPassword(password);
      global.localStorage.setItem(SESSION_KEY, user.id);
      persist();
      return user;
    },
    async sendPasswordReset(email) {
      await initStore();
      const cleanEmail = String(email || '').trim().toLowerCase();
      if (!validators.isValidEmail(cleanEmail)) throw new Error('Enter a valid email address.');
      if (!db.users.some((u) => u.email.toLowerCase() === cleanEmail)) {
        throw new Error('No account found with that email address.');
      }
    },
    async changePassword(userId, newPassword) {
      await initStore();
      if (!validators.isValidPassword(newPassword)) throw new Error('New password must be at least 6 characters.');
      db.passwordHashes[userId] = await hashPassword(newPassword);
      persist();
    },
    async updateProfile(userId, fullName, mobile) {
      await initStore();
      if (!validators.isValidName(fullName)) throw new Error('Please enter a valid name.');
      if (!validators.isValidMobile(mobile)) throw new Error('Enter a valid 10-digit Indian mobile number.');
      const idx = db.users.findIndex((u) => u.id === userId);
      if (idx === -1) throw new Error('Profile not found.');
      db.users[idx] = {
        ...db.users[idx],
        fullName: fullName.trim(),
        firstName: extractFirstName(fullName),
        mobile: mobile.trim()
      };
      persist();
      return db.users[idx];
    },
    async deleteAccount(userId) {
      await initStore();
      db.users = db.users.filter((u) => u.id !== userId);
      delete db.passwordHashes[userId];
      global.localStorage.removeItem(SESSION_KEY);
      persist();
    },
    async signOut() {
      global.localStorage.removeItem(SESSION_KEY);
    },
    async fetchAllCustomers() {
      await initStore();
      return [...db.users];
    }
  };

  const serviceRepo = {
    async fetchServices(includeInactive = false) {
      await initStore();
      return db.services
        .filter((s) => includeInactive || s.isActive)
        .sort((a, b) => (a.sortOrder - b.sortOrder) || a.name.localeCompare(b.name));
    },
    async upsertService(service, isNew) {
      await initStore();
      if (!service.name || service.name.trim().length < 2) throw new Error('Enter a service name.');
      if (isNew || !service.id) {
        db.services.push({
          ...service,
          id: makeId('svc'),
          sortOrder: db.services.length + 1
        });
      } else {
        const idx = db.services.findIndex((s) => s.id === service.id);
        if (idx !== -1) db.services[idx] = { ...db.services[idx], ...service };
      }
      persist();
      return serviceRepo.fetchServices(true);
    },
    async deleteService(serviceId) {
      await initStore();
      db.services = db.services.filter((s) => s.id !== serviceId);
      persist();
      return serviceRepo.fetchServices(true);
    },
    async fetchOffers(includeInactive = false) {
      await initStore();
      return db.offers.filter((o) => includeInactive || o.isActive);
    },
    async upsertOffer(offer, isNew) {
      await initStore();
      if (isNew || !offer.id) {
        db.offers.unshift({ ...offer, id: makeId('offer') });
      } else {
        const idx = db.offers.findIndex((o) => o.id === offer.id);
        if (idx !== -1) db.offers[idx] = { ...db.offers[idx], ...offer };
      }
      persist();
      return serviceRepo.fetchOffers(true);
    }
  };

  const bookingRepo = {
    async fetchSlotBoard(fromDate) {
      await initStore();
      // STRICT PRIVACY: ONLY date, time, status, and first name
      return db.bookings
        .filter((b) => b.bookingDate >= fromDate && (b.status === 'pending' || b.status === 'confirmed'))
        .map((b) => {
          const fullName = b.walkInName || (db.users.find((u) => u.id === b.customerId)?.fullName) || 'Guest';
          return {
            id: `sb-${b.id}`,
            bookingDate: b.bookingDate,
            startTime: b.startTime,
            endTime: b.endTime,
            status: b.status === 'confirmed' ? 'booked' : 'pending',
            firstName: extractFirstName(fullName)
          };
        });
    },
    async fetchBookings(userId, isAdmin) {
      await initStore();
      return db.bookings
        .filter((b) => isAdmin || (userId && b.customerId === userId))
        .sort((a, b) => (b.bookingDate + b.startTime).localeCompare(a.bookingDate + a.startTime));
    },
    async fetchPayments() {
      await initStore();
      return [...db.payments].sort((a, b) => b.createdAt.localeCompare(a.createdAt));
    },
    async createBooking({ customer, serviceId, bookingDate, startTime, paymentMethod, utrReference, customerNote, offerId }) {
      await initStore();
      const service = db.services.find((s) => s.id === serviceId && s.isActive);
      if (!service) throw new Error('Selected service is unavailable.');
      const { start24, end24 } = validateSlotRules(bookingDate, startTime, service.durationMinutes);

      const offer = offerId ? db.offers.find((o) =>
        o.id === offerId && o.isActive &&
        bookingDate >= o.validFrom && bookingDate <= o.validTo &&
        (!o.serviceId || o.serviceId === service.id)
      ) : null;
      const { discount, finalPrice } = computeDiscountedPrice(service.priceInr, offer);

      const cleanUtr = String(utrReference || '').trim();
      let paymentStatus = 'unpaid';
      if (paymentMethod === 'upi') {
        if (!validators.isValidUtr(cleanUtr)) {
          throw new Error('Enter a valid UPI UTR / transaction reference (at least 6 alphanumeric characters).');
        }
        paymentStatus = 'verification_pending'; // NEVER mark UPI paid automatically
      }

      const booking = {
        id: makeId('bk'),
        bookingCode: makeCode('AT'),
        customerId: customer.id,
        walkInName: customer.fullName,
        walkInMobile: customer.mobile,
        serviceId: service.id,
        serviceName: service.name,
        priceInr: service.priceInr,
        durationMinutes: service.durationMinutes,
        offerId: offer ? offer.id : null,
        discountInr: discount,
        finalPriceInr: finalPrice,
        bookingDate,
        startTime: start24,
        endTime: end24,
        status: 'pending',
        paymentMethod,
        paymentStatus,
        utrReference: paymentMethod === 'upi' ? cleanUtr : null,
        rejectionReason: null,
        customerNote: String(customerNote || '').trim() || null,
        requestedRescheduleDate: null,
        requestedRescheduleTime: null,
        isWalkIn: false,
        createdAt: nowIso()
      };
      db.bookings.unshift(booking);
      db.payments.unshift({
        id: `pay-${booking.id}`,
        bookingId: booking.id,
        customerId: customer.id,
        customerName: customer.fullName,
        amountInr: finalPrice,
        method: paymentMethod,
        status: paymentStatus,
        utrReference: booking.utrReference,
        verifiedAt: null,
        createdAt: booking.createdAt
      });
      notifyAdmins(
        booking.id,
        'New Booking Request',
        `${customer.firstName} requested ${service.name} for ${friendlyDate(bookingDate)} at ${formatTime12(start24)} (${formatInr(finalPrice)}).`,
        'new_booking'
      );
      persist();
      return booking;
    },
    async createWalkIn({ customerName, customerMobile, serviceId, bookingDate, startTime, paymentMethod, markPaid }) {
      await initStore();
      if (String(customerName || '').trim().length < 2) throw new Error('Enter walk-in customer name.');
      const service = db.services.find((s) => s.id === serviceId);
      if (!service) throw new Error('Service not found.');
      const { start24, end24 } = validateSlotRules(bookingDate, startTime, service.durationMinutes, null, true);
      const payStatus = markPaid ? 'paid' : 'unpaid';
      const booking = {
        id: makeId('bk'),
        bookingCode: makeCode('WK'),
        customerId: null,
        walkInName: customerName.trim(),
        walkInMobile: String(customerMobile || '').trim() || null,
        serviceId: service.id,
        serviceName: service.name,
        priceInr: service.priceInr,
        durationMinutes: service.durationMinutes,
        offerId: null,
        discountInr: 0,
        finalPriceInr: service.priceInr,
        bookingDate,
        startTime: start24,
        endTime: end24,
        status: 'confirmed',
        paymentMethod: paymentMethod === 'upi' ? 'upi' : 'cash',
        paymentStatus: payStatus,
        utrReference: null,
        rejectionReason: null,
        customerNote: null,
        requestedRescheduleDate: null,
        requestedRescheduleTime: null,
        isWalkIn: true,
        createdAt: nowIso()
      };
      db.bookings.unshift(booking);
      db.payments.unshift({
        id: `pay-${booking.id}`,
        bookingId: booking.id,
        customerId: null,
        customerName: booking.walkInName,
        amountInr: service.priceInr,
        method: booking.paymentMethod,
        status: payStatus,
        utrReference: null,
        verifiedAt: markPaid ? nowIso() : null,
        createdAt: booking.createdAt
      });
      persist();
      return booking;
    },
    async cancelBooking(userId, bookingId) {
      await initStore();
      const idx = db.bookings.findIndex((b) => b.id === bookingId && b.customerId === userId);
      if (idx === -1) throw new Error('Booking not found.');
      const b = db.bookings[idx];
      if (b.status !== 'pending' && b.status !== 'confirmed') throw new Error('This booking can no longer be cancelled.');
      db.bookings[idx] = { ...b, status: 'cancelled' };
      notifyAdmins(b.id, 'Booking Cancelled', `Booking #${b.bookingCode} (${b.serviceName}) was cancelled by the customer.`, 'cancelled');
      persist();
    },
    async requestReschedule(userId, bookingId, newDate, newTime) {
      await initStore();
      const idx = db.bookings.findIndex((b) => b.id === bookingId && b.customerId === userId);
      if (idx === -1) throw new Error('Booking not found.');
      const b = db.bookings[idx];
      if (b.status !== 'pending' && b.status !== 'confirmed') throw new Error('Only active bookings can be rescheduled.');
      validateSlotRules(newDate, newTime, b.durationMinutes, b.id);
      const norm = minutesToTime24(timeToMinutes(newTime));
      db.bookings[idx] = { ...b, requestedRescheduleDate: newDate, requestedRescheduleTime: norm };
      notifyAdmins(b.id, 'Reschedule Request', `Booking #${b.bookingCode} requested ${friendlyDate(newDate)} at ${formatTime12(norm)}.`, 'reschedule');
      persist();
    },
    async adminUpdateBooking(bookingId, newStatus, reason = null, newDate = null, newTime = null) {
      await initStore();
      const idx = db.bookings.findIndex((b) => b.id === bookingId);
      if (idx === -1) throw new Error('Booking not found.');
      const b = db.bookings[idx];
      if (newStatus === 'reschedule') {
        if (!newDate || !newTime) throw new Error('New date and time are required.');
        const { start24, end24 } = validateSlotRules(newDate, newTime, b.durationMinutes, b.id);
        db.bookings[idx] = {
          ...b,
          bookingDate: newDate,
          startTime: start24,
          endTime: end24,
          status: 'confirmed',
          requestedRescheduleDate: null,
          requestedRescheduleTime: null
        };
        notifyUser(b.customerId, b.id, 'Booking Rescheduled', `Your ${b.serviceName} is now on ${friendlyDate(newDate)} at ${formatTime12(start24)}.`, 'status_update');
      } else {
        if (newStatus === 'rejected' && String(reason || '').trim().length < 3) {
          throw new Error('Please provide a rejection reason.');
        }
        db.bookings[idx] = {
          ...b,
          status: newStatus,
          rejectionReason: newStatus === 'rejected' ? String(reason).trim() : b.rejectionReason
        };
        const copy = {
          confirmed: ['Booking Accepted', `${db.shopSettings.shopName} accepted your ${b.serviceName} on ${friendlyDate(b.bookingDate)} at ${formatTime12(b.startTime)}.`],
          rejected: ['Booking Rejected', `Reason: ${String(reason || '').trim()}`],
          completed: ['Visit Completed', `Thank you for visiting ${db.shopSettings.shopName}!`],
          no_show: ['Marked No-Show', `You were marked as no-show for ${b.serviceName}.`],
          cancelled: ['Booking Cancelled', `Booking #${b.bookingCode} was cancelled.`]
        }[newStatus] || ['Booking Updated', `Booking #${b.bookingCode} status updated.`];
        notifyUser(b.customerId, b.id, copy[0], copy[1], 'status_update');
      }
      persist();
    },
    async adminVerifyPayment(bookingId, status) {
      await initStore();
      const bIdx = db.bookings.findIndex((b) => b.id === bookingId);
      if (bIdx === -1) throw new Error('Booking not found.');
      const b = db.bookings[bIdx];
      db.bookings[bIdx] = { ...b, paymentStatus: status };
      const pIdx = db.payments.findIndex((p) => p.bookingId === bookingId);
      if (pIdx !== -1) {
        db.payments[pIdx] = {
          ...db.payments[pIdx],
          status,
          verifiedAt: status === 'paid' ? nowIso() : null
        };
      }
      if (status === 'paid') {
        notifyUser(b.customerId, b.id, 'Payment Confirmed', `Your payment of ${formatInr(b.finalPriceInr)} has been verified by ${db.shopSettings.shopName}.`, 'payment');
      }
      persist();
    }
  };

  const notificationRepo = {
    async fetchNotifications(userId) {
      await initStore();
      return db.notifications.filter((n) => n.recipientId === userId);
    },
    async markRead(notificationId) {
      await initStore();
      const idx = db.notifications.findIndex((n) => n.id === notificationId);
      if (idx !== -1) {
        db.notifications[idx] = { ...db.notifications[idx], isRead: true };
        persist();
      }
    },
    async markAllRead(userId) {
      await initStore();
      db.notifications = db.notifications.map((n) =>
        n.recipientId === userId ? { ...n, isRead: true } : n
      );
      persist();
    }
  };

  const settingsRepo = {
    async fetchShopSettings() {
      await initStore();
      return { ...db.shopSettings };
    },
    async saveShopSettings(settings) {
      await initStore();
      if (!validators.isValidUpi(settings.upiId)) throw new Error('Enter a valid UPI ID (e.g., name@oksbi).');
      db.shopSettings = { ...db.shopSettings, ...settings };
      persist();
    },
    async fetchWorkingHours() {
      await initStore();
      return [...db.workingHours].sort((a, b) => a.dayOfWeek - b.dayOfWeek);
    },
    async saveWorkingHour(hour) {
      await initStore();
      const idx = db.workingHours.findIndex((h) => h.dayOfWeek === hour.dayOfWeek);
      if (idx !== -1) db.workingHours[idx] = { ...db.workingHours[idx], ...hour };
      persist();
    },
    async fetchBlockedSlots() {
      await initStore();
      return [...db.blockedSlots].sort((a, b) => a.blockDate.localeCompare(b.blockDate));
    },
    async addBlockedSlot(block) {
      await initStore();
      if (!block.blockDate) throw new Error('Select a date to block.');
      db.blockedSlots.push({ ...block, id: makeId('blk') });
      persist();
    },
    async deleteBlockedSlot(id) {
      await initStore();
      db.blockedSlots = db.blockedSlots.filter((b) => b.id !== id);
      persist();
    }
  };

  global.AtulSaloonData = {
    DEMO_ADMIN_EMAIL,
    DEMO_ADMIN_PASS,
    DEMO_CUSTOMER_EMAIL,
    DEMO_CUSTOMER_PASS,
    ACCENT_PRESETS,
    todayIso,
    addDaysIso,
    dayOfWeekIndex,
    upcomingDateChips,
    friendlyDate,
    formatTime12,
    formatInr,
    buildUpiUri,
    computeDiscountedPrice,
    computeDaySlots,
    serviceImagePath,
    validators,
    loadPrefs,
    savePrefs,
    initStore,
    authRepo,
    serviceRepo,
    bookingRepo,
    notificationRepo,
    settingsRepo
  };
})(window);
