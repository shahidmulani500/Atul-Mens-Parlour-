/* Atul Salon — Personalized Website (Alabaster & Obsidian + Warm Gold) */
(function () {
  'use strict';

  const D = window.AtulSaloonData;

  // XSS-safe HTML escaping for every dynamic value
  function esc(val) {
    return String(val == null ? '' : val)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function hexToRgba(hex, alpha) {
    const clean = hex.replace('#', '');
    const r = parseInt(clean.slice(0, 2), 16);
    const g = parseInt(clean.slice(2, 4), 16);
    const b = parseInt(clean.slice(4, 6), 16);
    return `rgba(${r}, ${g}, ${b}, ${alpha})`;
  }

  const state = {
    page: 'home', // home | book | gallery | contact | bookings | notifications | profile | auth | admin
    prefs: D.loadPrefs(),
    user: null,
    shopSettings: null,
    workingHours: [],
    blockedSlots: [],
    services: [],
    offers: [],
    slotBoard: [],
    bookings: [],
    notifications: [],
    adminCustomers: [],
    adminPayments: [],

    // UI filters
    searchQuery: '',
    selectedCategory: 'All',
    showFullMenu: false,
    selectedDate: D.todayIso(),
    selectedServiceId: null,
    selectedSlotTime: null,
    selectedOfferId: null,
    applyOffer: true,
    paymentMethod: 'upi',
    utrRef: '',
    customerNote: '',
    bookingsTab: 'upcoming',
    authMode: 'login',
    adminTab: 'appointments',
    adminFilter: 'all',
    errorMsg: null
  };

  let deferredInstallPrompt = null;
  let toastTimer = null;

  // ---- Theme & Accent ----
  function resolveIsDark() {
    if (state.prefs.themeMode === 'dark') return true;
    if (state.prefs.themeMode === 'light') return false;
    return window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
  }

  function applyTheme() {
    const dark = resolveIsDark();
    document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
    const preset = D.ACCENT_PRESETS.find((p) => p.name === state.prefs.accentHex) || D.ACCENT_PRESETS[0];
    const root = document.documentElement.style;
    root.setProperty('--accent', dark ? preset.dark : preset.light);
    root.setProperty('--accent-hover', dark ? preset.hoverDark : preset.hoverLight);
    root.setProperty('--accent-soft', hexToRgba(dark ? preset.dark : preset.light, dark ? 0.16 : 0.12));
    root.setProperty('--on-accent', dark ? '#11100F' : '#FFFFFF');
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', dark ? '#11100F' : preset.light);
  }

  // ---- Feedback ----
  function showToast(msg) {
    const el = document.getElementById('toast');
    el.textContent = msg;
    el.classList.remove('hidden');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add('hidden'), 3200);
  }

  function setError(msg) {
    state.errorMsg = msg;
    const banner = document.getElementById('error-banner');
    const txt = document.getElementById('error-banner-text');
    if (msg) {
      txt.textContent = msg;
      banner.classList.remove('hidden');
    } else {
      banner.classList.add('hidden');
    }
  }

  function openModal(html) {
    document.getElementById('modal-content').innerHTML = html;
    document.getElementById('modal-backdrop').classList.remove('hidden');
  }

  function closeModal() {
    document.getElementById('modal-backdrop').classList.add('hidden');
    document.getElementById('modal-content').innerHTML = '';
  }

  // ---- Data Sync ----
  async function refreshData() {
    const isAdmin = state.user && state.user.role === 'admin';
    state.shopSettings = await D.settingsRepo.fetchShopSettings();
    state.workingHours = await D.settingsRepo.fetchWorkingHours();
    state.blockedSlots = await D.settingsRepo.fetchBlockedSlots();
    state.services = await D.serviceRepo.fetchServices(isAdmin);
    state.offers = await D.serviceRepo.fetchOffers(isAdmin);
    state.slotBoard = await D.bookingRepo.fetchSlotBoard(D.todayIso());
    state.bookings = state.user ? await D.bookingRepo.fetchBookings(state.user.id, isAdmin) : [];
    state.notifications = state.user ? await D.notificationRepo.fetchNotifications(state.user.id) : [];
    state.adminCustomers = isAdmin ? await D.authRepo.fetchAllCustomers() : [];
    state.adminPayments = isAdmin ? await D.bookingRepo.fetchPayments() : [];

    if (!state.selectedServiceId || !state.services.some((s) => s.id === state.selectedServiceId && s.isActive)) {
      const firstActive = state.services.find((s) => s.isActive);
      state.selectedServiceId = firstActive ? firstActive.id : null;
    }
  }

  function navigate(page, opts = {}) {
    if (page === 'admin' && (!state.user || state.user.role !== 'admin')) {
      showToast('Admin access required.');
      return;
    }
    if (opts.serviceId) state.selectedServiceId = opts.serviceId;
    if (opts.date) state.selectedDate = opts.date;
    if (opts.slotTime !== undefined) state.selectedSlotTime = opts.slotTime;
    if (opts.offerId !== undefined) {
      state.selectedOfferId = opts.offerId;
      state.applyOffer = !!opts.offerId;
    }
    setError(null);
    state.page = page;
    window.scrollTo({ top: 0, behavior: 'smooth' });
    render();
  }

  function statusPill(status) {
    const map = {
      confirmed: ['Confirmed', 'pill-emerald'],
      accepted: ['Accepted', 'pill-emerald'],
      paid: ['Paid', 'pill-emerald'],
      completed: ['Completed', 'pill-emerald'],
      pending: ['Pending', 'pill-amber'],
      verification_pending: ['Verification pending', 'pill-amber'],
      rejected: ['Rejected', 'pill-danger'],
      cancelled: ['Cancelled', 'pill-neutral'],
      no_show: ['No-Show', 'pill-danger'],
      unpaid: ['Unpaid', 'pill-neutral']
    };
    const [label, cls] = map[status] || [status, 'pill-neutral'];
    return `<span class="pill ${cls}">${esc(label)}</span>`;
  }

  function shortCategoryLabel(cat) {
    const map = { Haircut: 'Hair', Beard: 'Beard', Package: 'Combo', Facial: 'Skin', 'Hair Spa': 'Spa', Massage: 'Massage', 'Hair Colour': 'Colour' };
    return map[cat] || cat;
  }

  function mapUrl() {
    const s = state.shopSettings;
    return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${s.shopName}, ${s.address}`)}`;
  }

  function whatsappUrl() {
    const s = state.shopSettings;
    const phone = s.ownerMobile.replace(/\D/g, '');
    return `https://wa.me/91${phone}?text=${encodeURIComponent(`Hi ${s.ownerName}, I would like to book a grooming slot at ${s.shopName}.`)}`;
  }

  function unreadCount() {
    return state.notifications.filter((n) => !n.isRead).length;
  }

  function copyText(text, label) {
    if (navigator.clipboard && navigator.clipboard.writeText) {
      navigator.clipboard.writeText(text).then(() => showToast(`${label} copied: ${text}`)).catch(() => showToast(text));
    } else {
      showToast(text);
    }
  }

  // ---- Navigation Renderers ----
  function renderTopAndBottomNav() {
    const isAdmin = state.user && state.user.role === 'admin';
    const desktopLinks = [
      { id: 'home', label: 'Home' },
      { id: 'book', label: 'Book Slot' },
      { id: 'gallery', label: 'Gallery' },
      { id: 'contact', label: 'Contact' }
    ];
    if (state.user) desktopLinks.push({ id: 'bookings', label: 'Bookings' });
    if (isAdmin) desktopLinks.push({ id: 'admin', label: 'Admin' });

    document.getElementById('desktop-nav').innerHTML = desktopLinks.map((l) => `
      <button type="button" class="top-nav-link ${state.page === l.id ? 'active' : ''}" data-nav="${l.id}">${esc(l.label)}</button>
    `).join('');

    const isDark = resolveIsDark();
    const unread = unreadCount();
    const themeIcon = isDark
      ? `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><circle cx="12" cy="12" r="5"/><path d="M12 1v2M12 21v2M4.22 4.22l1.42 1.42M18.36 18.36l1.42 1.42M1 12h2M21 12h2M4.22 19.78l1.42-1.42M18.36 5.64l1.42-1.42"/></svg>`
      : `<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z"/></svg>`;

    const bellHtml = state.user ? `
      <button type="button" class="icon-square-btn" data-nav="notifications" aria-label="Notifications">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.73 21a2 2 0 0 1-3.46 0"/></svg>
        ${unread > 0 ? '<span class="dot-badge"></span>' : ''}
      </button>
    ` : '';

    const authBtn = state.user
      ? `<button type="button" class="user-pill-btn" data-nav="profile">${esc(state.user.firstName)}</button>`
      : `<button type="button" class="btn btn-accent btn-sm" data-nav="auth">Login</button>`;

    document.getElementById('topbar-actions').innerHTML = `
      <button type="button" class="icon-square-btn" id="theme-quick-toggle" aria-label="Toggle dark mode">${themeIcon}</button>
      ${bellHtml}
      ${authBtn}
    `;

    // Mobile Bottom Nav
    const mobileTabs = [
      { id: 'home', label: 'Home', icon: `<path d="M3 9.5L12 3l9 6.5V20a1 1 0 0 1-1 1h-5v-6h-6v6H4a1 1 0 0 1-1-1z"/>` },
      { id: 'book', label: 'Book', icon: `<rect x="3" y="4" width="18" height="18" rx="2"/><line x1="16" y1="2" x2="16" y2="6"/><line x1="8" y1="2" x2="8" y2="6"/><line x1="3" y1="10" x2="21" y2="10"/>` },
      { id: 'bookings', label: 'Bookings', icon: `<path d="M9 5H7a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2"/><rect x="9" y="3" width="6" height="4" rx="1"/>` },
      { id: 'profile', label: 'Profile', icon: `<path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>` }
    ];
    if (isAdmin) {
      mobileTabs.push({ id: 'admin', label: 'Admin', icon: `<path d="M12 2l3 7h7l-5.5 4.2L18.5 21 12 16.8 5.5 21l2-7.8L2 9h7z"/>` });
    }
    document.getElementById('bottom-nav').innerHTML = mobileTabs.map((t) => `
      <button type="button" class="bottom-nav-btn ${state.page === t.id ? 'active' : ''}" data-nav="${t.id}">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${t.icon}</svg>
        <span>${t.label}</span>
      </button>
    `).join('');
  }

  // ---- Screen Renderers ----

  function renderHome() {
    const s = state.shopSettings;
    const offer = state.offers.find((o) => o.isActive);
    const categories = ['All', 'Haircut', 'Beard', 'Facial', 'Massage', 'Hair Spa', 'Hair Colour', 'Package'];
    const activeServices = state.services.filter((svc) => svc.isActive);
    const q = state.searchQuery.trim().toLowerCase();
    let visible = activeServices.filter((svc) => {
      const catOk = state.selectedCategory === 'All' || svc.category.toLowerCase() === state.selectedCategory.toLowerCase();
      const qOk = !q || svc.name.toLowerCase().includes(q) || svc.description.toLowerCase().includes(q) || svc.category.toLowerCase().includes(q);
      return catOk && qOk;
    });
    if (state.selectedCategory === 'All' && !q && !state.showFullMenu) {
      visible = visible.filter((svc) => svc.isPopular).slice(0, 5);
    }

    const weekday = state.workingHours.find((h) => h.dayOfWeek === 1);
    const weekend = state.workingHours.find((h) => h.dayOfWeek === 6);

    return `
      <!-- Editorial Hero Split -->
      <section class="hero-section">
        <div>
          <span class="eyebrow-pill">Walk-ins &amp; Online Slot Booking</span>
          <h1 class="hero-title">Sharp cuts, clean shaves, zero waiting at <span class="accent">${esc(s.shopName)}</span>.</h1>
          <p class="hero-lead">Crafted grooming by <strong>${esc(s.ownerName)}</strong>. Pick your service, view live slot availability, and reserve your chair in seconds.</p>
          <div class="hero-cta-row">
            <button type="button" class="btn btn-accent" data-nav="book">Book a Slot →</button>
            <a class="btn btn-outline" href="tel:${esc(s.ownerMobile)}">Call ${esc(s.ownerMobile)}</a>
            <a class="btn btn-whatsapp" href="${whatsappUrl()}" target="_blank" rel="noopener">WhatsApp</a>
          </div>
        </div>

        <aside class="highlights-card">
          <div class="highlights-head">
            <span class="highlights-label">TODAY'S HIGHLIGHTS</span>
            <span class="pill pill-emerald">Open Daily</span>
          </div>
          <div class="hours-pair">
            <div class="mini-box">
              <div class="lbl">Mon - Fri</div>
              <div class="val">${esc(weekday && weekday.isOpen ? `${D.formatTime12(weekday.openTime)} - ${D.formatTime12(weekday.closeTime)}` : 'Closed')}</div>
            </div>
            <div class="mini-box">
              <div class="lbl">Sat - Sun</div>
              <div class="val">${esc(weekend && weekend.isOpen ? `${D.formatTime12(weekend.openTime)} - ${D.formatTime12(weekend.closeTime)}` : 'Closed')}</div>
            </div>
          </div>
          <div class="address-box" data-open-map="1" role="button" tabindex="0" title="Open in Google Maps">
            ${esc(s.address)}
          </div>
          <p class="muted small">Browse freely. Login is only required to confirm a booking.</p>
        </aside>
      </section>

      <!-- Active Offer Banner -->
      ${offer ? `
        <section class="promo-banner">
          <div>
            <span class="promo-code-badge">${esc(offer.code || 'OFFER')}</span>
            <h3>${esc(offer.title)}</h3>
            <p class="muted small">${esc(offer.subtitle || `Apply code ${offer.code} while booking to save ${offer.discountPercent}%.`)}</p>
          </div>
          <button type="button" class="btn btn-outline" data-claim-offer="${esc(offer.id)}" data-offer-service="${esc(offer.serviceId || '')}">Apply &amp; Book</button>
        </section>
      ` : ''}

      <!-- Services & Prices Editorial Grid -->
      <section class="stack" style="gap: 20px;">
        <div class="section-head">
          <div>
            <h2>Services &amp; Prices</h2>
            <p>Transparent pricing in ₹ with dedicated time slots.</p>
          </div>
          <div class="search-box">
            <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" class="muted"><circle cx="11" cy="11" r="8"/><line x1="21" y1="21" x2="16.65" y2="16.65"/></svg>
            <input type="search" id="home-search" placeholder="Search haircut, beard, facial..." value="${esc(state.searchQuery)}" aria-label="Search services" />
          </div>
        </div>

        <div class="chip-row">
          ${categories.map((cat) => `
            <button type="button" class="chip ${state.selectedCategory === cat ? 'active' : ''}" data-cat="${esc(cat)}">${esc(cat)}</button>
          `).join('')}
        </div>

        ${visible.length ? `
          <div class="services-grid">
            ${visible.map((svc) => `
              <article class="service-card" data-book-service="${esc(svc.id)}" role="button" tabindex="0">
                <div>
                  <div class="service-top">
                    <span class="cat-tag">${esc(shortCategoryLabel(svc.category))}</span>
                    <span class="price-mono">${D.formatInr(svc.priceInr)}</span>
                  </div>
                  <h4>${esc(svc.name)}</h4>
                  <p class="service-desc">${esc(svc.description || svc.category)}</p>
                </div>
                <div class="service-foot">
                  <span class="duration-mono">${svc.durationMinutes} min</span>
                  <span class="book-now-link">Book Now →</span>
                </div>
              </article>
            `).join('')}
          </div>
        ` : `
          <div class="card" style="text-align:center; padding: 36px 20px;">
            <h3 style="margin-bottom: 6px;">No matching services</h3>
            <p class="muted small" style="margin-bottom: 14px;">Try another category or clear your search filter.</p>
            <button type="button" class="btn btn-outline btn-sm" id="reset-filter-btn">Reset Filter</button>
          </div>
        `}

        ${state.selectedCategory === 'All' && !q ? `
          <div style="text-align:center;">
            <button type="button" class="btn btn-elevated" id="toggle-full-menu-btn">
              ${state.showFullMenu ? 'Show Featured Services (5)' : `View Full Menu (${activeServices.length} Services)`}
            </button>
          </div>
        ` : ''}
      </section>
    `;
  }

  function renderBook() {
    const s = state.shopSettings;
    const activeServices = state.services.filter((x) => x.isActive);
    const service = activeServices.find((x) => x.id === state.selectedServiceId) || activeServices[0];
    const dateChips = D.upcomingDateChips(14);
    const slots = service ? D.computeDaySlots(
      state.selectedDate,
      service.durationMinutes,
      s.slotIntervalMinutes,
      state.workingHours,
      state.blockedSlots,
      state.slotBoard,
      false
    ) : [];

    if (state.selectedSlotTime && !slots.some((sl) => sl.time24 === state.selectedSlotTime && sl.state === 'free')) {
      state.selectedSlotTime = null;
    }

    const offer = service ? state.offers.find((o) =>
      o.isActive &&
      (!state.selectedOfferId || o.id === state.selectedOfferId) &&
      (!o.serviceId || o.serviceId === service.id) &&
      state.selectedDate >= o.validFrom && state.selectedDate <= o.validTo
    ) : null;

    const { discount, finalPrice } = service
      ? D.computeDiscountedPrice(service.priceInr, (state.applyOffer && offer) ? offer : null)
      : { discount: 0, finalPrice: 0 };

    const upiUri = D.buildUpiUri(s.upiId, s.upiPayeeName, finalPrice, `${s.shopName} ${service ? service.name : 'Booking'}`);
    const freeCount = slots.filter((sl) => sl.state === 'free').length;
    const pendingCount = slots.filter((sl) => sl.state === 'pending').length;
    const bookedCount = slots.filter((sl) => sl.state === 'booked').length;

    return `
      <div class="section-head">
        <div>
          <span class="eyebrow-pill" style="margin-bottom:8px;">Asia/Kolkata · Live Slot Board</span>
          <h2>Book a Slot</h2>
          <p>Privacy-safe board: only first names appear for held slots. Mobile, email &amp; payment stay private.</p>
        </div>
        <div class="row">
          <span class="pill pill-emerald">Free (${freeCount})</span>
          <span class="pill pill-amber">Pending (${pendingCount})</span>
          <span class="pill pill-neutral">Booked (${bookedCount})</span>
        </div>
      </div>

      <div class="booking-layout">
        <!-- Left: Service, Date & Slot Board -->
        <div class="stack">
          <div class="card stack">
            <div class="field">
              <label for="book-service-select">1. Choose Service</label>
              <select id="book-service-select" class="select">
                ${activeServices.map((svc) => `
                  <option value="${esc(svc.id)}" ${service && svc.id === service.id ? 'selected' : ''}>
                    ${esc(svc.name)} — ${D.formatInr(svc.priceInr)} (${svc.durationMinutes} min)
                  </option>
                `).join('')}
              </select>
            </div>
            ${service ? `
              <div class="row-between small muted">
                <span>${esc(service.description)}</span>
                <span class="mono"><strong>${service.durationMinutes} min</strong></span>
              </div>
            ` : ''}
          </div>

          <div class="card stack">
            <h4>2. Select Date</h4>
            <div class="chip-row">
              ${dateChips.map((c) => `
                <button type="button" class="date-chip ${c.isoDate === state.selectedDate ? 'active' : ''}" data-date="${c.isoDate}">
                  <span>${esc(c.topLabel)}</span>
                  <strong>${esc(c.bottomLabel)}</strong>
                </button>
              `).join('')}
            </div>
          </div>

          <div class="card stack">
            <div class="row-between">
              <h4>3. Live Time Slots · ${esc(D.friendlyDate(state.selectedDate))}</h4>
              <span class="mono small muted">${s.slotIntervalMinutes} min grid</span>
            </div>
            ${slots.length ? `
              <div class="slots-grid">
                ${slots.map((sl) => {
                  const selected = state.selectedSlotTime === sl.time24 && sl.state === 'free';
                  const cls = selected ? 'selected' : sl.state;
                  const lbl = selected ? 'Selected · Free'
                    : sl.state === 'free' ? 'Free'
                    : sl.state === 'pending' ? `Pending · ${sl.firstName || 'Guest'}`
                    : sl.state === 'booked' ? `Booked · ${sl.firstName || 'Guest'}`
                    : sl.reason || 'Blocked';
                  return `
                    <button type="button" class="slot-tile ${cls}" data-slot="${sl.time24}" ${sl.state !== 'free' ? 'disabled' : ''}>
                      <span class="slot-time">${esc(sl.displayLabel)}</span>
                      <span class="slot-status">${esc(lbl)}</span>
                    </button>
                  `;
                }).join('')}
              </div>
            ` : `
              <p class="muted small">No open slots left on ${esc(D.friendlyDate(state.selectedDate))}. Please choose another date.</p>
            `}
          </div>
        </div>

        <!-- Right: Summary & Payment -->
        <div class="card stack">
          <h3>Booking Summary</h3>
          ${service ? `
            <div class="mini-box">
              <div class="row-between">
                <strong>${esc(service.name)}</strong>
                <span class="price-mono">${D.formatInr(service.priceInr)}</span>
              </div>
              <div class="small muted" style="margin-top:4px;">
                ${esc(D.friendlyDate(state.selectedDate))} · ${state.selectedSlotTime ? esc(D.formatTime12(state.selectedSlotTime)) : 'Pick a slot'} · ${service.durationMinutes} min
              </div>
            </div>
          ` : ''}

          ${offer && service ? `
            <div class="card-elevated row-between" style="padding:12px 14px; cursor:pointer;" id="toggle-offer-btn">
              <div>
                <div class="small"><strong>${esc(offer.code)} · ${esc(offer.title)}</strong></div>
                <div class="small muted">${offer.discountPercent}% off (-${D.formatInr(Math.floor(service.priceInr * offer.discountPercent / 100))})</div>
              </div>
              <span class="pill ${state.applyOffer ? 'pill-emerald' : 'pill-neutral'}">${state.applyOffer ? 'Applied' : 'Apply'}</span>
            </div>
          ` : ''}

          <div class="row-between" style="padding:4px 0;">
            <strong>Total Payable</strong>
            <span class="price-mono" style="font-size:1.35rem;">${D.formatInr(finalPrice)}</span>
          </div>
          ${discount > 0 ? `<div class="small emerald-text">Offer applied! You save ${D.formatInr(discount)}.</div>` : ''}

          <hr class="divider" />

          <h4>4. Payment Method</h4>
          <div class="segment">
            <button type="button" class="${state.paymentMethod === 'cash' ? 'active' : ''}" data-pay="cash">Cash at Shop</button>
            <button type="button" class="${state.paymentMethod === 'upi' ? 'active' : ''}" data-pay="upi">Pay by UPI</button>
          </div>

          ${state.paymentMethod === 'upi' ? `
            <div class="qr-frame">
              <img src="assets/gpay_qr_code.png" alt="Atul Salon Google Pay UPI QR Code for ${esc(s.upiId)}" />
              <span>UPI ID: ${esc(s.upiId)}</span>
            </div>
            <div class="row" style="gap:8px;">
              <button type="button" class="btn btn-outline btn-sm" id="copy-upi-btn" style="flex:1;">Copy UPI ID</button>
              <a class="btn btn-accent btn-sm" href="${esc(upiUri)}" style="flex:1;">Pay ${D.formatInr(finalPrice)} App</a>
            </div>
            <div class="field">
              <label for="book-utr-input">UPI Transaction Reference (UTR)</label>
              <input id="book-utr-input" class="input mono" placeholder="Enter 12-digit UTR number" value="${esc(state.utrRef)}" />
              <span class="field-help">Status stays "Verification pending" until Atul confirms receipt.</span>
            </div>
          ` : `
            <p class="small muted">Pay ${D.formatInr(finalPrice)} in cash or UPI at ${esc(s.shopName)} after your appointment.</p>
          `}

          <div class="field">
            <label for="book-note-input">Note for ${esc(s.ownerName)} (Optional)</label>
            <input id="book-note-input" class="input" maxlength="200" placeholder="e.g. Medium fade, trim beard lightly" value="${esc(state.customerNote)}" />
          </div>

          <button type="button" class="btn btn-accent btn-block" id="confirm-booking-btn" ${(!service || !state.selectedSlotTime) ? 'disabled' : ''}>
            ${state.user
              ? (state.selectedSlotTime ? `Request ${D.formatTime12(state.selectedSlotTime)} Slot · ${D.formatInr(finalPrice)}` : 'Select a Free Slot')
              : 'Login to Confirm Booking'}
          </button>
        </div>
      </div>
    `;
  }

  function renderGallery() {
    const items = [
      { src: 'assets/img_service_haircut.webp', title: 'Signature Haircut & Styling', sub: 'Precision scissor & fade finish' },
      { src: 'assets/img_service_beard.webp', title: 'Beard Trim & Hot Towel Shave', sub: 'Razor line-up & grooming care' },
      { src: 'assets/img_service_combo.webp', title: 'Haircut + Beard Combo', sub: 'Save ₹44 with code ATUL20' },
      { src: 'assets/img_cat_facial.webp', title: 'Facials, De-Tan & Hair Spa', sub: 'Relaxing skin & scalp treatments' }
    ];
    return `
      <div class="section-head">
        <div>
          <h2>Studio Gallery</h2>
          <p>Inside ${esc(state.shopSettings.shopName)} · Precision grooming by ${esc(state.shopSettings.ownerName)}.</p>
        </div>
        <button type="button" class="btn btn-accent btn-sm" data-nav="book">Book a Slot →</button>
      </div>
      <div class="gallery-grid">
        ${items.map((it) => `
          <article class="gallery-card">
            <img src="${it.src}" alt="${esc(it.title)}" loading="lazy" />
            <div class="gallery-caption">
              <strong>${esc(it.title)}</strong>
              <span class="small muted">${esc(it.sub)}</span>
            </div>
          </article>
        `).join('')}
      </div>
    `;
  }

  function renderContact() {
    const s = state.shopSettings;
    return `
      <div class="section-head">
        <div>
          <h2>Visit &amp; Contact</h2>
          <p>${esc(s.shopName)} · ${esc(s.address)}</p>
        </div>
      </div>
      <div class="booking-layout">
        <div class="card stack">
          <h3>${esc(s.shopName)}</h3>
          <p class="muted">Owner: <strong style="color:var(--ink);">${esc(s.ownerName)}</strong></p>
          <p class="muted">Mobile: <strong class="mono" style="color:var(--ink);">${esc(s.ownerMobile)}</strong></p>
          <p class="muted">Location: <strong style="color:var(--ink);">${esc(s.address)}</strong></p>
          <div class="row">
            <a class="btn btn-accent" href="tel:${esc(s.ownerMobile)}">Call ${esc(s.ownerMobile)}</a>
            <a class="btn btn-whatsapp" href="${whatsappUrl()}" target="_blank" rel="noopener">WhatsApp</a>
            <a class="btn btn-outline" href="${mapUrl()}" target="_blank" rel="noopener">Google Maps</a>
          </div>
          <hr class="divider" />
          <h4>Opening Hours (IST)</h4>
          <div class="table-wrap">
            <table>
              <tbody>
                ${state.workingHours.map((h) => `
                  <tr>
                    <td><strong>${esc(h.dayName)}</strong></td>
                    <td class="mono">${h.isOpen ? `${esc(D.formatTime12(h.openTime))} – ${esc(D.formatTime12(h.closeTime))}` : '<span class="muted">Closed</span>'}</td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>

        <div class="card stack">
          <h3>Pay by UPI</h3>
          <p class="small muted">Scan directly with Google Pay, PhonePe, Paytm, or BHIM.</p>
          <div class="qr-frame">
            <img src="assets/gpay_qr_code.png" alt="Atul Salon Google Pay QR Code" />
            <span>UPI ID: ${esc(s.upiId)}</span>
          </div>
          <button type="button" class="btn btn-outline btn-block" id="contact-copy-upi">Copy UPI ID</button>
        </div>
      </div>
    `;
  }

  function renderBookings() {
    if (!state.user) {
      return `
        <div class="card" style="text-align:center; padding: 48px 20px;">
          <h2 style="margin-bottom:8px;">Sign in to view your bookings</h2>
          <p class="muted small" style="margin-bottom:18px;">Track appointment status, cancel, or request a reschedule anytime.</p>
          <button type="button" class="btn btn-accent" data-nav="auth">Log In / Create Account</button>
        </div>
      `;
    }
    const active = state.bookings.filter((b) => b.status === 'pending' || b.status === 'confirmed');
    const history = state.bookings.filter((b) => b.status !== 'pending' && b.status !== 'confirmed');
    const list = state.bookingsTab === 'upcoming' ? active : history;

    return `
      <div class="section-head">
        <div>
          <h2>My Bookings</h2>
          <p>Signed in as ${esc(state.user.fullName)}</p>
        </div>
        <button type="button" class="btn btn-accent btn-sm" data-nav="book">+ New Booking</button>
      </div>

      <div class="segment" style="max-width:340px;">
        <button type="button" class="${state.bookingsTab === 'upcoming' ? 'active' : ''}" data-btab="upcoming">Upcoming (${active.length})</button>
        <button type="button" class="${state.bookingsTab === 'history' ? 'active' : ''}" data-btab="history">History (${history.length})</button>
      </div>

      ${list.length ? `
        <div class="stack">
          ${list.map((b) => `
            <article class="card stack" style="gap:10px;">
              <div class="row-between">
                <div class="row">
                  <span class="mono small muted">#${esc(b.bookingCode)}</span>
                  ${statusPill(b.status)}
                  ${statusPill(b.paymentStatus)}
                </div>
                <span class="price-mono">${D.formatInr(b.finalPriceInr)}</span>
              </div>
              <div>
                <h4>${esc(b.serviceName)}</h4>
                <p class="mono small muted" style="margin-top:4px;">${esc(D.friendlyDate(b.bookingDate))} · ${esc(D.formatTime12(b.startTime))} – ${esc(D.formatTime12(b.endTime))} · ${b.paymentMethod.toUpperCase()}</p>
                ${b.utrReference ? `<p class="mono small muted">UTR: ${esc(b.utrReference)}</p>` : ''}
                ${b.rejectionReason ? `<p class="small" style="color:var(--danger); margin-top:4px;">Reason: ${esc(b.rejectionReason)}</p>` : ''}
                ${b.requestedRescheduleDate ? `<p class="small" style="color:var(--amber); margin-top:4px;">Reschedule requested: ${esc(D.friendlyDate(b.requestedRescheduleDate))} at ${esc(D.formatTime12(b.requestedRescheduleTime))}</p>` : ''}
              </div>
              ${(b.status === 'pending' || b.status === 'confirmed') ? `
                <hr class="divider" />
                <div class="row">
                  <button type="button" class="btn btn-elevated btn-sm" data-resched-id="${esc(b.id)}">Request Reschedule</button>
                  <button type="button" class="btn btn-danger-soft btn-sm" data-cancel-id="${esc(b.id)}">Cancel</button>
                </div>
              ` : ''}
            </article>
          `).join('')}
        </div>
      ` : `
        <div class="card" style="text-align:center; padding: 36px 20px;">
          <h3 style="margin-bottom:6px;">No ${state.bookingsTab} bookings</h3>
          <p class="muted small" style="margin-bottom:14px;">Book your next haircut or grooming session in seconds.</p>
          <button type="button" class="btn btn-accent btn-sm" data-nav="book">Book a Slot →</button>
        </div>
      `}
    `;
  }

  function renderNotifications() {
    if (!state.user) {
      return `
        <div class="card" style="text-align:center; padding:48px 20px;">
          <h2>Sign in for booking alerts</h2>
          <p class="muted small" style="margin:8px 0 18px;">Get instant updates when Atul accepts, reschedules, or confirms your payment.</p>
          <button type="button" class="btn btn-accent" data-nav="auth">Log In</button>
        </div>
      `;
    }
    return `
      <div class="section-head">
        <div>
          <h2>Notifications</h2>
          <p>${unreadCount()} unread updates</p>
        </div>
        ${unreadCount() > 0 ? `<button type="button" class="btn btn-outline btn-sm" id="mark-all-read-btn">Mark All Read</button>` : ''}
      </div>
      ${state.notifications.length ? `
        <div class="stack">
          ${state.notifications.map((n) => `
            <article class="card notif-card ${n.isRead ? '' : 'unread'}" data-read-notif="${esc(n.id)}" role="button" tabindex="0">
              ${n.isRead ? '<span style="width:9px;"></span>' : '<span class="notif-dot"></span>'}
              <div style="flex:1;">
                <div class="row-between">
                  <strong>${esc(n.title)}</strong>
                  <span class="mono small muted">${esc(n.createdAt.slice(0, 10))}</span>
                </div>
                <p class="small muted" style="margin-top:4px;">${esc(n.message)}</p>
              </div>
            </article>
          `).join('')}
        </div>
      ` : `<div class="card" style="text-align:center; padding:36px;">No notifications yet.</div>`}
    `;
  }

  function renderProfile() {
    const s = state.shopSettings;
    const isAdmin = state.user && state.user.role === 'admin';
    return `
      <div class="section-head">
        <div>
          <h2>Profile &amp; Settings</h2>
          <p>Personalize your ${esc(s.shopName)} experience.</p>
        </div>
      </div>

      <div class="booking-layout">
        <div class="stack">
          <div class="card row-between">
            <div class="row">
              <div class="avatar-circle">${esc(state.user ? state.user.firstName.slice(0, 1).toUpperCase() : 'G')}</div>
              <div>
                <h3>${esc(state.user ? state.user.fullName : 'Guest')}</h3>
                <p class="small muted">${esc(state.user ? `${state.user.email} · ${state.user.mobile}` : 'Sign in to manage bookings & alerts')}</p>
                ${state.user ? `<span class="pill ${isAdmin ? 'pill-amber' : 'pill-neutral'}" style="margin-top:4px;">${isAdmin ? 'Admin / Owner' : 'Customer'}</span>` : ''}
              </div>
            </div>
            ${state.user
              ? `<button type="button" class="btn btn-outline btn-sm" id="edit-profile-btn">Edit Profile</button>`
              : `<button type="button" class="btn btn-accent btn-sm" data-nav="auth">Login</button>`}
          </div>

          ${isAdmin ? `
            <div class="card-elevated row-between">
              <div>
                <h4>Admin Portal</h4>
                <p class="small muted">Manage appointments, walk-ins, services, offers &amp; UPI payments.</p>
              </div>
              <button type="button" class="btn btn-accent btn-sm" data-nav="admin">Open Admin →</button>
            </div>
          ` : ''}

          <div class="card stack">
            <h4>Appearance</h4>
            <div class="segment">
              ${['light', 'dark', 'system'].map((m) => `
                <button type="button" class="${state.prefs.themeMode === m ? 'active' : ''}" data-theme-mode="${m}">${m[0].toUpperCase() + m.slice(1)}</button>
              `).join('')}
            </div>
            <div class="stack-sm">
              <span class="small muted"><strong>Accent Color</strong> (${esc(state.prefs.accentHex)})</span>
              <div class="row">
                ${D.ACCENT_PRESETS.map((p) => {
                  const col = resolveIsDark() ? p.dark : p.light;
                  return `<button type="button" class="swatch ${state.prefs.accentHex === p.name ? 'active' : ''}" style="background:${col};" data-accent="${esc(p.name)}" title="${esc(p.name)}" aria-label="${esc(p.name)}"></button>`;
                }).join('')}
              </div>
            </div>
          </div>
        </div>

        <div class="card" style="padding:0; overflow:hidden;">
          <button type="button" class="list-row" data-nav="notifications">
            <span><strong>Notifications</strong><br/><span class="small muted">${unreadCount()} unread alerts</span></span>
            <span>→</span>
          </button>
          <button type="button" class="list-row" id="profile-upi-btn">
            <span><strong>UPI Payment QR</strong><br/><span class="mono small muted">${esc(s.upiId)}</span></span>
            <span>→</span>
          </button>
          <button type="button" class="list-row" data-open-map="1">
            <span><strong>About ${esc(s.shopName)}</strong><br/><span class="small muted">${esc(s.address)}</span></span>
            <span>→</span>
          </button>
          <button type="button" class="list-row" id="profile-install-btn">
            <span><strong>Install as App (PWA)</strong><br/><span class="small muted">Android &amp; iOS Home Screen steps</span></span>
            <span>→</span>
          </button>
          ${state.user ? `
            <button type="button" class="list-row" id="change-password-btn">
              <span><strong>Change Password</strong></span>
              <span>→</span>
            </button>
            <button type="button" class="list-row" id="signout-btn">
              <span style="color:var(--danger);"><strong>Sign Out</strong></span>
              <span>→</span>
            </button>
          ` : ''}
        </div>
      </div>
    `;
  }

  function renderAuth() {
    const mode = state.authMode;
    return `
      <div style="max-width:460px; width:100%; margin: 12px auto;">
        <div style="text-align:center; margin-bottom:22px;">
          <div class="monogram-badge lg">AS</div>
          <h2>${esc(state.shopSettings.shopName)}</h2>
          <p class="small muted" style="margin-top:4px;">Grooming by ${esc(state.shopSettings.ownerName)} · ${esc(state.shopSettings.address)}</p>
        </div>

        <div class="card stack">
          ${mode !== 'forgot' ? `
            <div class="segment">
              <button type="button" class="${mode === 'login' ? 'active' : ''}" data-auth-mode="login">Log In</button>
              <button type="button" class="${mode === 'signup' ? 'active' : ''}" data-auth-mode="signup">Create Account</button>
            </div>
          ` : `
            <div class="row-between">
              <h3>Reset Password</h3>
              <button type="button" class="text-link" data-auth-mode="login">← Back to login</button>
            </div>
          `}

          <form id="auth-form" class="stack">
            ${mode === 'signup' ? `
              <div class="field">
                <label for="auth-name">Full Name</label>
                <input id="auth-name" class="input" placeholder="e.g. Rohan Deshmukh" required />
              </div>
              <div class="field">
                <label for="auth-mobile">Mobile Number</label>
                <input id="auth-mobile" class="input mono" placeholder="10-digit mobile number" maxlength="10" required />
              </div>
            ` : ''}

            <div class="field">
              <label for="auth-email">Email Address</label>
              <input id="auth-email" type="email" class="input" placeholder="you@example.com" required />
            </div>

            ${mode !== 'forgot' ? `
              <div class="field">
                <label for="auth-pass">${mode === 'signup' ? 'Create Password' : 'Password'}</label>
                <input id="auth-pass" type="password" class="input" placeholder="Minimum 6 characters" required />
              </div>
            ` : ''}

            ${mode === 'login' ? `
              <div style="text-align:right; margin-top:-6px;">
                <button type="button" class="text-link" data-auth-mode="forgot">Forgot password?</button>
              </div>
            ` : ''}

            ${mode === 'signup' ? `
              <div class="card-elevated small muted" style="padding:10px 12px;">
                Your <strong>first name</strong> appears on the slot board to mark held slots. Your mobile number and email stay private.
              </div>
            ` : ''}

            <button type="submit" class="btn btn-accent btn-block">
              ${mode === 'login' ? `Log In to ${esc(state.shopSettings.shopName)}` : mode === 'signup' ? 'Create Customer Account' : 'Send Reset Instructions'}
            </button>
          </form>
        </div>

        <!-- Demo Accounts Card (Testing only) -->
        <div class="card-elevated stack" style="margin-top:16px; gap:10px;">
          <div class="row-between">
            <strong class="small">Demo Accounts (Testing only)</strong>
            <span class="pill pill-neutral">Local</span>
          </div>
          <div class="grid-2">
            <button type="button" class="btn btn-outline btn-sm" id="demo-cust-btn">Demo Customer</button>
            <button type="button" class="btn btn-accent btn-sm" id="demo-admin-btn">Demo Admin</button>
          </div>
          <p class="mono small muted" style="font-size:0.74rem;">
            Customer: ${esc(D.DEMO_CUSTOMER_EMAIL)} / ${esc(D.DEMO_CUSTOMER_PASS)}<br/>
            Admin: ${esc(D.DEMO_ADMIN_EMAIL)} / ${esc(D.DEMO_ADMIN_PASS)}
          </p>
        </div>
      </div>
    `;
  }

  // ---- Admin Portal (matches uploaded Screenshot 2!) ----
  function renderAdmin() {
    const today = D.todayIso();
    const todayCount = state.bookings.filter((b) => b.bookingDate === today && b.status !== 'cancelled' && b.status !== 'rejected').length;
    const pendingCount = state.bookings.filter((b) => b.status === 'pending').length;
    const upiPendingCount = state.bookings.filter((b) => b.paymentStatus === 'verification_pending').length;
    const earnings = state.adminPayments.filter((p) => p.status === 'paid').reduce((sum, p) => sum + Number(p.amountInr || 0), 0);

    return `
      <div class="section-head">
        <div>
          <h1 style="font-size:2.15rem;">Admin Portal</h1>
          <p>${esc(state.shopSettings.shopName)} · Owner: ${esc(state.shopSettings.ownerName)} · Asia/Kolkata (IST)</p>
        </div>
        <button type="button" class="btn btn-accent" id="admin-walkin-btn">+ Add Walk-In</button>
      </div>

      <div class="kpi-grid">
        <div class="kpi-card">
          <div class="kpi-label">Today's Appointments</div>
          <div class="kpi-value">${todayCount}</div>
        </div>
        <div class="kpi-card">
          <div class="kpi-label">Pending Requests</div>
          <div class="kpi-value accent">${pendingCount}</div>
        </div>
        <div class="kpi-card">
          <div class="kpi-label">UPI Verifications</div>
          <div class="kpi-value amber">${upiPendingCount}</div>
        </div>
        <div class="kpi-card">
          <div class="kpi-label">Earnings</div>
          <div class="kpi-value emerald">${D.formatInr(earnings)}</div>
        </div>
      </div>

      <div class="chip-row" style="border-bottom:1px solid var(--border); padding-bottom:14px;">
        ${[
          ['appointments', 'Appointments'],
          ['services', 'Services & Offers'],
          ['settings', 'Hours, UPI & Rules'],
          ['ledger', 'Customers, Payments & Gallery']
        ].map(([id, label]) => `
          <button type="button" class="chip ${state.adminTab === id ? 'active' : ''}" data-admin-tab="${id}">${label}</button>
        `).join('')}
      </div>

      ${state.adminTab === 'appointments' ? renderAdminAppointments()
        : state.adminTab === 'services' ? renderAdminServicesOffers()
        : state.adminTab === 'settings' ? renderAdminSettings()
        : renderAdminLedger()}
    `;
  }

  function renderAdminAppointments() {
    const filtered = state.bookings.filter((b) => state.adminFilter === 'all' || b.status === state.adminFilter);
    return `
      <div class="stack">
        <div class="chip-row">
          ${['all', 'pending', 'confirmed', 'completed', 'rejected', 'cancelled', 'no_show'].map((f) => `
            <button type="button" class="chip ${state.adminFilter === f ? 'active' : ''}" data-admin-filter="${f}">${f === 'all' ? 'All' : f.replace('_', ' ')}</button>
          `).join('')}
        </div>

        ${filtered.length ? filtered.map((b) => `
          <article class="card stack" style="gap:10px;">
            <div class="row">
              <strong>${esc(b.walkInName || 'Customer')}</strong>
              ${statusPill(b.status)}
              ${statusPill(b.paymentStatus)}
              ${b.isWalkIn ? '<span class="pill pill-info">Walk-In</span>' : ''}
            </div>
            <div>
              <span>${esc(b.serviceName)} · <span class="mono accent-text" style="font-weight:700;">${D.formatInr(b.finalPriceInr)}</span></span>
              <div class="mono small muted" style="margin-top:4px;">
                ${esc(D.friendlyDate(b.bookingDate))} · ${esc(D.formatTime12(b.startTime))} - ${esc(D.formatTime12(b.endTime))}${b.walkInMobile ? ` · Mobile: ${esc(b.walkInMobile)}` : ''}${b.utrReference ? ` · UTR: ${esc(b.utrReference)}` : ''}
              </div>
              ${b.requestedRescheduleDate ? `<div class="small" style="color:var(--amber); margin-top:4px;">Customer requested reschedule: ${esc(D.friendlyDate(b.requestedRescheduleDate))} ${esc(D.formatTime12(b.requestedRescheduleTime))}</div>` : ''}
            </div>
            <hr class="divider" />
            <div class="row">
              ${b.status === 'pending' ? `
                <button type="button" class="btn btn-emerald btn-sm" data-adm-status="confirmed" data-adm-id="${esc(b.id)}">Accept</button>
                <button type="button" class="btn btn-danger btn-sm" data-adm-reject="${esc(b.id)}">Reject</button>
              ` : ''}
              ${(b.status === 'pending' || b.status === 'confirmed') ? `
                <button type="button" class="btn btn-elevated btn-sm" data-adm-resched="${esc(b.id)}">Reschedule</button>
              ` : ''}
              ${b.status === 'confirmed' ? `
                <button type="button" class="btn btn-emerald btn-sm" data-adm-status="completed" data-adm-id="${esc(b.id)}">Complete</button>
                <button type="button" class="btn btn-danger-soft btn-sm" data-adm-status="no_show" data-adm-id="${esc(b.id)}">No-Show</button>
              ` : ''}
              ${b.paymentStatus === 'verification_pending' ? `
                <button type="button" class="btn btn-accent btn-sm" data-adm-pay="paid" data-adm-id="${esc(b.id)}">Verify UPI Payment</button>
              ` : b.paymentStatus === 'unpaid' && b.status !== 'cancelled' && b.status !== 'rejected' ? `
                <button type="button" class="btn btn-outline btn-sm" data-adm-pay="paid" data-adm-id="${esc(b.id)}">Mark Paid</button>
              ` : ''}
            </div>
          </article>
        `).join('') : `<div class="card muted" style="text-align:center; padding:32px;">No appointments matching this filter.</div>`}
      </div>
    `;
  }

  function renderAdminServicesOffers() {
    const offer = state.offers[0];
    return `
      <div class="stack">
        ${offer ? `
          <div class="card stack">
            <div class="row-between">
              <h3>Active Offer (${esc(offer.code)})</h3>
              <button type="button" class="btn btn-outline btn-sm" id="admin-edit-offer-btn">Edit Offer</button>
            </div>
            <p><strong>${esc(offer.title)}</strong> — ${offer.discountPercent}% off (${esc(offer.subtitle)})</p>
          </div>
        ` : ''}

        <div class="card stack">
          <div class="row-between">
            <h3>Service Menu (${state.services.length})</h3>
            <button type="button" class="btn btn-accent btn-sm" id="admin-add-service-btn">+ Add Service</button>
          </div>
          <div class="table-wrap">
            <table>
              <thead><tr><th>Service</th><th>Category</th><th>Duration</th><th>Price</th><th>Actions</th></tr></thead>
              <tbody>
                ${state.services.map((svc) => `
                  <tr>
                    <td><strong>${esc(svc.name)}</strong> ${svc.isPopular ? '<span class="pill pill-amber">Featured</span>' : ''}</td>
                    <td>${esc(svc.category)}</td>
                    <td class="mono">${svc.durationMinutes} min</td>
                    <td class="mono accent-text"><strong>${D.formatInr(svc.priceInr)}</strong></td>
                    <td>
                      <button type="button" class="btn btn-elevated btn-sm" data-edit-svc="${esc(svc.id)}">Edit</button>
                      <button type="button" class="btn btn-danger-soft btn-sm" data-del-svc="${esc(svc.id)}">Delete</button>
                    </td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    `;
  }

  function renderAdminSettings() {
    const s = state.shopSettings;
    return `
      <div class="booking-layout">
        <form id="admin-shop-form" class="card stack">
          <h3>Shop, Location &amp; UPI</h3>
          <div class="field"><label>Shop Name</label><input class="input" name="shopName" value="${esc(s.shopName)}" required /></div>
          <div class="grid-2">
            <div class="field"><label>Owner Name</label><input class="input" name="ownerName" value="${esc(s.ownerName)}" required /></div>
            <div class="field"><label>Owner Mobile</label><input class="input mono" name="ownerMobile" value="${esc(s.ownerMobile)}" required /></div>
          </div>
          <div class="field"><label>Shop Location / Address</label><input class="input" name="address" value="${esc(s.address)}" required /></div>
          <div class="grid-2">
            <div class="field"><label>UPI ID</label><input class="input mono" name="upiId" value="${esc(s.upiId)}" required /></div>
            <div class="field"><label>Slot Interval (min)</label><input class="input mono" name="slotIntervalMinutes" type="number" min="15" max="60" value="${s.slotIntervalMinutes}" required /></div>
          </div>
          <button type="submit" class="btn btn-accent">Save Shop Settings</button>
        </form>

        <div class="stack">
          <div class="card stack">
            <h3>Working Hours</h3>
            ${state.workingHours.map((h) => `
              <div class="row-between small" style="padding:6px 0; border-bottom:1px solid var(--border);">
                <label class="row" style="gap:8px; cursor:pointer;">
                  <input type="checkbox" data-wh-toggle="${h.dayOfWeek}" ${h.isOpen ? 'checked' : ''} />
                  <strong>${esc(h.dayName)}</strong>
                </label>
                <span class="mono muted">${h.isOpen ? `${esc(D.formatTime12(h.openTime))} – ${esc(D.formatTime12(h.closeTime))}` : 'Closed'}</span>
              </div>
            `).join('')}
          </div>

          <form id="admin-block-form" class="card stack">
            <h3>Block Holiday / Time</h3>
            <div class="grid-2">
              <div class="field"><label>Date</label><input class="input mono" name="blockDate" type="date" value="${D.todayIso()}" required /></div>
              <div class="field"><label>Reason</label><input class="input" name="reason" placeholder="Festival / Lunch break" required /></div>
            </div>
            <button type="submit" class="btn btn-outline btn-sm">Add Block</button>
            ${state.blockedSlots.length ? state.blockedSlots.map((blk) => `
              <div class="row-between small mini-box">
                <span><strong class="mono">${esc(blk.blockDate)}</strong> · ${esc(blk.reason)}</span>
                <button type="button" class="text-link" style="color:var(--danger);" data-del-block="${esc(blk.id)}">Remove</button>
              </div>
            `).join('') : '<p class="small muted">No blocked dates.</p>'}
          </form>
        </div>
      </div>
    `;
  }

  function renderAdminLedger() {
    return `
      <div class="stack">
        <div class="card stack">
          <h3>Customers (${state.adminCustomers.length})</h3>
          <div class="table-wrap">
            <table>
              <thead><tr><th>Name</th><th>Mobile</th><th>Email</th><th>Role</th></tr></thead>
              <tbody>
                ${state.adminCustomers.map((u) => `
                  <tr>
                    <td><strong>${esc(u.fullName)}</strong></td>
                    <td class="mono">${esc(u.mobile)}</td>
                    <td>${esc(u.email)}</td>
                    <td><span class="pill ${u.role === 'admin' ? 'pill-amber' : 'pill-neutral'}">${esc(u.role)}</span></td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>

        <div class="card stack">
          <h3>Payment Records (${state.adminPayments.length})</h3>
          <div class="table-wrap">
            <table>
              <thead><tr><th>Customer</th><th>Amount</th><th>Method</th><th>UTR</th><th>Status</th></tr></thead>
              <tbody>
                ${state.adminPayments.map((p) => `
                  <tr>
                    <td><strong>${esc(p.customerName)}</strong></td>
                    <td class="mono accent-text"><strong>${D.formatInr(p.amountInr)}</strong></td>
                    <td>${esc(p.method.toUpperCase())}</td>
                    <td class="mono">${esc(p.utrReference || '—')}</td>
                    <td>${statusPill(p.status)}</td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>
      </div>
    `;
  }

  // ---- Modals ----
  function showInstallModal() {
    openModal(`
      <h3>Install Atul Salon</h3>
      <p class="small muted">Add this website to your home screen for one-tap booking just like an app.</p>
      <div class="mini-box stack-sm small">
        <strong>Android (Chrome):</strong>
        <span>Tap menu (⋮) → "Add to Home screen" or "Install app".</span>
      </div>
      <div class="mini-box stack-sm small">
        <strong>iPhone / iPad (Safari):</strong>
        <span>Tap Share (□↑) → scroll down → "Add to Home Screen".</span>
      </div>
      <div class="row" style="justify-content:flex-end;">
        ${deferredInstallPrompt ? `<button type="button" class="btn btn-accent btn-sm" id="pwa-prompt-btn">Install Now</button>` : ''}
        <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">Close</button>
      </div>
    `);
  }

  function showUpiModal() {
    const s = state.shopSettings;
    openModal(`
      <h3>Pay by UPI</h3>
      <div class="qr-frame">
        <img src="assets/gpay_qr_code.png" alt="Atul Salon Google Pay QR Code" />
        <span>UPI ID: ${esc(s.upiId)}</span>
      </div>
      <div class="row" style="justify-content:flex-end;">
        <button type="button" class="btn btn-accent btn-sm" id="modal-copy-upi">Copy UPI ID</button>
        <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">Close</button>
      </div>
    `);
  }

  // ---- Master Render & Event Delegation ----
  function render() {
    applyTheme();
    renderTopAndBottomNav();
    const root = document.getElementById('screen-root');
    const html = state.page === 'home' ? renderHome()
      : state.page === 'book' ? renderBook()
      : state.page === 'gallery' ? renderGallery()
      : state.page === 'contact' ? renderContact()
      : state.page === 'bookings' ? renderBookings()
      : state.page === 'notifications' ? renderNotifications()
      : state.page === 'profile' ? renderProfile()
      : state.page === 'auth' ? renderAuth()
      : renderAdmin();
    root.innerHTML = html;
    bindDynamicInputs();
  }

  function bindDynamicInputs() {
    const homeSearch = document.getElementById('home-search');
    if (homeSearch) {
      homeSearch.addEventListener('input', (e) => {
        state.searchQuery = e.target.value;
        const pos = e.target.selectionStart;
        render();
        const el = document.getElementById('home-search');
        if (el) { el.focus(); el.setSelectionRange(pos, pos); }
      });
    }

    const svcSel = document.getElementById('book-service-select');
    if (svcSel) {
      svcSel.addEventListener('change', (e) => {
        state.selectedServiceId = e.target.value;
        state.selectedSlotTime = null;
        render();
      });
    }

    const utrIn = document.getElementById('book-utr-input');
    if (utrIn) utrIn.addEventListener('input', (e) => { state.utrRef = e.target.value; });

    const noteIn = document.getElementById('book-note-input');
    if (noteIn) noteIn.addEventListener('input', (e) => { state.customerNote = e.target.value; });

    const authForm = document.getElementById('auth-form');
    if (authForm) {
      authForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        setError(null);
        const email = document.getElementById('auth-email').value;
        try {
          if (state.authMode === 'login') {
            const pass = document.getElementById('auth-pass').value;
            state.user = await D.authRepo.signIn(email, pass);
            await refreshData();
            showToast(`Welcome back, ${state.user.firstName}!`);
            navigate(state.user.role === 'admin' ? 'admin' : 'home');
          } else if (state.authMode === 'signup') {
            const name = document.getElementById('auth-name').value;
            const mobile = document.getElementById('auth-mobile').value;
            const pass = document.getElementById('auth-pass').value;
            state.user = await D.authRepo.signUp(name, mobile, email, pass);
            await refreshData();
            showToast('Account created! Welcome to Atul Salon.');
            navigate('home');
          } else {
            await D.authRepo.sendPasswordReset(email);
            showToast('Reset instructions prepared locally. Use demo login or change password in Profile.');
            state.authMode = 'login';
            render();
          }
        } catch (err) {
          setError(err.message || 'Authentication failed.');
        }
      });
    }

    const shopForm = document.getElementById('admin-shop-form');
    if (shopForm) {
      shopForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        setError(null);
        const fd = new FormData(shopForm);
        try {
          await D.settingsRepo.saveShopSettings({
            shopName: fd.get('shopName').trim(),
            ownerName: fd.get('ownerName').trim(),
            ownerMobile: fd.get('ownerMobile').trim(),
            address: fd.get('address').trim(),
            upiId: fd.get('upiId').trim(),
            slotIntervalMinutes: Number(fd.get('slotIntervalMinutes')) || 30
          });
          await refreshData();
          showToast('Shop settings saved.');
          render();
        } catch (err) {
          setError(err.message);
        }
      });
    }

    const blockForm = document.getElementById('admin-block-form');
    if (blockForm) {
      blockForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        setError(null);
        const fd = new FormData(blockForm);
        try {
          await D.settingsRepo.addBlockedSlot({
            blockDate: fd.get('blockDate'),
            isFullDay: true,
            startTime: null,
            endTime: null,
            reason: fd.get('reason').trim()
          });
          await refreshData();
          showToast('Date blocked.');
          render();
        } catch (err) {
          setError(err.message);
        }
      });
    }
  }

  // Global Click Delegation
  document.addEventListener('click', async (e) => {
    const t = e.target;

    const navEl = t.closest('[data-nav]');
    if (navEl) { navigate(navEl.dataset.nav); return; }

    if (t.closest('#error-banner-close')) { setError(null); return; }
    if (t.closest('[data-close-modal]') || t.id === 'modal-backdrop') { closeModal(); return; }

    if (t.closest('#theme-quick-toggle')) {
      state.prefs.themeMode = resolveIsDark() ? 'light' : 'dark';
      D.savePrefs(state.prefs);
      render();
      return;
    }

    if (t.closest('#footer-install-btn') || t.closest('#profile-install-btn')) { showInstallModal(); return; }
    if (t.closest('#pwa-prompt-btn') && deferredInstallPrompt) {
      deferredInstallPrompt.prompt();
      deferredInstallPrompt = null;
      closeModal();
      return;
    }

    if (t.closest('[data-open-map]')) { window.open(mapUrl(), '_blank', 'noopener'); return; }
    if (t.closest('#contact-copy-upi') || t.closest('#copy-upi-btn') || t.closest('#modal-copy-upi')) {
      copyText(state.shopSettings.upiId, 'UPI ID');
      return;
    }
    if (t.closest('#profile-upi-btn')) { showUpiModal(); return; }

    const catEl = t.closest('[data-cat]');
    if (catEl) { state.selectedCategory = catEl.dataset.cat; render(); return; }

    if (t.closest('#reset-filter-btn')) { state.selectedCategory = 'All'; state.searchQuery = ''; render(); return; }
    if (t.closest('#toggle-full-menu-btn')) { state.showFullMenu = !state.showFullMenu; render(); return; }

    const claimEl = t.closest('[data-claim-offer]');
    if (claimEl) {
      navigate('book', { serviceId: claimEl.dataset.offerService || state.selectedServiceId, offerId: claimEl.dataset.claimOffer });
      return;
    }

    const svcCard = t.closest('[data-book-service]');
    if (svcCard) { navigate('book', { serviceId: svcCard.dataset.bookService, slotTime: null }); return; }

    const dateEl = t.closest('[data-date]');
    if (dateEl) { state.selectedDate = dateEl.dataset.date; state.selectedSlotTime = null; render(); return; }

    const slotEl = t.closest('[data-slot]');
    if (slotEl && !slotEl.disabled) { state.selectedSlotTime = slotEl.dataset.slot; render(); return; }

    const payEl = t.closest('[data-pay]');
    if (payEl) { state.paymentMethod = payEl.dataset.pay; render(); return; }

    if (t.closest('#toggle-offer-btn')) { state.applyOffer = !state.applyOffer; render(); return; }

    if (t.closest('#confirm-booking-btn')) {
      if (!state.user) { showToast('Please log in to confirm your booking.'); navigate('auth'); return; }
      const svc = state.services.find((x) => x.id === state.selectedServiceId);
      const offer = svc ? state.offers.find((o) => o.isActive && (!o.serviceId || o.serviceId === svc.id) && state.selectedDate >= o.validFrom && state.selectedDate <= o.validTo) : null;
      try {
        setError(null);
        await D.bookingRepo.createBooking({
          customer: state.user,
          serviceId: state.selectedServiceId,
          bookingDate: state.selectedDate,
          startTime: state.selectedSlotTime,
          paymentMethod: state.paymentMethod,
          utrReference: state.paymentMethod === 'upi' ? state.utrRef : null,
          customerNote: state.customerNote,
          offerId: (state.applyOffer && offer) ? offer.id : null
        });
        state.utrRef = '';
        state.customerNote = '';
        state.selectedSlotTime = null;
        await refreshData();
        showToast(state.paymentMethod === 'upi' ? 'Booking submitted! Payment verification pending.' : 'Booking request sent! Waiting for Atul confirmation.');
        navigate('bookings');
      } catch (err) {
        setError(err.message);
      }
      return;
    }

    const btab = t.closest('[data-btab]');
    if (btab) { state.bookingsTab = btab.dataset.btab; render(); return; }

    const cancelEl = t.closest('[data-cancel-id]');
    if (cancelEl) {
      if (confirm('Cancel this appointment?')) {
        try {
          await D.bookingRepo.cancelBooking(state.user.id, cancelEl.dataset.cancelId);
          await refreshData();
          showToast('Booking cancelled.');
          render();
        } catch (err) { setError(err.message); }
      }
      return;
    }

    const reschedEl = t.closest('[data-resched-id]');
    if (reschedEl) {
      const id = reschedEl.dataset.reschedId;
      openModal(`
        <h3>Request Reschedule</h3>
        <form id="resched-form" class="stack">
          <div class="field"><label>New Date</label><input class="input mono" name="date" type="date" value="${D.addDaysIso(D.todayIso(), 1)}" required /></div>
          <div class="field"><label>Preferred Time</label><input class="input mono" name="time" type="time" value="11:00" required /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">Cancel</button>
            <button type="submit" class="btn btn-accent btn-sm">Send Request</button>
          </div>
        </form>
      `);
      document.getElementById('resched-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        try {
          await D.bookingRepo.requestReschedule(state.user.id, id, fd.get('date'), fd.get('time'));
          closeModal();
          await refreshData();
          showToast('Reschedule request sent.');
          render();
        } catch (err) { setError(err.message); }
      });
      return;
    }

    const notifEl = t.closest('[data-read-notif]');
    if (notifEl) {
      await D.notificationRepo.markRead(notifEl.dataset.readNotif);
      await refreshData();
      render();
      return;
    }
    if (t.closest('#mark-all-read-btn')) {
      await D.notificationRepo.markAllRead(state.user.id);
      await refreshData();
      showToast('All notifications marked read.');
      render();
      return;
    }

    const authModeEl = t.closest('[data-auth-mode]');
    if (authModeEl) { state.authMode = authModeEl.dataset.authMode; setError(null); render(); return; }

    if (t.closest('#demo-cust-btn') || t.closest('#demo-admin-btn')) {
      const isAdm = !!t.closest('#demo-admin-btn');
      try {
        setError(null);
        state.user = await D.authRepo.signIn(
          isAdm ? D.DEMO_ADMIN_EMAIL : D.DEMO_CUSTOMER_EMAIL,
          isAdm ? D.DEMO_ADMIN_PASS : D.DEMO_CUSTOMER_PASS
        );
        await refreshData();
        showToast(`Signed in as ${state.user.fullName} (${isAdm ? 'Admin' : 'Customer'})`);
        navigate(isAdm ? 'admin' : 'home');
      } catch (err) { setError(err.message); }
      return;
    }

    const themeModeEl = t.closest('[data-theme-mode]');
    if (themeModeEl) { state.prefs.themeMode = themeModeEl.dataset.themeMode; D.savePrefs(state.prefs); render(); return; }

    const accentEl = t.closest('[data-accent]');
    if (accentEl) { state.prefs.accentHex = accentEl.dataset.accent; D.savePrefs(state.prefs); render(); return; }

    if (t.closest('#signout-btn')) {
      await D.authRepo.signOut();
      state.user = null;
      await refreshData();
      showToast('Signed out.');
      navigate('home');
      return;
    }

    if (t.closest('#edit-profile-btn')) {
      openModal(`
        <h3>Edit Profile</h3>
        <form id="edit-prof-form" class="stack">
          <div class="field"><label>Full Name</label><input class="input" name="name" value="${esc(state.user.fullName)}" required /></div>
          <div class="field"><label>Mobile Number</label><input class="input mono" name="mobile" value="${esc(state.user.mobile)}" maxlength="10" required /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">Cancel</button>
            <button type="submit" class="btn btn-accent btn-sm">Save</button>
          </div>
        </form>
      `);
      document.getElementById('edit-prof-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        try {
          state.user = await D.authRepo.updateProfile(state.user.id, fd.get('name'), fd.get('mobile'));
          closeModal();
          await refreshData();
          showToast('Profile updated.');
          render();
        } catch (err) { setError(err.message); }
      });
      return;
    }

    if (t.closest('#change-password-btn')) {
      openModal(`
        <h3>Change Password</h3>
        <form id="chg-pass-form" class="stack">
          <div class="field"><label>New Password</label><input class="input" name="pass" type="password" minlength="6" required /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">Cancel</button>
            <button type="submit" class="btn btn-accent btn-sm">Update</button>
          </div>
        </form>
      `);
      document.getElementById('chg-pass-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        try {
          await D.authRepo.changePassword(state.user.id, fd.get('pass'));
          closeModal();
          showToast('Password updated.');
        } catch (err) { setError(err.message); }
      });
      return;
    }

    // Admin Controls
    const admTab = t.closest('[data-admin-tab]');
    if (admTab) { state.adminTab = admTab.dataset.adminTab; render(); return; }

    const admFilter = t.closest('[data-admin-filter]');
    if (admFilter) { state.adminFilter = admFilter.dataset.adminFilter; render(); return; }

    const admStatus = t.closest('[data-adm-status]');
    if (admStatus) {
      try {
        await D.bookingRepo.adminUpdateBooking(admStatus.dataset.admId, admStatus.dataset.admStatus);
        await refreshData();
        showToast('Booking updated.');
        render();
      } catch (err) { setError(err.message); }
      return;
    }

    const admReject = t.closest('[data-adm-reject]');
    if (admReject) {
      const id = admReject.dataset.admReject;
      openModal(`
        <h3>Reject Booking</h3>
        <form id="reject-form" class="stack">
          <div class="field"><label>Reason (required)</label><input class="input" name="reason" placeholder="e.g. Slot unavailable, shop closed" required /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">Cancel</button>
            <button type="submit" class="btn btn-danger btn-sm">Reject Booking</button>
          </div>
        </form>
      `);
      document.getElementById('reject-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        try {
          await D.bookingRepo.adminUpdateBooking(id, 'rejected', fd.get('reason'));
          closeModal();
          await refreshData();
          showToast('Booking rejected.');
          render();
        } catch (err) { setError(err.message); }
      });
      return;
    }

    const admResched = t.closest('[data-adm-resched]');
    if (admResched) {
      const id = admResched.dataset.admResched;
      openModal(`
        <h3>Reschedule Appointment</h3>
        <form id="adm-resched-form" class="stack">
          <div class="field"><label>New Date</label><input class="input mono" name="date" type="date" value="${D.todayIso()}" required /></div>
          <div class="field"><label>New Time</label><input class="input mono" name="time" type="time" value="15:00" required /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">Cancel</button>
            <button type="submit" class="btn btn-accent btn-sm">Save &amp; Notify</button>
          </div>
        </form>
      `);
      document.getElementById('adm-resched-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        try {
          await D.bookingRepo.adminUpdateBooking(id, 'reschedule', null, fd.get('date'), fd.get('time'));
          closeModal();
          await refreshData();
          showToast('Appointment rescheduled.');
          render();
        } catch (err) { setError(err.message); }
      });
      return;
    }

    const admPay = t.closest('[data-adm-pay]');
    if (admPay) {
      await D.bookingRepo.adminVerifyPayment(admPay.dataset.admId, admPay.dataset.admPay);
      await refreshData();
      showToast('Payment verified as Paid.');
      render();
      return;
    }

    if (t.closest('#admin-walkin-btn')) {
      openModal(`
        <h3>Add Walk-In Booking</h3>
        <form id="walkin-form" class="stack">
          <div class="field"><label>Customer Name</label><input class="input" name="name" required /></div>
          <div class="field"><label>Mobile (optional)</label><input class="input mono" name="mobile" maxlength="10" /></div>
          <div class="field">
            <label>Service</label>
            <select class="select" name="serviceId">
              ${state.services.map((svc) => `<option value="${esc(svc.id)}">${esc(svc.name)} (${D.formatInr(svc.priceInr)})</option>`).join('')}
            </select>
          </div>
          <div class="grid-2">
            <div class="field"><label>Date</label><input class="input mono" name="date" type="date" value="${D.todayIso()}" required /></div>
            <div class="field"><label>Time</label><input class="input mono" name="time" type="time" value="16:00" required /></div>
          </div>
          <label class="row small"><input type="checkbox" name="markPaid" checked /> Mark Cash payment as Paid</label>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">Cancel</button>
            <button type="submit" class="btn btn-accent btn-sm">Add Walk-In</button>
          </div>
        </form>
      `);
      document.getElementById('walkin-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        try {
          await D.bookingRepo.createWalkIn({
            customerName: fd.get('name'),
            customerMobile: fd.get('mobile'),
            serviceId: fd.get('serviceId'),
            bookingDate: fd.get('date'),
            startTime: fd.get('time'),
            paymentMethod: 'cash',
            markPaid: !!fd.get('markPaid')
          });
          closeModal();
          await refreshData();
          showToast('Walk-in added.');
          render();
        } catch (err) { setError(err.message); }
      });
      return;
    }

    if (t.closest('#admin-add-service-btn') || t.closest('[data-edit-svc]')) {
      const editId = t.closest('[data-edit-svc]') ? t.closest('[data-edit-svc]').dataset.editSvc : null;
      const svc = editId ? state.services.find((x) => x.id === editId) : { name: '', category: 'Haircut', description: '', durationMinutes: 30, priceInr: 150, imageKey: 'haircut', isPopular: false, isActive: true };
      openModal(`
        <h3>${editId ? 'Edit Service' : 'Add Service'}</h3>
        <form id="svc-form" class="stack">
          <div class="field"><label>Name</label><input class="input" name="name" value="${esc(svc.name)}" required /></div>
          <div class="grid-2">
            <div class="field">
              <label>Category</label>
              <select class="select" name="category">
                ${['Haircut', 'Beard', 'Facial', 'Massage', 'Hair Spa', 'Hair Colour', 'Package'].map((c) => `<option ${svc.category === c ? 'selected' : ''}>${c}</option>`).join('')}
              </select>
            </div>
            <div class="field"><label>Price (₹)</label><input class="input mono" name="priceInr" type="number" min="10" value="${svc.priceInr}" required /></div>
          </div>
          <div class="field"><label>Duration (min)</label><input class="input mono" name="durationMinutes" type="number" min="10" value="${svc.durationMinutes}" required /></div>
          <div class="field"><label>Description</label><input class="input" name="description" value="${esc(svc.description)}" /></div>
          <label class="row small"><input type="checkbox" name="isPopular" ${svc.isPopular ? 'checked' : ''} /> Show in Featured Home Grid</label>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">Cancel</button>
            <button type="submit" class="btn btn-accent btn-sm">Save Service</button>
          </div>
        </form>
      `);
      document.getElementById('svc-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        try {
          await D.serviceRepo.upsertService({
            id: editId,
            name: fd.get('name').trim(),
            category: fd.get('category'),
            description: fd.get('description').trim(),
            durationMinutes: Number(fd.get('durationMinutes')),
            priceInr: Number(fd.get('priceInr')),
            imageKey: fd.get('category').toLowerCase(),
            isPopular: !!fd.get('isPopular'),
            isActive: true
          }, !editId);
          closeModal();
          await refreshData();
          showToast(editId ? 'Service updated.' : 'Service added.');
          render();
        } catch (err) { setError(err.message); }
      });
      return;
    }

    const delSvc = t.closest('[data-del-svc]');
    if (delSvc && confirm('Delete this service?')) {
      await D.serviceRepo.deleteService(delSvc.dataset.delSvc);
      await refreshData();
      showToast('Service deleted.');
      render();
      return;
    }

    if (t.closest('#admin-edit-offer-btn')) {
      const o = state.offers[0];
      openModal(`
        <h3>Edit Promo Offer</h3>
        <form id="offer-form" class="stack">
          <div class="field"><label>Promo Code</label><input class="input mono" name="code" value="${esc(o.code)}" required /></div>
          <div class="field"><label>Title</label><input class="input" name="title" value="${esc(o.title)}" required /></div>
          <div class="field"><label>Subtitle</label><input class="input" name="subtitle" value="${esc(o.subtitle)}" /></div>
          <div class="field"><label>Discount (%)</label><input class="input mono" name="discountPercent" type="number" min="1" max="80" value="${o.discountPercent}" required /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">Cancel</button>
            <button type="submit" class="btn btn-accent btn-sm">Save Offer</button>
          </div>
        </form>
      `);
      document.getElementById('offer-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        await D.serviceRepo.upsertOffer({
          ...o,
          code: fd.get('code').trim().toUpperCase(),
          title: fd.get('title').trim(),
          subtitle: fd.get('subtitle').trim(),
          discountPercent: Number(fd.get('discountPercent'))
        }, false);
        closeModal();
        await refreshData();
        showToast('Offer updated.');
        render();
      });
      return;
    }

    const delBlk = t.closest('[data-del-block]');
    if (delBlk) {
      await D.settingsRepo.deleteBlockedSlot(delBlk.dataset.delBlock);
      await refreshData();
      showToast('Block removed.');
      render();
      return;
    }
  });

  document.addEventListener('change', async (e) => {
    const wh = e.target.closest('[data-wh-toggle]');
    if (wh) {
      const dow = Number(wh.dataset.whToggle);
      const existing = state.workingHours.find((h) => h.dayOfWeek === dow);
      if (existing) {
        await D.settingsRepo.saveWorkingHour({ ...existing, isOpen: wh.checked });
        await refreshData();
        showToast(`${existing.dayName} updated.`);
        render();
      }
    }
  });

  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    deferredInstallPrompt = e;
  });

  // Boot
  (async function boot() {
    await D.initStore();
    state.user = await D.authRepo.restoreSession();
    await refreshData();
    render();
    if ('serviceWorker' in navigator && location.protocol.startsWith('http')) {
      navigator.serviceWorker.register('sw.js').catch(() => {});
    }
  })();
})();
