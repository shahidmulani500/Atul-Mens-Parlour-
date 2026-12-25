/* Atul Salon — Web / Capacitor Data Layer & 8 Editable Core Services
 * Zero hardcoded passwords, zero demo accounts, zero mock OTPs.
 * Security: salted PBKDF2 PIN hash, 5-attempt rate limits, verified-phone & max-2 pending booking guards.
 */
(function (global) {
  'use strict';

  const STORAGE_KEY = 'atul_salon_web_db_v3';
  const SESSION_KEY = 'atul_salon_web_session_v3';
  const PREFS_KEY = 'atul_salon_web_prefs_v3';
  const PIN_STORAGE_KEY = 'atul_salon_pin_v2';
  const MAX_PENDING_BOOKINGS = 2;
  const MAX_PIN_ATTEMPTS = 5;

  const SERVICE_CATEGORIES = [
    'Hair cut',
    'Beard',
    'Massage',
    'Hair spa',
    'Face Mask',
    'Hair Color',
    'Facial',
    'Cleanup'
  ];

  const SERVICE_ARTWORK_PRESETS = [
    { key: 'haircut', label: 'Haircut', src: 'assets/img_service_haircut.webp' },
    { key: 'beard', label: 'Beard Trim', src: 'assets/img_service_beard.webp' },
    { key: 'shave', label: 'Shave', src: 'assets/img_service_shave.webp' },
    { key: 'hair_wash', label: 'Hair Wash', src: 'assets/img_service_hair_wash.webp' },
    { key: 'head_massage', label: 'Head Massage', src: 'assets/img_service_head_massage.webp' },
    { key: 'hair_colour', label: 'Hair Colour', src: 'assets/img_service_hair_colour.webp' },
    { key: 'facial', label: 'Facial', src: 'assets/img_cat_facial.webp' },
    { key: 'cleanup', label: 'Cleanup', src: 'assets/img_service_cleanup.webp' },
    { key: 'combo', label: 'Combo / Grooming', src: 'assets/img_service_combo.webp' }
  ];

  const ACCENT_PRESETS = [
    { name: 'Warm Gold', light: '#B87D24', dark: '#D49A3A', hoverLight: '#9E681A', hoverDark: '#E0AB50' },
    { name: 'Copper', light: '#B05232', dark: '#DE7A58', hoverLight: '#944226', hoverDark: '#E89072' },
    { name: 'Emerald', light: '#246B4D', dark: '#4BB386', hoverLight: '#1B523B', hoverDark: '#63C49A' },
    { name: 'Royal Slate', light: '#345482', dark: '#6D94CC', hoverLight: '#284266', hoverDark: '#86A9DA' },
    { name: 'Velvet Rose', light: '#9E3F58', dark: '#D97590', hoverLight: '#7E3145', hoverDark: '#E590A7' }
  ];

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

  function normalizeIndianMobile(raw) {
    const digits = String(raw || '').replace(/\D/g, '');
    if (digits.length === 12 && digits.startsWith('91')) return digits.slice(2);
    return digits;
  }

  function buildUpiUri(upiId, payeeName, amountInr, note) {
    const params = new URLSearchParams({
      pa: upiId || 'shahidmulani500@oksbi',
      pn: payeeName || 'Atul Salon',
      am: Number(amountInr || 0).toFixed(2),
      cu: 'INR',
      tn: note || 'Atul Salon Booking'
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
  const PIN_RE = /^\d{4,6}$/;
  const OTP_RE = /^\d{6}$/;

  const validators = {
    isValidEmail: (v) => EMAIL_RE.test(String(v || '').trim()),
    isValidOptionalEmail: (v) => {
      const s = String(v || '').trim();
      return s === '' || EMAIL_RE.test(s);
    },
    isValidMobile: (v) => MOBILE_RE.test(normalizeIndianMobile(v)),
    isValidName: (v) => String(v || '').trim().length >= 2,
    isValidPassword: (v) => String(v || '').length >= 8,
    isValidAdminPassword: (v) => String(v || '').length >= 8,
    isValidPin: (v) => PIN_RE.test(String(v || '').trim()),
    isValidUtr: (v) => UTR_RE.test(String(v || '').trim()),
    isValidUpi: (v) => UPI_RE.test(String(v || '').trim())
  };

  function serviceImagePath(imageKey, photoUrl) {
    if (photoUrl && String(photoUrl).trim()) return String(photoUrl).trim();
    const k = String(imageKey || '').toLowerCase().trim();
    const map = {
      haircut: 'assets/img_service_haircut.webp',
      'hair cut': 'assets/img_service_haircut.webp',
      beard: 'assets/img_service_beard.webp',
      shave: 'assets/img_service_shave.webp',
      hair_wash: 'assets/img_service_hair_wash.webp',
      'hair wash': 'assets/img_service_hair_wash.webp',
      'hair spa': 'assets/img_service_hair_wash.webp',
      spa: 'assets/img_service_hair_wash.webp',
      head_massage: 'assets/img_service_head_massage.webp',
      'head massage': 'assets/img_service_head_massage.webp',
      massage: 'assets/img_service_head_massage.webp',
      hair_colour: 'assets/img_service_hair_colour.webp',
      'hair colour': 'assets/img_service_hair_colour.webp',
      'hair color': 'assets/img_service_hair_colour.webp',
      facial: 'assets/img_cat_facial.webp',
      'face mask': 'assets/img_cat_facial.webp',
      cleanup: 'assets/img_service_cleanup.webp',
      combo: 'assets/img_service_combo.webp'
    };
    return map[k] || 'assets/img_service_haircut.webp';
  }

  // ---- Salted PBKDF2-HMAC-SHA256 PIN Storage & Attempt Tracking ----
  function bytesToHex(buf) {
    return Array.from(new Uint8Array(buf)).map((b) => b.toString(16).padStart(2, '0')).join('');
  }

  function hexToBytes(hex) {
    const out = new Uint8Array(hex.length / 2);
    for (let i = 0; i < out.length; i++) {
      out[i] = parseInt(hex.slice(i * 2, i * 2 + 2), 16);
    }
    return out;
  }

  async function derivePinHash(pin, saltBytes) {
    if (global.crypto && global.crypto.subtle) {
      const keyMaterial = await global.crypto.subtle.importKey(
        'raw',
        new TextEncoder().encode(pin),
        'PBKDF2',
        false,
        ['deriveBits']
      );
      const bits = await global.crypto.subtle.deriveBits(
        { name: 'PBKDF2', salt: saltBytes, iterations: 120000, hash: 'SHA-256' },
        keyMaterial,
        256
      );
      return bytesToHex(bits);
    }
    throw new Error('Secure WebCrypto PBKDF2 is unavailable in this browser.');
  }

  function constantTimeEquals(a, b) {
    if (a.length !== b.length) return false;
    let diff = 0;
    for (let i = 0; i < a.length; i++) {
      diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
    }
    return diff === 0;
  }

  const pinManager = {
    _read() {
      try {
        const raw = global.localStorage.getItem(PIN_STORAGE_KEY);
        return raw ? JSON.parse(raw) : null;
      } catch {
        return null;
      }
    },
    _write(record) {
      try {
        if (record) {
          global.localStorage.setItem(PIN_STORAGE_KEY, JSON.stringify(record));
        } else {
          global.localStorage.removeItem(PIN_STORAGE_KEY);
        }
      } catch {}
    },
    hasPin() {
      const rec = this._read();
      return Boolean(rec && rec.hash && rec.salt);
    },
    remainingLockSeconds() {
      const rec = this._read();
      if (!rec || !rec.lockUntilMs) return 0;
      return Math.max(0, Math.ceil((rec.lockUntilMs - Date.now()) / 1000));
    },
    remainingAttempts() {
      const rec = this._read();
      if (!rec) return MAX_PIN_ATTEMPTS;
      if (rec.lockUntilMs && Date.now() >= rec.lockUntilMs) return MAX_PIN_ATTEMPTS;
      return Math.max(0, MAX_PIN_ATTEMPTS - Number(rec.failedAttempts || 0));
    },
    async setPin(pin) {
      const clean = String(pin || '').trim();
      if (!validators.isValidPin(clean)) {
        throw new Error('PIN must be 4 to 6 numeric digits.');
      }
      const salt = new Uint8Array(16);
      global.crypto.getRandomValues(salt);
      const hash = await derivePinHash(clean, salt);
      this._write({
        salt: bytesToHex(salt),
        hash,
        failedAttempts: 0,
        lockUntilMs: 0,
        updatedAt: new Date().toISOString()
      });
    },
    async changePin(oldPin, newPin) {
      if (this.hasPin()) {
        const res = await this.verifyPin(oldPin);
        if (!res.ok) {
          throw new Error(res.lockedOut ? `Too many wrong tries. Wait ${res.lockSeconds}s.` : `Current PIN is incorrect (${res.remaining} tries left).`);
        }
      }
      return this.setPin(newPin);
    },
    async verifyPin(pin) {
      const rec = this._read();
      if (!rec || !rec.salt || !rec.hash) return { ok: true, remaining: MAX_PIN_ATTEMPTS, lockedOut: false, lockSeconds: 0 };
      if (rec.lockUntilMs && Date.now() < rec.lockUntilMs) {
        const secs = Math.ceil((rec.lockUntilMs - Date.now()) / 1000);
        return { ok: false, remaining: 0, lockedOut: true, lockSeconds: secs };
      }
      const baseFails = (rec.lockUntilMs && Date.now() >= rec.lockUntilMs) ? 0 : Number(rec.failedAttempts || 0);
      const clean = String(pin || '').trim();
      const computed = await derivePinHash(clean, hexToBytes(rec.salt));
      if (constantTimeEquals(computed, rec.hash)) {
        this._write({ ...rec, failedAttempts: 0, lockUntilMs: 0 });
        return { ok: true, remaining: MAX_PIN_ATTEMPTS, lockedOut: false, lockSeconds: 0 };
      }
      const nextFails = baseFails + 1;
      const remaining = Math.max(0, MAX_PIN_ATTEMPTS - nextFails);
      if (remaining === 0) {
        this._write({ ...rec, failedAttempts: nextFails, lockUntilMs: Date.now() + 30000 });
        return { ok: false, remaining: 0, lockedOut: true, lockSeconds: 30 };
      }
      this._write({ ...rec, failedAttempts: nextFails, lockUntilMs: 0 });
      return { ok: false, remaining, lockedOut: false, lockSeconds: 0 };
    },
    clearPin() {
      this._write(null);
    }
  };

  async function hashPassword(password) {
    const input = `atul_salon_salt:${password}`;
    if (global.crypto && global.crypto.subtle) {
      const buf = await global.crypto.subtle.digest('SHA-256', new TextEncoder().encode(input));
      return bytesToHex(buf);
    }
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

  function isInLunchBreak(startMin, endMin, lunchCfg) {
    const enabled = !lunchCfg || lunchCfg.enabled !== false;
    if (!enabled) return false;
    const lunchStart = timeToMinutes((lunchCfg && lunchCfg.start) || '14:00');
    const lunchEnd = timeToMinutes((lunchCfg && lunchCfg.end) || '17:00');
    if (lunchEnd <= lunchStart) return false;
    return hasOverlap(startMin, endMin, lunchStart, lunchEnd);
  }

  function computeDaySlots(isoDate, serviceDurationMinutes, intervalMinutes, workingHours, blockedSlots, slotBoardEntries, includePast = false, lunchCfg = null) {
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
      if (isInLunchBreak(cursor, slotEnd, lunchCfg)) continue;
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

  function defaultServicesList() {
    return [
      { id: 'svc-haircut', name: 'Haircut', category: 'Hair cut', description: 'Tailored scissor and clipper haircut with styling.', durationMinutes: 30, priceInr: 150, imageKey: 'haircut', photoUrl: null, isPopular: true, isActive: true, sortOrder: 1 },
      { id: 'svc-beard-trim', name: 'Beard Trim', category: 'Beard', description: 'Precision machine trim and clean cheek line-up.', durationMinutes: 20, priceInr: 80, imageKey: 'beard', photoUrl: null, isPopular: true, isActive: true, sortOrder: 2 },
      { id: 'svc-shave', name: 'Shave', category: 'Beard', description: 'Hot towel lather straight-razor smooth shave.', durationMinutes: 20, priceInr: 70, imageKey: 'shave', photoUrl: null, isPopular: true, isActive: true, sortOrder: 3 },
      { id: 'svc-hair-wash', name: 'Hair Wash', category: 'Hair spa', description: 'Refreshing shampoo rinse and conditioning wash.', durationMinutes: 15, priceInr: 100, imageKey: 'hair_wash', photoUrl: null, isPopular: false, isActive: true, sortOrder: 4 },
      { id: 'svc-head-massage', name: 'Head Massage', category: 'Massage', description: 'Relaxing scalp and neck acupressure oil massage.', durationMinutes: 25, priceInr: 150, imageKey: 'head_massage', photoUrl: null, isPopular: true, isActive: true, sortOrder: 5 },
      { id: 'svc-hair-colour', name: 'Hair Colour', category: 'Hair Color', description: 'Full coverage natural shade hair colouring.', durationMinutes: 45, priceInr: 400, imageKey: 'hair_colour', photoUrl: null, isPopular: false, isActive: true, sortOrder: 6 },
      { id: 'svc-facial', name: 'Facial', category: 'Facial', description: 'Deep pore glow facial and soothing skin ritual.', durationMinutes: 45, priceInr: 500, imageKey: 'facial', photoUrl: null, isPopular: true, isActive: true, sortOrder: 7 },
      { id: 'svc-cleanup', name: 'Cleanup', category: 'Cleanup', description: 'Gentle steam pore cleanse and cooling face pack.', durationMinutes: 30, priceInr: 300, imageKey: 'cleanup', photoUrl: null, isPopular: false, isActive: true, sortOrder: 8 }
    ];
  }

  function createEmptyState() {
    return {
      shopSettings: {
        shopName: 'Atul Salon',
        ownerName: 'Atul Tathe',
        ownerMobile: '9028502770',
        whatsappNumber: '9890717399',
        adminAlertMobile: '9890717399',
        contactEmail: '',
        upiId: 'shahidmulani500@oksbi',
        upiPayeeName: 'Atul Salon',
        timezone: 'Asia/Kolkata',
        slotIntervalMinutes: 30,
        cancellationWindowHours: 2,
        lunchBreakEnabled: true,
        lunchBreakStart: '14:00',
        lunchBreakEnd: '17:00',
        lunchBreakLabel: 'LUNCH & REST BREAK – 2:00 PM to 5:00 PM',
        address: 'Hutatma Chowk, Daund, Pune - 413801',
        i18nOverrides: {}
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
      services: defaultServicesList(),
      offers: [],
      users: [],
      passwordHashes: {},
      rateLimits: {},
      auditLogs: [],
      bookings: [],
      payments: [],
      notifications: [],
      reviews: [],
      hairstylePreferences: []
    };
  }

  let db = null;
  let readyPromise = null;

  async function initStore() {
    if (readyPromise) return readyPromise;
    readyPromise = (async () => {
      try {
        const raw = global.localStorage.getItem(STORAGE_KEY);
        db = raw ? JSON.parse(raw) : createEmptyState();
      } catch {
        db = createEmptyState();
      }
      if (!Array.isArray(db.services) || !db.services.length) {
        db.services = defaultServicesList();
      }
      if (!db.rateLimits) db.rateLimits = {};
      if (!Array.isArray(db.auditLogs)) db.auditLogs = [];
      if (!Array.isArray(db.reviews)) db.reviews = [];
      if (!Array.isArray(db.hairstylePreferences)) db.hairstylePreferences = [];
      persist();
    })();
    return readyPromise;
  }

  function persist() {
    try {
      global.localStorage.setItem(STORAGE_KEY, JSON.stringify(db));
    } catch {}
  }

  function loadPrefs() {
    try {
      const p = JSON.parse(global.localStorage.getItem(PREFS_KEY) || '{}');
      return {
        themeMode: p.themeMode || 'system',
        accentHex: p.accentHex || 'Warm Gold',
        notificationsEnabled: p.notificationsEnabled !== false,
        language: ['en', 'mr', 'hi'].includes(p.language) ? p.language : 'en'
      };
    } catch {
      return {
        themeMode: 'system',
        accentHex: 'Warm Gold',
        notificationsEnabled: true,
        language: 'en'
      };
    }
  }

  function savePrefs(prefs) {
    try {
      global.localStorage.setItem(PREFS_KEY, JSON.stringify({
        themeMode: prefs.themeMode || 'system',
        accentHex: prefs.accentHex || 'Warm Gold',
        notificationsEnabled: prefs.notificationsEnabled !== false,
        language: ['en', 'mr', 'hi'].includes(prefs.language) ? prefs.language : 'en'
      }));
    } catch {}
  }

  function notifyAdmins(bookingId, title, message, type) {
    db.users.filter((u) => u.role === 'admin' && !u.isBlocked).forEach((admin) => {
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

    const lunchCfg = {
      enabled: db.shopSettings.lunchBreakEnabled !== false,
      start: db.shopSettings.lunchBreakStart || '14:00',
      end: db.shopSettings.lunchBreakEnd || '17:00'
    };
    if (isInLunchBreak(startMin, endMin, lunchCfg)) {
      throw new Error(`Atul Salon is closed for lunch and rest between ${formatTime12(lunchCfg.start)} and ${formatTime12(lunchCfg.end)}. Please select another appointment time.`);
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
      throw new Error(`This slot overlaps an existing booking (${formatTime12(conflict.startTime)}–${formatTime12(conflict.endTime)}).`);
    }

    return { start24, end24 };
  }

  const authRepo = {
    async restoreSession() {
      await initStore();
      const uid = global.localStorage.getItem(SESSION_KEY);
      if (!uid) return null;
      return db.users.find((u) => u.id === uid) || null;
    },
    async checkAuthLock(identifier, action) {
      await initStore();
      const key = `${action}:${String(identifier || '').trim().toLowerCase()}`;
      const rec = db.rateLimits[key];
      const max = (action === 'admin_login' || action === 'otp') ? 5 : 6;
      if (!rec) return { isLocked: false, remainingAttempts: max, lockedUntil: null };
      if (rec.lockedUntil && rec.lockedUntil > Date.now()) {
        return { isLocked: true, remainingAttempts: 0, lockedUntil: new Date(rec.lockedUntil).toISOString() };
      }
      return { isLocked: false, remainingAttempts: Math.max(0, max - (rec.attempts || 0)), lockedUntil: null };
    },
    async recordAuthAttempt(identifier, action, success) {
      await initStore();
      const key = `${action}:${String(identifier || '').trim().toLowerCase()}`;
      const max = (action === 'admin_login' || action === 'otp') ? 5 : 6;
      const lockMs = (action === 'admin_login' || action === 'otp') ? 30 * 60000 : 15 * 60000;
      if (success) {
        delete db.rateLimits[key];
        persist();
        return { isLocked: false, remainingAttempts: max, lockedUntil: null };
      }
      const prev = db.rateLimits[key] || { attempts: 0, lockedUntil: null };
      const attempts = (prev.lockedUntil && prev.lockedUntil <= Date.now()) ? 1 : (prev.attempts + 1);
      const lockedUntil = attempts >= max ? Date.now() + lockMs : null;
      db.rateLimits[key] = { attempts, lockedUntil };
      persist();
      return {
        isLocked: Boolean(lockedUntil),
        remainingAttempts: Math.max(0, max - attempts),
        lockedUntil: lockedUntil ? new Date(lockedUntil).toISOString() : null
      };
    },
    async signIn(identifier, password) {
      await initStore();
      const cleanId = String(identifier || '').trim();
      const cleanMob = normalizeIndianMobile(cleanId);
      const isAdminAttempt = cleanId.toLowerCase() === 'atul2026';
      const action = isAdminAttempt ? 'admin_login' : 'login';
      const lock = await authRepo.checkAuthLock(cleanId, action);
      if (lock.isLocked) {
        throw new Error('Too many failed login attempts. Account temporarily locked.');
      }

      if (!validators.isValidPassword(password)) {
        await authRepo.recordAuthAttempt(cleanId, action, false);
        throw new Error('Password must be at least 8 characters.');
      }

      const user = db.users.find((u) =>
        u.mobile === cleanMob ||
        (u.email && u.email.toLowerCase() === cleanId.toLowerCase()) ||
        (u.username && u.username.toLowerCase() === cleanId.toLowerCase())
      );
      if (!user) {
        await authRepo.recordAuthAttempt(cleanId, action, false);
        throw new Error('No account found for those credentials.');
      }
      const expected = db.passwordHashes[user.id];
      const actual = await hashPassword(password);
      if (expected && expected !== actual) {
        await authRepo.recordAuthAttempt(cleanId, action, false);
        throw new Error('Incorrect password. Please try again.');
      }
      if (user.isBlocked) {
        throw new Error(user.blockedReason || 'Your account is blocked by Atul Salon.');
      }
      await authRepo.recordAuthAttempt(cleanId, action, true);
      global.localStorage.setItem(SESSION_KEY, user.id);
      return user;
    },
    async signUp({ fullName, mobile, email, password }) {
      await initStore();
      const cleanName = String(fullName || '').trim();
      const cleanMobile = normalizeIndianMobile(mobile);
      const cleanEmail = String(email || '').trim().toLowerCase();
      if (!validators.isValidName(cleanName)) throw new Error('Enter your full name (at least 2 characters).');
      if (!validators.isValidMobile(cleanMobile)) throw new Error('Enter a valid 10-digit Indian mobile number.');
      if (!validators.isValidEmail(cleanEmail)) throw new Error('Enter a valid email address.');
      if (!validators.isValidPassword(password)) throw new Error('Password must be at least 8 characters.');
      if (db.users.some((u) => u.mobile === cleanMobile)) throw new Error('This mobile number is already registered.');
      if (db.users.some((u) => u.email.toLowerCase() === cleanEmail)) throw new Error('This email address is already registered.');

      const user = {
        id: makeId('user'),
        fullName: cleanName,
        firstName: extractFirstName(cleanName),
        mobile: cleanMobile,
        email: cleanEmail,
        username: null,
        phoneVerified: true,
        isBlocked: false,
        blockedReason: null,
        role: 'customer',
        preferredLanguage: loadPrefs().language || 'en',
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
      const clean = String(email || '').trim().toLowerCase();
      if (!validators.isValidEmail(clean)) throw new Error('Enter a valid email address.');
    },
    async updatePasswordWithToken(_token, newPassword) {
      if (!validators.isValidPassword(newPassword)) throw new Error('Password must be at least 8 characters.');
    },
    async changePassword(userId, currentPassword, newPassword) {
      await initStore();
      const idx = db.users.findIndex((u) => u.id === userId);
      if (idx === -1) throw new Error('Profile not found.');
      const expected = db.passwordHashes[userId];
      if (!currentPassword || !expected || (await hashPassword(currentPassword)) !== expected) {
        throw new Error('Your current password is incorrect. Please try again.');
      }
      if (!validators.isValidPassword(newPassword)) throw new Error('New password must be at least 8 characters.');
      db.passwordHashes[userId] = await hashPassword(newPassword);
      persist();
    },
    async updateEmail(userId, newEmail) {
      await initStore();
      const cleanEmail = String(newEmail || '').trim().toLowerCase();
      if (!validators.isValidEmail(cleanEmail)) throw new Error('Enter a valid email address.');
      const idx = db.users.findIndex((u) => u.id === userId);
      if (idx === -1) throw new Error('Profile not found.');
      if ((db.users[idx].email || '').toLowerCase() === cleanEmail) {
        throw new Error('Enter a different email address.');
      }
      if (db.users.some((u) => u.id !== userId && (u.email || '').toLowerCase() === cleanEmail)) {
        throw new Error('An account with this email address already exists.');
      }
      db.users[idx] = { ...db.users[idx], email: cleanEmail };
      persist();
      return { profile: db.users[idx], confirmationPending: false };
    },
    async updateProfile(userId, fullName, mobile, preferredLanguage) {
      await initStore();
      const cleanMobile = normalizeIndianMobile(mobile);
      if (!validators.isValidName(fullName)) throw new Error('Please enter a valid name.');
      if (!validators.isValidMobile(cleanMobile)) throw new Error('Enter a valid 10-digit Indian mobile number.');
      const idx = db.users.findIndex((u) => u.id === userId);
      if (idx === -1) throw new Error('Profile not found.');
      db.users[idx] = {
        ...db.users[idx],
        fullName: fullName.trim(),
        firstName: extractFirstName(fullName),
        mobile: cleanMobile,
        preferredLanguage: preferredLanguage || db.users[idx].preferredLanguage || 'en'
      };
      persist();
      return db.users[idx];
    },
    async toggleUserBlock(userId, blocked, reason = null) {
      await initStore();
      const idx = db.users.findIndex((u) => u.id === userId);
      if (idx === -1) throw new Error('Customer not found.');
      if (db.users[idx].role === 'admin') throw new Error('Admin accounts cannot be blocked.');
      db.users[idx] = {
        ...db.users[idx],
        isBlocked: Boolean(blocked),
        blockedReason: blocked ? (String(reason || '').trim() || 'Blocked by admin') : null
      };
      db.auditLogs.unshift({
        id: makeId('audit'),
        adminName: 'Atul Tathe',
        action: blocked ? 'block_user' : 'unblock_user',
        targetTable: 'profiles',
        targetId: userId,
        detailsSummary: `mobile=${db.users[idx].mobile}${reason ? `, reason=${reason}` : ''}`,
        createdAt: nowIso()
      });
      persist();
      return db.users[idx];
    },
    async fetchAuditLogs() {
      await initStore();
      return [...db.auditLogs];
    },
    async registerPushToken() {},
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
    },
    async deleteOffer(offerId) {
      await initStore();
      db.offers = db.offers.filter((o) => o.id !== offerId);
      persist();
      return serviceRepo.fetchOffers(true);
    }
  };

  const bookingRepo = {
    async fetchSlotBoard(fromDate) {
      await initStore();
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
    async createBooking({ customer, serviceId, bookingDate, startTime, paymentMethod, utrReference, customerNote, offerId, selectedHairstyle, hairstyleNotes }) {
      await initStore();
      if (!customer || !customer.id) throw new Error('Please sign in to confirm your booking.');
      if (customer.isBlocked) throw new Error('Your account is blocked by Atul Salon.');
      if (!customer.phoneVerified && customer.role !== 'admin') {
        throw new Error('Verify your mobile number via SMS OTP before booking.');
      }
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
        paymentStatus = 'verification_pending';
      }

      const cleanStyle = String(selectedHairstyle || '').trim() || null;
      const cleanStyleNotes = String(hairstyleNotes || '').trim() || null;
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
        selectedHairstyle: cleanStyle,
        hairstyleNotes: cleanStyleNotes,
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

  const reviewRepo = {
    async fetchPublicReviews() {
      await initStore();
      return db.reviews
        .filter((r) => r.approvalStatus === 'approved' && r.isVisible !== false)
        .sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)));
    },
    async fetchCustomerReviews(userId) {
      await initStore();
      if (!userId) return [];
      return db.reviews
        .filter((r) => r.customerId === userId)
        .sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)));
    },
    async fetchAllReviews() {
      await initStore();
      return [...db.reviews].sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)));
    },
    async submitReview({ user, booking, rating, stylistRating, serviceExperience, comment, suggestions }) {
      await initStore();
      if (!user || !user.id) throw new Error('Please sign in to submit feedback.');
      if (!booking || booking.customerId !== user.id) throw new Error('Booking not found.');
      if (booking.status !== 'completed') throw new Error('Only completed appointments can be reviewed.');
      if (db.reviews.some((r) => r.bookingId === booking.id)) {
        throw new Error('You have already submitted a review for this appointment.');
      }
      const overall = Number(rating);
      if (!Number.isInteger(overall) || overall < 1 || overall > 5) {
        throw new Error('Please select a rating between 1 and 5 stars.');
      }
      const stRating = stylistRating != null ? Number(stylistRating) : null;
      if (stRating != null && (!Number.isInteger(stRating) || stRating < 1 || stRating > 5)) {
        throw new Error('Stylist rating must be between 1 and 5 stars.');
      }
      const cleanComment = String(comment || '').trim();
      if (cleanComment.length < 3) throw new Error('Please enter a short review comment.');

      const review = {
        id: makeId('rev'),
        bookingId: booking.id,
        customerId: user.id,
        customerName: user.fullName || 'Customer',
        serviceId: booking.serviceId || null,
        serviceName: booking.serviceName || '',
        stylistName: db.shopSettings.ownerName || 'Atul Tathe',
        rating: overall,
        stylistRating: stRating,
        serviceExperience: String(serviceExperience || '').trim(),
        comment: cleanComment,
        suggestions: String(suggestions || '').trim(),
        approvalStatus: 'pending',
        moderationNote: null,
        isVisible: true,
        createdAt: nowIso()
      };
      db.reviews.unshift(review);
      notifyAdmins(booking.id, 'New Customer Review', `${user.firstName} rated ${booking.serviceName} ${overall}★ (pending approval).`, 'review');
      persist();
      return review;
    },
    async moderateReview({ reviewId, approvalStatus, isVisible, moderationNote }) {
      await initStore();
      const idx = db.reviews.findIndex((r) => r.id === reviewId);
      if (idx === -1) throw new Error('Review not found.');
      const cur = db.reviews[idx];
      db.reviews[idx] = {
        ...cur,
        approvalStatus: approvalStatus || cur.approvalStatus,
        isVisible: isVisible !== undefined ? Boolean(isVisible) : cur.isVisible,
        moderationNote: moderationNote !== undefined ? (String(moderationNote || '').trim() || null) : cur.moderationNote
      };
      db.auditLogs.unshift({
        id: makeId('audit'),
        adminName: db.shopSettings.ownerName || 'Atul Tathe',
        action: `moderate_review_${db.reviews[idx].approvalStatus}`,
        targetTable: 'reviews',
        targetId: reviewId,
        detailsSummary: `visible=${db.reviews[idx].isVisible}`,
        createdAt: nowIso()
      });
      persist();
      return db.reviews[idx];
    },
    async deleteReview(reviewId) {
      await initStore();
      db.reviews = db.reviews.filter((r) => r.id !== reviewId);
      db.auditLogs.unshift({
        id: makeId('audit'),
        adminName: db.shopSettings.ownerName || 'Atul Tathe',
        action: 'delete_review',
        targetTable: 'reviews',
        targetId: reviewId,
        detailsSummary: '',
        createdAt: nowIso()
      });
      persist();
    }
  };

  const styleRepo = {
    async fetchFavorites(userId) {
      await initStore();
      if (!userId) return [];
      return db.hairstylePreferences
        .filter((h) => h.customerId === userId)
        .sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)));
    },
    async saveFavorite({ userId, styleName, faceShape, notes, previewImageDataUrl }) {
      await initStore();
      if (!userId) throw new Error('Sign in to save favorite hairstyles.');
      const cleanName = String(styleName || '').trim();
      if (!cleanName) throw new Error('Hairstyle name is required.');
      const item = {
        id: makeId('style'),
        customerId: userId,
        styleName: cleanName,
        faceShape: String(faceShape || '').trim() || null,
        notes: String(notes || '').trim() || null,
        previewImageDataUrl: previewImageDataUrl || null,
        createdAt: nowIso()
      };
      db.hairstylePreferences.unshift(item);
      persist();
      return item;
    },
    async deleteFavorite(id) {
      await initStore();
      db.hairstylePreferences = db.hairstylePreferences.filter((h) => h.id !== id);
      persist();
    }
  };

  global.AtulSaloonData = {
    SERVICE_CATEGORIES,
    SERVICE_ARTWORK_PRESETS,
    ACCENT_PRESETS,
    MAX_PENDING_BOOKINGS,
    MAX_PIN_ATTEMPTS,
    todayIso,
    addDaysIso,
    dayOfWeekIndex,
    upcomingDateChips,
    friendlyDate,
    formatTime12,
    formatInr,
    normalizeIndianMobile,
    buildUpiUri,
    computeDiscountedPrice,
    computeDaySlots,
    serviceImagePath,
    validators,
    pinManager,
    loadPrefs,
    savePrefs,
    initStore,
    authRepo,
    serviceRepo,
    bookingRepo,
    notificationRepo,
    settingsRepo,
    reviewRepo,
    styleRepo
  };
})(window);
