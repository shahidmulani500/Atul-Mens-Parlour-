/* Atul Salon — Production Web & Capacitor App (Alabaster Light & Pitch-Black Gold Dark + EN/MR/HI) */
(function () {
  'use strict';

  const D = window.AtulSaloonData;
  const I18N = window.AtulSalonI18n;
  const F = window.AtulSalonFeatures;
  const ADMIN_IDLE_MS = 15 * 60 * 1000;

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

  const initialPrefs = D.loadPrefs();

  const state = {
    page: 'home', // home | book | gallery | contact | bookings | notifications | profile | auth | admin
    isBooting: true,
    isSubmitting: false,
    prefs: initialPrefs,
    user: null,
    shopSettings: null,
    workingHours: [],
    blockedSlots: [],
    services: [],
    offers: [],
    slotBoard: [],
    bookings: [],
    notifications: [],
    publicReviews: [],
    customerReviews: [],
    adminReviews: [],
    hairstyleFavorites: [],
    adminCustomers: [],
    adminPayments: [],
    adminAuditLogs: [],

    isOffline: typeof navigator !== 'undefined' ? navigator.onLine === false : false,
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
    selectedHairstyle: null,
    hairstyleNotes: '',
    bookingsTab: 'upcoming',

    // Atul Advisor state
    advisorWorkspaceOpen: false,
    advisorSelfieDataUrl: null,
    advisorOptimizedInput: null,
    advisorCameraActive: false,
    advisorConsent: false,
    advisorAnalyzing: false,
    advisorStage: null,
    advisorResult: null,
    advisorMetrics: null,
    advisorError: null,
    advisorAbortController: null,

    // Auth state (no OTP, no prefilled admin username)
    authMode: 'login', // login | signup | forgot | reset | admin
    recoveryAccessToken: null,
    recoveryError: null,
    emailPendingConfirmation: null,
    lastAdminActivityAt: Date.now(),

    // Settings explicit Save draft (instant preview; reverts if user leaves without saving)
    settingsDraft: {
      fullName: '',
      mobile: '',
      language: initialPrefs.language,
      themeMode: initialPrefs.themeMode,
      accentHex: initialPrefs.accentHex,
      notificationsEnabled: initialPrefs.notificationsEnabled
    },
    settingsSaved: false,

    // Admin view state
    adminTab: 'appointments',
    adminFilter: 'all',
    adminReviewFilter: 'all',

    // Screen-scoped inline messages (no global error popup)
    authError: null,
    authSuccess: null,
    bookingError: null,
    bookingsError: null,
    settingsError: null,
    adminError: null,
    modalError: null,
    pinError: null,

    // App PIN Lock
    isPinLocked: D.pinManager.hasPin(),
    hiddenSinceAt: null
  };

  let deferredInstallPrompt = null;
  let toastTimer = null;
  let pinLockTimer = null;
  let realtimeDisconnect = null;
  let activeCameraStream = null;

  function activeLang() {
    return state.page === 'profile' ? (state.settingsDraft.language || state.prefs.language) : state.prefs.language;
  }

  function activeThemeMode() {
    return state.page === 'profile' ? (state.settingsDraft.themeMode || state.prefs.themeMode) : state.prefs.themeMode;
  }

  function activeAccentHex() {
    return state.page === 'profile' ? (state.settingsDraft.accentHex || state.prefs.accentHex) : state.prefs.accentHex;
  }

  function t(key, ...args) {
    const overrides = state.shopSettings ? state.shopSettings.i18nOverrides : {};
    return I18N.t(key, activeLang(), overrides, ...args);
  }

  function catLabel(rawCat) {
    const overrides = state.shopSettings ? state.shopSettings.i18nOverrides : {};
    return I18N.categoryLabel(rawCat, activeLang(), overrides);
  }

  function statLabel(status) {
    const overrides = state.shopSettings ? state.shopSettings.i18nOverrides : {};
    return I18N.statusLabel(status, activeLang(), overrides);
  }

  function syncSettingsDraftFromState() {
    state.settingsDraft = {
      fullName: state.user ? state.user.fullName : '',
      mobile: state.user ? state.user.mobile : '',
      language: state.prefs.language,
      themeMode: state.prefs.themeMode,
      accentHex: state.prefs.accentHex,
      notificationsEnabled: state.prefs.notificationsEnabled
    };
  }

  // ---- Theme & Accent ----
  function resolveIsDark() {
    const mode = activeThemeMode();
    if (mode === 'dark') return true;
    if (mode === 'light') return false;
    return window.matchMedia && window.matchMedia('(prefers-color-scheme: dark)').matches;
  }

  function applyTheme() {
    const dark = resolveIsDark();
    document.documentElement.setAttribute('data-theme', dark ? 'dark' : 'light');
    document.documentElement.setAttribute('lang', activeLang() || 'en');
    const accentName = activeAccentHex();
    const preset = D.ACCENT_PRESETS.find((p) => p.name === accentName) || D.ACCENT_PRESETS[0];
    const root = document.documentElement.style;
    root.setProperty('--accent', dark ? preset.dark : preset.light);
    root.setProperty('--accent-hover', dark ? preset.hoverDark : preset.hoverLight);
    root.setProperty('--accent-soft', hexToRgba(dark ? preset.dark : preset.light, dark ? 0.20 : 0.12));
    root.setProperty('--on-accent', dark ? '#000000' : '#FFFFFF');
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', dark ? '#000000' : preset.light);
  }

  // ---- Offline Status ----
  function updateOfflineBanner() {
    const banner = document.getElementById('offline-banner');
    const textEl = document.getElementById('offline-banner-text');
    if (!banner || !textEl) return;
    if (state.isOffline) {
      textEl.textContent = t('offline_banner');
      banner.classList.remove('hidden');
    } else {
      banner.classList.add('hidden');
    }
  }

  // ---- Feedback ----
  function showToast(msg) {
    const el = document.getElementById('toast');
    if (!el) return;
    el.textContent = msg;
    el.classList.remove('hidden');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add('hidden'), 3000);
  }

  function inlineErrorHtml(msg) {
    return msg ? `<div class="inline-error" role="alert">${esc(msg)}</div>` : '';
  }

  function openModal(html) {
    state.modalError = null;
    document.getElementById('modal-content').innerHTML = html;
    document.getElementById('modal-backdrop').classList.remove('hidden');
  }

  function setModalError(msg) {
    state.modalError = msg;
    const el = document.getElementById('modal-error');
    if (el) {
      el.textContent = msg || '';
      el.classList.toggle('hidden', !msg);
    }
  }

  function closeModal() {
    state.modalError = null;
    document.getElementById('modal-backdrop').classList.add('hidden');
    document.getElementById('modal-content').innerHTML = '';
  }

  function passwordInputHtml({ id, name = '', label, minLength = 8, autocomplete = 'current-password', required = true, mono = false }) {
    return `
      <div class="field">
        <label for="${esc(id)}">${esc(label)}</label>
        <div class="password-wrap">
          <input id="${esc(id)}" ${name ? `name="${esc(name)}"` : ''} type="password" class="input${mono ? ' mono' : ''}" minlength="${minLength}" autocomplete="${esc(autocomplete)}" ${required ? 'required' : ''} />
          <button type="button" class="password-toggle-btn" data-toggle-pass="${esc(id)}" aria-label="${esc(t('show_password'))}">
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M1 12s4-8 11-8 11 8 11 8-4 8-11 8-11-8-11-8z"/><circle cx="12" cy="12" r="3"/></svg>
          </button>
        </div>
      </div>
    `;
  }

  function stopAdvisorCamera() {
    if (activeCameraStream) {
      try { activeCameraStream.getTracks().forEach((tr) => tr.stop()); } catch {}
      activeCameraStream = null;
    }
    state.advisorCameraActive = false;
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
    state.publicReviews = D.reviewRepo ? await D.reviewRepo.fetchPublicReviews().catch(() => []) : [];
    state.bookings = state.user ? await D.bookingRepo.fetchBookings(state.user.id, isAdmin) : [];
    state.notifications = state.user ? await D.notificationRepo.fetchNotifications(state.user.id) : [];
    state.customerReviews = (state.user && D.reviewRepo) ? await D.reviewRepo.fetchCustomerReviews(state.user.id).catch(() => []) : [];
    state.hairstyleFavorites = (state.user && D.styleRepo) ? await D.styleRepo.fetchFavorites(state.user.id).catch(() => []) : [];
    state.adminReviews = (isAdmin && D.reviewRepo) ? await D.reviewRepo.fetchAllReviews().catch(() => []) : [];
    state.adminCustomers = isAdmin ? await D.authRepo.fetchAllCustomers() : [];
    state.adminPayments = isAdmin ? await D.bookingRepo.fetchPayments() : [];
    state.adminAuditLogs = isAdmin ? await D.authRepo.fetchAuditLogs() : [];

    if (!state.selectedServiceId || !state.services.some((s) => s.id === state.selectedServiceId && s.isActive)) {
      const firstActive = state.services.find((s) => s.isActive);
      state.selectedServiceId = firstActive ? firstActive.id : null;
    }
  }

  function navigate(page, opts = {}) {
    if (opts.serviceId) state.selectedServiceId = opts.serviceId;
    if (opts.date) state.selectedDate = opts.date;
    if (opts.slotTime !== undefined) state.selectedSlotTime = opts.slotTime;
    if (opts.offerId !== undefined) {
      state.selectedOfferId = opts.offerId;
      state.applyOffer = !!opts.offerId;
    }
    state.authError = null;
    state.authSuccess = null;
    state.bookingError = null;
    state.bookingsError = null;
    state.settingsError = null;
    state.adminError = null;
    state.settingsSaved = false;

    if (page === 'profile' || state.page === 'profile') {
      syncSettingsDraftFromState();
    }
    if (page === 'admin') {
      state.lastAdminActivityAt = Date.now();
    }
    state.page = page;
    window.scrollTo({ top: 0, behavior: 'smooth' });
    render();
  }

  function statusPill(status) {
    const clsMap = {
      confirmed: 'pill-emerald',
      accepted: 'pill-emerald',
      paid: 'pill-emerald',
      completed: 'pill-emerald',
      pending: 'pill-amber',
      verification_pending: 'pill-amber',
      rejected: 'pill-danger',
      cancelled: 'pill-neutral',
      no_show: 'pill-danger',
      refunded: 'pill-info',
      unpaid: 'pill-neutral'
    };
    const cls = clsMap[status] || 'pill-neutral';
    return `<span class="pill ${cls}">${esc(statLabel(status))}</span>`;
  }

  function mapUrl() {
    const s = state.shopSettings;
    return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(`${s.shopName}, ${s.address}`)}`;
  }

  function whatsappUrl(phoneNumber, customText) {
    const s = state.shopSettings;
    const rawPhone = String(phoneNumber || s.whatsappNumber || s.ownerMobile || '').replace(/\D/g, '');
    const intl = rawPhone.length === 10 ? `91${rawPhone}` : rawPhone;
    const msg = customText || `Hi ${s.ownerName}, I would like to book a grooming slot at ${s.shopName}.`;
    return `https://wa.me/${intl}?text=${encodeURIComponent(msg)}`;
  }

  function smsUrl(phoneNumber, customText) {
    const rawPhone = String(phoneNumber || '').replace(/\D/g, '');
    return `sms:${rawPhone}?body=${encodeURIComponent(customText || '')}`;
  }

  function bookingAlertText(b) {
    const s = state.shopSettings;
    return `Hi ${b.walkInName || 'Guest'}, update from ${s.shopName}: your ${b.serviceName} booking (#${b.bookingCode}) on ${D.friendlyDate(b.bookingDate)} at ${D.formatTime12(b.startTime)} is ${statLabel(b.status).toUpperCase()}. Payment: ${statLabel(b.paymentStatus)} (${D.formatInr(b.finalPriceInr)}).`;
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
    const s = state.shopSettings || {
      shopName: 'Atul Salon',
      ownerName: 'Atul Tathe',
      address: 'Hutatma Chowk, Daund, Pune - 413801'
    };
    const topBrand = document.getElementById('topbar-brand-title');
    const topSub = document.getElementById('topbar-brand-sub');
    const footName = document.getElementById('footer-brand-name');
    const footMeta = document.getElementById('footer-brand-meta');
    if (topBrand) topBrand.textContent = t('app_name');
    if (topSub) topSub.textContent = t('brand_sub');
    if (footName) footName.textContent = s.shopName;
    if (footMeta) footMeta.textContent = `${s.ownerName} · ${s.address}`;

    const privLink = document.getElementById('footer-privacy-link');
    const termsLink = document.getElementById('footer-terms-link');
    const cancelLink = document.getElementById('footer-cancel-link');
    const helpLink = document.getElementById('footer-help-link');
    const delLink = document.getElementById('footer-delete-link');
    const installBtn = document.getElementById('footer-install-btn');
    if (privLink) privLink.textContent = t('privacy_policy');
    if (termsLink) termsLink.textContent = t('terms_nav');
    if (cancelLink) cancelLink.textContent = t('cancel_nav');
    if (helpLink) helpLink.textContent = t('help_nav');
    if (delLink) delLink.textContent = t('delete_account');
    if (installBtn) installBtn.textContent = t('install_app');
    const footerNavMap = { home: t('nav_home'), book: t('nav_book'), gallery: t('nav_gallery'), contact: t('nav_contact'), admin: t('nav_admin') };
    document.querySelectorAll('#footer-links button[data-nav]').forEach((btn) => {
      if (footerNavMap[btn.dataset.nav]) btn.textContent = footerNavMap[btn.dataset.nav];
    });

    const desktopLinks = [
      { id: 'home', label: t('nav_home') },
      { id: 'book', label: t('nav_book') },
      { id: 'gallery', label: t('nav_gallery') },
      { id: 'contact', label: t('nav_contact') },
      { id: 'bookings', label: t('nav_bookings') },
      { id: 'admin', label: t('nav_admin') }
    ];

    document.getElementById('desktop-nav').innerHTML = desktopLinks.map((l) => `
      <button type="button" class="top-nav-link ${state.page === l.id ? 'active' : ''}" data-nav="${l.id}">${esc(l.label)}</button>
    `).join('');

    const unread = unreadCount();
    const bellHtml = state.user ? `
      <button type="button" class="icon-square-btn" data-nav="notifications" aria-label="${esc(t('notifications'))}">
        <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9"/><path d="M13.73 21a2 2 0 0 1-3.46 0"/></svg>
        ${unread > 0 ? '<span class="dot-badge"></span>' : ''}
      </button>
    ` : '';

    const authBtn = state.user
      ? `<button type="button" class="user-pill-btn" data-nav="profile">${esc(state.user.firstName)}</button>`
      : `<button type="button" class="btn btn-accent btn-sm" data-nav="auth">${esc(t('login_btn'))}</button>`;

    document.getElementById('topbar-actions').innerHTML = `${bellHtml}${authBtn}`;

    const mobileTabs = [
      { id: 'home', label: t('nav_home'), icon: `<path d="M3 9.5L12 3l9 6.5V20a1 1 0 0 1-1 1h-5v-6h-6v6H4a1 1 0 0 1-1-1z"/>` },
      { id: 'book', label: t('nav_book_short'), icon: `<rect x="3" y="4" width="18" height="18" rx="2"/><line x1="16" y1="2" x2="16" y2="6"/><line x1="8" y1="2" x2="8" y2="6"/><line x1="3" y1="10" x2="21" y2="10"/>` },
      { id: 'bookings', label: t('nav_bookings'), icon: `<path d="M9 5H7a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2"/><rect x="9" y="3" width="6" height="4" rx="1"/>` },
      { id: 'profile', label: t('nav_profile'), icon: `<path d="M20 21v-2a4 4 0 0 0-4-4H8a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/>` },
      { id: 'admin', label: t('nav_admin'), icon: `<path d="M12 2l3 7h7l-5.5 4.2L18.5 21 12 16.8 5.5 21l2-7.8L2 9h7z"/>` }
    ];
    document.getElementById('bottom-nav').innerHTML = mobileTabs.map((tab) => `
      <button type="button" class="bottom-nav-btn ${state.page === tab.id ? 'active' : ''}" data-nav="${tab.id}">
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${tab.icon}</svg>
        <span>${esc(tab.label)}</span>
      </button>
    `).join('');
  }

  function renderLoadingSkeletons() {
    return `
      <section class="stack" aria-busy="true">
        <div class="skeleton-card">
          <div class="skeleton-bar" style="width:36%;"></div>
          <div class="skeleton-bar" style="width:72%; height:28px;"></div>
          <div class="skeleton-bar" style="width:55%;"></div>
        </div>
        <div class="services-grid">
          ${[1, 2, 3, 4, 5, 6].map(() => `
            <div class="skeleton-card">
              <div class="skeleton-bar" style="width:45%;"></div>
              <div class="skeleton-bar" style="width:80%; height:20px;"></div>
              <div class="skeleton-bar" style="width:92%;"></div>
              <div class="skeleton-bar" style="width:40%;"></div>
            </div>
          `).join('')}
        </div>
      </section>
    `;
  }

  // ---- Screen Renderers ----
  function renderHome() {
    const s = state.shopSettings;
    const offer = state.offers.find((o) => o.isActive);
    const categories = ['All', ...D.SERVICE_CATEGORIES];
    const activeServices = state.services.filter((svc) => svc.isActive);
    const q = state.searchQuery.trim().toLowerCase();
    let visible = activeServices.filter((svc) => {
      const catOk = state.selectedCategory === 'All' || svc.category.toLowerCase() === state.selectedCategory.toLowerCase();
      const qOk = !q || svc.name.toLowerCase().includes(q) || svc.description.toLowerCase().includes(q) || svc.category.toLowerCase().includes(q);
      return catOk && qOk;
    });
    if (state.selectedCategory === 'All' && !q && !state.showFullMenu) {
      const popular = visible.filter((svc) => svc.isPopular);
      visible = (popular.length ? popular : visible).slice(0, 6);
    }

    const weekday = state.workingHours.find((h) => h.dayOfWeek === 1);
    const weekend = state.workingHours.find((h) => h.dayOfWeek === 6);

    return `
      <section class="hero-section">
        <div>
          <span class="eyebrow-pill">${esc(t('eyebrow_hero'))}</span>
          <h1 class="hero-title">${esc(t('hero_title_pre'))} <span class="accent">${esc(s.shopName)}</span>.</h1>
          <p class="hero-lead">${esc(t('hero_lead', s.ownerName))}</p>
          <div class="hero-cta-row">
            <button type="button" class="btn btn-accent" data-nav="book">${esc(t('book_a_slot'))}</button>
            <a class="btn btn-outline" href="tel:${esc(s.ownerMobile)}">${esc(t('call_label', s.ownerMobile))}</a>
            <a class="btn btn-whatsapp" href="${whatsappUrl(s.whatsappNumber || s.ownerMobile)}" target="_blank" rel="noopener">${esc(t('whatsapp_alert'))}</a>
          </div>
        </div>

        <aside class="highlights-card">
          <div class="highlights-head">
            <span class="highlights-label">${esc(t('today_highlights'))}</span>
            <span class="pill pill-emerald">${esc(t('open_daily'))}</span>
          </div>
          <div class="hours-pair">
            <div class="mini-box">
              <div class="lbl">${esc(t('mon_fri'))}</div>
              <div class="val">${esc(weekday && weekday.isOpen ? `${D.formatTime12(weekday.openTime)} - ${D.formatTime12(weekday.closeTime)}` : t('blocked'))}</div>
            </div>
            <div class="mini-box">
              <div class="lbl">${esc(t('sat_sun'))}</div>
              <div class="val">${esc(weekend && weekend.isOpen ? `${D.formatTime12(weekend.openTime)} - ${D.formatTime12(weekend.closeTime)}` : t('blocked'))}</div>
            </div>
          </div>
          <div class="address-box" data-open-map="1" role="button" tabindex="0" title="${esc(t('google_maps'))}">
            ${esc(s.address)}
          </div>
          <p class="muted small">${esc(t('browse_freely'))}</p>
        </aside>
      </section>

      ${offer ? `
        <section class="promo-banner">
          <div>
            <span class="promo-code-badge">${esc(offer.code || 'OFFER')}</span>
            <h3>${esc(offer.title)}</h3>
            <p class="muted small">${esc(offer.subtitle || `${offer.discountPercent}% off (${offer.code})`)}</p>
          </div>
          <button type="button" class="btn btn-outline" data-claim-offer="${esc(offer.id)}" data-offer-service="${esc(offer.serviceId || '')}">${esc(t('book_now_link'))}</button>
        </section>
      ` : ''}

      <section class="stack" style="gap: 20px;">
        <div class="section-head">
          <div>
            <h2>${esc(t('services_prices'))}</h2>
            <p>${esc(t('services_sub'))}</p>
          </div>
          <div class="field" style="min-width:260px; max-width:340px; width:100%;">
            <label for="home-search">${esc(t('search_label'))}</label>
            <div class="search-box">
              <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" class="muted"><circle cx="11" cy="11" r="8"/><line x1="21" y1="21" x2="16.65" y2="16.65"/></svg>
              <input type="search" id="home-search" value="${esc(state.searchQuery)}" aria-label="${esc(t('search_label'))}" />
            </div>
          </div>
        </div>

        <div class="chip-row">
          ${categories.map((cat) => `
            <button type="button" class="chip ${state.selectedCategory === cat ? 'active' : ''}" data-cat="${esc(cat)}">${esc(catLabel(cat))}</button>
          `).join('')}
        </div>

        ${visible.length ? `
          <div class="services-grid">
            ${visible.map((svc) => `
              <article class="service-card" data-book-service="${esc(svc.id)}" role="button" tabindex="0">
                <div>
                  <div class="service-card-head">
                    <img class="service-thumb" src="${esc(D.serviceImagePath(svc.imageKey, svc.photoUrl))}" alt="${esc(I18N.serviceName(svc, activeLang()))}" loading="lazy" decoding="async" />
                    <div style="flex:1; min-width:0;">
                      <div class="service-top">
                        <span class="cat-tag">${esc(catLabel(svc.category))}</span>
                        <span class="price-mono">${D.formatInr(svc.priceInr)}</span>
                      </div>
                      <h4>${esc(I18N.serviceName(svc, activeLang()))}</h4>
                    </div>
                  </div>
                  <p class="service-desc" style="margin-top:10px;">${esc(I18N.serviceDesc(svc, activeLang()) || catLabel(svc.category))}</p>
                </div>
                <div class="service-foot">
                  <span class="duration-mono">${esc(t('mins_short', svc.durationMinutes))}</span>
                  <span class="book-now-link">${esc(t('book_now_link'))}</span>
                </div>
              </article>
            `).join('')}
          </div>
        ` : `
          <div class="card" style="text-align:center; padding: 36px 20px;">
            <h3 style="margin-bottom: 6px;">${esc(t('no_matching_services'))}</h3>
            <p class="muted small" style="margin-bottom: 14px;">${esc(t('try_another_filter'))}</p>
            <button type="button" class="btn btn-outline btn-sm" id="reset-filter-btn">${esc(t('reset_filter'))}</button>
          </div>
        `}

        ${state.selectedCategory === 'All' && !q && activeServices.length > 6 ? `
          <div style="text-align:center;">
            <button type="button" class="btn btn-elevated" id="toggle-full-menu-btn">
              ${esc(state.showFullMenu ? t('show_featured') : t('view_full_menu', activeServices.length))}
            </button>
          </div>
        ` : ''}
      </section>

      ${renderStyleAdvisorSection()}
      ${renderVerifiedReviewsSection()}
    `;
  }

  function renderStyleAdvisorSection() {
    const analysis = state.advisorResult;
    const recs = analysis && Array.isArray(analysis.recommendations) ? analysis.recommendations : [];
    const presets = F ? F.CURATED_HAIRSTYLE_PRESETS : [];
    const hairCutSvc = state.services.find((x) => x.isActive && /haircut/i.test(x.name)) || state.services.find((x) => x.isActive);
    const workspaceVisible = state.advisorWorkspaceOpen || !!state.advisorSelfieDataUrl || state.advisorCameraActive || !!analysis;
    const stageTextMap = {
      preparing: t('stage_preparing'),
      analyzing: t('stage_analyzing'),
      finding: t('stage_finding'),
      recommendations: t('stage_recommendations')
    };

    return `
      <section class="card stack" id="atul-advisor-section" style="margin-top:8px;">
        <div class="section-head" style="margin-bottom:0;">
          <div>
            <h3>${esc(t('style_advisor_title'))}</h3>
            <p>${esc(t('style_advisor_sub'))}</p>
          </div>
          ${state.selectedHairstyle ? `<span class="pill pill-emerald">${esc(t('selected_hairstyle_banner', state.selectedHairstyle))}</span>` : ''}
        </div>

        ${!state.advisorSelfieDataUrl && !analysis ? `
          <div class="ai-intro-box stack-sm" id="meet-atul-advisor-intro">
            <span class="pill pill-amber">${esc(t('advisor_intro_title'))}</span>
            <h4>${esc(t('advisor_intro_subtitle'))}</h4>
            <p class="small muted">${esc(t('advisor_intro_description'))}</p>
            <div>
              <button type="button" class="btn btn-accent" id="advisor-start-btn">${esc(t('advisor_intro_cta'))}</button>
            </div>
          </div>
        ` : ''}

        ${workspaceVisible ? `
          <div class="row">
            <button type="button" class="btn btn-accent btn-sm" id="advisor-camera-btn" ${state.advisorAnalyzing ? 'disabled' : ''}>${esc(state.advisorSelfieDataUrl ? t('retake_photo') : t('take_selfie'))}</button>
            <label class="btn btn-outline btn-sm" style="cursor:pointer;">
              ${esc(t('upload_photo'))}
              <input type="file" id="advisor-file-input" accept="image/*" capture="user" style="display:none;" />
            </label>
            ${state.advisorSelfieDataUrl ? `<button type="button" class="btn btn-danger-soft btn-sm" id="advisor-remove-photo">${esc(t('remove_photo'))}</button>` : ''}
          </div>
        ` : ''}

        ${state.advisorError ? `
          <div class="inline-error row-between" style="flex-wrap:wrap; gap:8px;">
            <span>${esc(state.advisorError)}</span>
            ${state.advisorSelfieDataUrl && state.advisorConsent && !state.advisorAnalyzing ? `<button type="button" class="btn btn-outline btn-sm" id="advisor-retry-btn">${esc(t('retry_analysis_btn'))}</button>` : ''}
          </div>
        ` : ''}

        ${state.advisorCameraActive ? `
          <div class="ai-preview-box">
            <video id="advisor-video" autoplay playsinline muted></video>
          </div>
          <div class="row">
            <button type="button" class="btn btn-accent btn-sm" id="advisor-capture-btn">${esc(t('capture_selfie'))}</button>
            <button type="button" class="btn btn-outline btn-sm" id="advisor-stop-camera-btn">${esc(t('stop_camera'))}</button>
          </div>
        ` : ''}

        ${state.advisorSelfieDataUrl ? `
          <div class="ai-preview-box">
            <img src="${esc(state.advisorSelfieDataUrl)}" alt="Customer selfie preview for Atul Advisor" />
          </div>
          <label class="row small" style="cursor:pointer;">
            <input type="checkbox" id="advisor-consent-check" ${state.advisorConsent ? 'checked' : ''} />
            <span>${esc(t('privacy_consent_label'))}</span>
          </label>
          <div class="row">
            ${state.advisorAnalyzing ? `
              <div class="mini-box row-between" style="width:100%; gap:10px;">
                <span class="small"><strong>${esc(stageTextMap[state.advisorStage] || t('analyzing_label'))}</strong></span>
                <button type="button" class="btn btn-outline btn-sm" id="advisor-cancel-btn">${esc(t('cancel_analysis_btn'))}</button>
              </div>
            ` : `
              <button type="button" class="btn btn-accent btn-sm" id="advisor-analyze-btn">
                ${esc(t('analyze_face_btn'))}
              </button>
            `}
          </div>
        ` : ''}

        ${state.advisorMetrics && analysis ? `
          <div class="row" style="gap:8px; flex-wrap:wrap;">
            <span class="pill pill-neutral">${esc(t('perf_summary_fmt', (state.advisorMetrics.totalMs / 1000).toFixed(2), Math.max(1, Math.round((state.advisorMetrics.optimizedBytes || 1024) / 1024))))}</span>
            ${state.advisorMetrics.cached ? `<span class="pill pill-emerald">${esc(t('cached_result_badge'))}</span>` : ''}
          </div>
        ` : ''}

        ${analysis ? `
          <div class="mini-box stack-sm">
            <div class="row" style="gap:10px;">
              <span class="pill pill-amber">${esc(t('face_shape_label'))}: <strong>${esc(analysis.faceShape || 'Oval')}</strong></span>
              ${analysis.hairTexture ? `<span class="pill pill-neutral">${esc(t('hair_texture_label'))}: ${esc(analysis.hairTexture)}</span>` : ''}
              ${analysis.hairLength ? `<span class="pill pill-neutral">${esc(t('existing_length_label'))}: ${esc(analysis.hairLength)}</span>` : ''}
              ${analysis.hairlineVisibility ? `<span class="pill pill-neutral">${esc(t('hairline_label'))}: ${esc(analysis.hairlineVisibility)}</span>` : ''}
            </div>
            ${analysis.faceProportions ? `<p class="small muted">${esc(analysis.faceProportions)}</p>` : ''}
          </div>
          ${recs.length ? `
            <h4>${esc(t('top_5_recommendations'))}</h4>
            <div class="stack">
              ${recs.slice(0, 5).map((r, idx) => `
                <div class="mini-box row-between" style="flex-wrap:wrap; gap:10px;">
                  <div style="flex:1; min-width:220px;">
                    <div class="row">
                      <strong>#${esc(r.rank || idx + 1)} ${esc(r.name)}</strong>
                      ${r.matchScore ? `<span class="pill pill-emerald">${esc(t('match_score', r.matchScore))}</span>` : ''}
                    </div>
                    <p class="small muted" style="margin-top:4px;">${esc(r.reason || '')}</p>
                    ${r.barberInstructions ? `<p class="small muted"><em>${esc(r.barberInstructions)}</em></p>` : ''}
                  </div>
                  <div class="row">
                    ${state.user ? `<button type="button" class="btn btn-outline btn-sm" data-save-style="${esc(r.name)}" data-style-shape="${esc(analysis.faceShape || '')}" data-style-note="${esc(r.barberInstructions || r.reason || '')}">${esc(t('save_favorite_btn'))}</button>` : ''}
                    <button type="button" class="btn btn-accent btn-sm" data-book-style="${esc(r.name)}" data-style-note="${esc(r.barberInstructions || r.reason || '')}" data-style-svc="${esc(hairCutSvc ? hairCutSvc.id : '')}">${esc(t('book_this_hairstyle'))}</button>
                  </div>
                </div>
              `).join('')}
            </div>
          ` : ''}
        ` : `
          <div class="stack-sm">
            <p class="small muted">${esc(t('ai_config_web_notice'))}</p>
            <div class="stack">
              ${presets.map((p) => `
                <div class="mini-box row-between" style="flex-wrap:wrap; gap:8px;">
                  <div>
                    <strong>${esc(p.name)}</strong>
                    <span class="pill pill-neutral">${esc(p.suitability)}</span>
                    <div class="small muted">${esc(p.note)}</div>
                  </div>
                  <div class="row">
                    ${state.user ? `<button type="button" class="btn btn-outline btn-sm" data-save-style="${esc(p.name)}" data-style-shape="${esc(p.suitability)}" data-style-note="${esc(p.note)}">${esc(t('save_favorite_btn'))}</button>` : ''}
                    <button type="button" class="btn btn-accent btn-sm" data-book-style="${esc(p.name)}" data-style-note="${esc(p.note)}" data-style-svc="${esc(hairCutSvc ? hairCutSvc.id : '')}">${esc(t('book_this_hairstyle'))}</button>
                  </div>
                </div>
              `).join('')}
            </div>
          </div>
        `}

        ${state.hairstyleFavorites.length ? `
          <hr class="divider" />
          <h4>${esc(t('saved_favorites_title'))} (${state.hairstyleFavorites.length})</h4>
          <div class="row" style="flex-wrap:wrap;">
            ${state.hairstyleFavorites.map((fav) => `
              <span class="pill pill-neutral" style="gap:8px; padding:6px 10px;">
                <strong>${esc(fav.styleName)}</strong>
                <button type="button" class="text-link" data-book-style="${esc(fav.styleName)}" data-style-note="${esc(fav.notes || '')}">${esc(t('book_now_link'))}</button>
                <button type="button" class="text-link" style="color:var(--danger);" data-del-style="${esc(fav.id)}">✕</button>
              </span>
            `).join('')}
          </div>
        ` : ''}
      </section>
    `;
  }

  function renderVerifiedReviewsSection() {
    const reviews = state.publicReviews || [];
    const avg = reviews.length
      ? (reviews.reduce((sum, r) => sum + Number(r.rating || 5), 0) / reviews.length).toFixed(1)
      : null;

    return `
      <section class="stack" style="margin-top:8px;">
        <div class="section-head" style="margin-bottom:0;">
          <div>
            <h3>${esc(t('reviews_title'))}</h3>
            <p>${avg ? esc(t('reviews_summary', avg, reviews.length)) : esc(t('no_reviews_yet'))}</p>
          </div>
          ${avg ? `<span class="pill pill-amber">★ ${esc(avg)} (${reviews.length})</span>` : ''}
        </div>
        ${reviews.length ? `
          <div class="services-grid">
            ${reviews.slice(0, 6).map((rev) => `
              <article class="review-card">
                <div class="row-between">
                  <strong>${esc(rev.customerName)}</strong>
                  <span class="pill pill-amber">${'★'.repeat(Math.max(1, Math.min(5, rev.rating)))}</span>
                </div>
                ${rev.serviceName ? `<span class="small muted">${esc(rev.serviceName)}</span>` : ''}
                <p class="small">${esc(rev.comment)}</p>
                ${rev.suggestions ? `<p class="small muted"><em>${esc(rev.suggestions)}</em></p>` : ''}
              </article>
            `).join('')}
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
      false,
      {
        enabled: s.lunchBreakEnabled !== false,
        start: s.lunchBreakStart || '14:00',
        end: s.lunchBreakEnd || '17:00'
      }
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

    const userPendingList = state.user
      ? state.bookings.filter((b) => b.customerId === state.user.id && b.status === 'pending')
      : [];
    const userPendingBookings = userPendingList.length;
    const isBlocked = Boolean(state.user && state.user.isBlocked);
    const isUnverified = Boolean(state.user && state.user.role !== 'admin' && !state.user.phoneVerified);
    const bookingDisabled = !service || !state.selectedSlotTime || isBlocked || isUnverified || state.isSubmitting;

    return `
      <div class="section-head">
        <div>
          <span class="eyebrow-pill" style="margin-bottom:8px;">${esc(t('live_availability'))}</span>
          <h2>${esc(t('book_slot_board'))}</h2>
          <p>${esc(t('safe_view_note'))}</p>
        </div>
        <div class="row">
          ${state.user && state.user.role !== 'admin' && userPendingBookings > 0 ? `<span class="pill pill-info">${esc(t('pending_requests_counter', userPendingBookings))}</span>` : ''}
          <span class="pill pill-emerald">${esc(t('free'))} (${freeCount})</span>
          <span class="pill pill-amber">${esc(t('pending'))} (${pendingCount})</span>
          <span class="pill pill-neutral">${esc(t('booked'))} (${bookedCount})</span>
        </div>
      </div>
      ${state.selectedHairstyle ? `
        <div class="mini-box row-between" style="margin-bottom:14px;">
          <div>
            <strong>${esc(t('selected_hairstyle_banner', state.selectedHairstyle))}</strong>
            ${state.hairstyleNotes ? `<div class="small muted">${esc(state.hairstyleNotes)}</div>` : ''}
          </div>
          <button type="button" class="btn btn-outline btn-sm" id="clear-hairstyle-btn">${esc(t('clear_selection'))}</button>
        </div>
      ` : ''}
      ${s.lunchBreakEnabled !== false ? `
        <div class="pill pill-amber" style="display:flex;width:100%;justify-content:center;padding:10px 14px;margin-bottom:14px;">
          ${esc(s.lunchBreakLabel || 'LUNCH & REST BREAK – 2:00 PM to 5:00 PM')}
        </div>
      ` : ''}

      <div class="booking-layout">
        <div class="stack">
          <div class="card stack">
            <div class="field">
              <label for="book-service-select">${esc(t('choose_service'))}</label>
              <select id="book-service-select" class="select">
                ${activeServices.map((svc) => `
                  <option value="${esc(svc.id)}" ${service && svc.id === service.id ? 'selected' : ''}>
                    ${esc(I18N.serviceName(svc, activeLang()))} — ${D.formatInr(svc.priceInr)} (${esc(t('mins_short', svc.durationMinutes))})
                  </option>
                `).join('')}
              </select>
            </div>
            ${service ? `
              <div class="row-between small muted">
                <span>${esc(I18N.serviceDesc(service, activeLang()))}</span>
                <span class="mono"><strong>${esc(t('mins_short', service.durationMinutes))}</strong></span>
              </div>
            ` : ''}
          </div>

          <div class="card stack">
            <h4>${esc(t('select_date'))}</h4>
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
              <h4>${esc(t('live_time_slots', D.friendlyDate(state.selectedDate)))}</h4>
              <span class="mono small muted">${s.slotIntervalMinutes} min</span>
            </div>
            ${slots.length ? `
              <div class="slots-grid">
                ${slots.map((sl) => {
                  const selected = state.selectedSlotTime === sl.time24 && sl.state === 'free';
                  const cls = selected ? 'selected' : sl.state;
                  const lbl = selected ? t('selected_free')
                    : sl.state === 'free' ? t('free')
                    : sl.state === 'pending' ? `${t('pending')} · ${sl.firstName || 'Guest'}`
                    : sl.state === 'booked' ? `${t('booked')} · ${sl.firstName || 'Guest'}`
                    : sl.reason || t('blocked');
                  return `
                    <button type="button" class="slot-tile ${cls}" data-slot="${sl.time24}" ${sl.state !== 'free' ? 'disabled' : ''}>
                      <span class="slot-time">${esc(sl.displayLabel)}</span>
                      <span class="slot-status">${esc(lbl)}</span>
                    </button>
                  `;
                }).join('')}
              </div>
            ` : `
              <p class="muted small">${esc(t('no_open_slots', D.friendlyDate(state.selectedDate)))}</p>
            `}
          </div>
        </div>

        <div class="card stack">
          <h3>${esc(t('booking_summary'))}</h3>
          ${service ? `
            <div class="mini-box">
              <div class="row-between">
                <strong>${esc(I18N.serviceName(service, activeLang()))}</strong>
                <span class="price-mono">${D.formatInr(service.priceInr)}</span>
              </div>
              <div class="small muted" style="margin-top:4px;">
                ${esc(D.friendlyDate(state.selectedDate))} · ${state.selectedSlotTime ? esc(D.formatTime12(state.selectedSlotTime)) : esc(t('select_free_slot_cta'))} · ${esc(t('mins_short', service.durationMinutes))}
              </div>
              ${state.selectedHairstyle ? `<div class="small muted" style="margin-top:4px;">${esc(t('selected_hairstyle_banner', state.selectedHairstyle))}</div>` : ''}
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
            <strong>${esc(t('total_payable'))}</strong>
            <span class="price-mono" style="font-size:1.35rem;">${D.formatInr(finalPrice)}</span>
          </div>
          ${discount > 0 ? `<div class="small emerald-text">-${D.formatInr(discount)}</div>` : ''}

          <hr class="divider" />

          <h4>${esc(t('payment_method'))}</h4>
          <div class="segment">
            <button type="button" class="${state.paymentMethod === 'cash' ? 'active' : ''}" data-pay="cash">${esc(t('cash_at_shop'))}</button>
            <button type="button" class="${state.paymentMethod === 'upi' ? 'active' : ''}" data-pay="upi">${esc(t('pay_by_upi'))}</button>
          </div>

          ${state.paymentMethod === 'upi' ? `
            <div class="qr-frame">
              <img src="assets/gpay_qr_code.png" alt="Atul Salon Google Pay UPI QR Code for ${esc(s.upiId)}" loading="lazy" decoding="async" />
              <span>UPI ID: ${esc(s.upiId)}</span>
            </div>
            <div class="row" style="gap:8px;">
              <button type="button" class="btn btn-outline btn-sm" id="copy-upi-btn" style="flex:1;">${esc(t('copy_upi_id'))}</button>
              <a class="btn btn-accent btn-sm" href="${esc(upiUri)}" style="flex:1;">${esc(t('pay_with_upi', D.formatInr(finalPrice)))}</a>
            </div>
            <div class="field">
              <label for="book-utr-input">${esc(t('upi_utr_label'))}</label>
              <input id="book-utr-input" class="input mono" value="${esc(state.utrRef)}" />
              <span class="field-help">${esc(t('upi_verification_note'))}</span>
            </div>
          ` : `
            <p class="small muted">${D.formatInr(finalPrice)} · ${esc(t('cash_at_shop'))} (${esc(s.shopName)})</p>
          `}

          <div class="field">
            <label for="book-note-input">${esc(t('note_for_owner', s.ownerName))}</label>
            <input id="book-note-input" class="input" maxlength="200" value="${esc(state.customerNote)}" />
          </div>

          ${isBlocked ? inlineErrorHtml(t('err_account_blocked')) : ''}
          ${isUnverified ? inlineErrorHtml(t('err_verify_phone_first')) : ''}
          ${inlineErrorHtml(state.bookingError)}

          <button type="button" class="btn btn-accent btn-block" id="confirm-booking-btn" ${bookingDisabled ? 'disabled' : ''}>
            ${state.isSubmitting
              ? `<span class="spinner" style="display:inline-block;width:14px;height:14px;border:2px solid currentColor;border-top-color:transparent;border-radius:50%;animation:spin 0.8s linear infinite;margin-right:8px;vertical-align:middle;"></span>${esc(t('please_wait') || 'Booking...')}`
              : state.user
                ? (state.selectedSlotTime ? esc(t('request_slot_cta', D.formatTime12(state.selectedSlotTime), D.formatInr(finalPrice))) : esc(t('select_free_slot_cta')))
                : esc(t('login_to_confirm'))}
          </button>
        </div>
      </div>
    `;
  }

  function renderGallery() {
    const items = [
      { src: 'assets/img_service_haircut.webp', title: 'Haircut', sub: `${catLabel('Hair cut')} · ₹150` },
      { src: 'assets/img_service_beard.webp', title: 'Beard Trim', sub: `${catLabel('Beard')} · ₹80` },
      { src: 'assets/img_service_shave.webp', title: 'Shave', sub: `${catLabel('Beard')} · ₹70` },
      { src: 'assets/img_service_hair_wash.webp', title: 'Hair Wash', sub: `${catLabel('Hair spa')} · ₹100` },
      { src: 'assets/img_service_head_massage.webp', title: 'Head Massage', sub: `${catLabel('Massage')} · ₹150` },
      { src: 'assets/img_service_hair_colour.webp', title: 'Hair Colour', sub: `${catLabel('Hair Color')} · ₹400` },
      { src: 'assets/img_cat_facial.webp', title: 'Facial', sub: `${catLabel('Facial')} · ₹500` },
      { src: 'assets/img_service_cleanup.webp', title: 'Cleanup', sub: `${catLabel('Cleanup')} · ₹300` }
    ];
    return `
      <div class="section-head">
        <div>
          <h2>${esc(t('studio_gallery'))}</h2>
          <p>${esc(state.shopSettings.shopName)} · ${esc(state.shopSettings.ownerName)}</p>
        </div>
        <button type="button" class="btn btn-accent btn-sm" data-nav="book">${esc(t('book_a_slot'))}</button>
      </div>
      <div class="gallery-grid">
        ${items.map((it) => `
          <article class="gallery-card">
            <img src="${it.src}" alt="${esc(it.title)}" loading="lazy" decoding="async" />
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
          <h2>${esc(t('visit_contact'))}</h2>
          <p>${esc(s.shopName)} · ${esc(s.address)}</p>
        </div>
      </div>
      <div class="booking-layout">
        <div class="card stack">
          <h3>${esc(s.shopName)}</h3>
          <p class="muted">${esc(s.ownerName)}</p>
          <p class="muted mono">${esc(s.ownerMobile)}</p>
          ${s.contactEmail ? `<p class="muted small">${esc(s.contactEmail)}</p>` : ''}
          <p class="muted">${esc(s.address)}</p>
          <div class="row">
            <a class="btn btn-accent" href="tel:${esc(s.ownerMobile)}">${esc(t('call_label', s.ownerMobile))}</a>
            <a class="btn btn-whatsapp" href="${whatsappUrl(s.whatsappNumber || s.ownerMobile)}" target="_blank" rel="noopener">${esc(t('whatsapp_alert'))}</a>
            <a class="btn btn-outline" href="${mapUrl()}" target="_blank" rel="noopener">${esc(t('google_maps'))}</a>
          </div>
          <hr class="divider" />
          <h4>${esc(t('opening_hours'))}</h4>
          <div class="table-wrap">
            <table>
              <tbody>
                ${state.workingHours.map((h) => `
                  <tr>
                    <td><strong>${esc(h.dayName)}</strong></td>
                    <td class="mono">${h.isOpen ? `${esc(D.formatTime12(h.openTime))} – ${esc(D.formatTime12(h.closeTime))}` : `<span class="muted">${esc(t('blocked'))}</span>`}</td>
                  </tr>
                `).join('')}
              </tbody>
            </table>
          </div>
        </div>

        <div class="card stack">
          <h3>${esc(t('pay_by_upi'))}</h3>
          <div class="qr-frame">
            <img src="assets/gpay_qr_code.png" alt="Atul Salon Google Pay QR Code" loading="lazy" decoding="async" />
            <span>UPI ID: ${esc(s.upiId)}</span>
          </div>
          <button type="button" class="btn btn-outline btn-block" id="contact-copy-upi">${esc(t('copy_upi_id'))}</button>
        </div>
      </div>
    `;
  }

  function renderBookings() {
    if (!state.user) {
      return `
        <div class="card" style="text-align:center; padding: 48px 20px;">
          <h2 style="margin-bottom:8px;">${esc(t('my_bookings'))}</h2>
          <p class="muted small" style="margin-bottom:18px;">${esc(t('login_to_confirm'))}</p>
          <button type="button" class="btn btn-accent" data-nav="auth">${esc(t('login_tab'))} / ${esc(t('signup_tab'))}</button>
        </div>
      `;
    }
    const active = state.bookings.filter((b) => b.status === 'pending' || b.status === 'confirmed');
    const history = state.bookings.filter((b) => b.status !== 'pending' && b.status !== 'confirmed');
    const list = state.bookingsTab === 'upcoming' ? active : history;

    return `
      <div class="section-head">
        <div>
          <h2>${esc(t('my_bookings'))}</h2>
          <p>${esc(state.user.fullName)}</p>
        </div>
        <button type="button" class="btn btn-accent btn-sm" data-nav="book">+ ${esc(t('nav_book'))}</button>
      </div>

      ${inlineErrorHtml(state.bookingsError)}

      <div class="segment" style="max-width:340px;">
        <button type="button" class="${state.bookingsTab === 'upcoming' ? 'active' : ''}" data-btab="upcoming">${esc(t('upcoming'))} (${active.length})</button>
        <button type="button" class="${state.bookingsTab === 'history' ? 'active' : ''}" data-btab="history">${esc(t('history'))} (${history.length})</button>
      </div>

      ${list.length ? `
        <div class="stack">
          ${list.map((b) => {
            const hasReview = state.customerReviews.some((r) => r.bookingId === b.id);
            return `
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
                ${b.selectedHairstyle ? `<p class="small muted" style="margin-top:3px;">${esc(t('selected_hairstyle_banner', b.selectedHairstyle))}</p>` : ''}
                ${b.utrReference ? `<p class="mono small muted">UTR: ${esc(b.utrReference)}</p>` : ''}
                ${b.rejectionReason ? `<p class="small" style="color:var(--danger); margin-top:4px;">${esc(b.rejectionReason)}</p>` : ''}
                ${b.requestedRescheduleDate ? `<p class="small" style="color:var(--amber); margin-top:4px;">${esc(t('reschedule'))}: ${esc(D.friendlyDate(b.requestedRescheduleDate))} ${esc(D.formatTime12(b.requestedRescheduleTime))}</p>` : ''}
              </div>
              <hr class="divider" />
              <div class="row">
                <button type="button" class="btn btn-outline btn-sm" data-receipt-id="${esc(b.id)}">${esc(t('view_receipt'))}</button>
                ${(b.status === 'pending' || b.status === 'confirmed') ? `
                  <button type="button" class="btn btn-elevated btn-sm" data-resched-id="${esc(b.id)}">${esc(t('reschedule'))}</button>
                  <button type="button" class="btn btn-danger-soft btn-sm" data-cancel-id="${esc(b.id)}">${esc(t('cancel'))}</button>
                ` : ''}
                ${b.status === 'completed' ? (hasReview
                  ? `<span class="pill pill-emerald">${esc(t('review_submitted_badge'))}</span>`
                  : `<button type="button" class="btn btn-accent btn-sm" data-review-booking="${esc(b.id)}">${esc(t('write_review'))}</button>`) : ''}
              </div>
            </article>
            `;
          }).join('')}
        </div>
      ` : `
        <div class="card" style="text-align:center; padding: 36px 20px;">
          <p class="muted small" style="margin-bottom:14px;">—</p>
          <button type="button" class="btn btn-accent btn-sm" data-nav="book">${esc(t('book_a_slot'))}</button>
        </div>
      `}
    `;
  }

  function renderNotifications() {
    if (!state.user) {
      return `
        <div class="card" style="text-align:center; padding:48px 20px;">
          <h2>${esc(t('notifications'))}</h2>
          <p class="muted small" style="margin:8px 0 18px;">${esc(t('login_to_confirm'))}</p>
          <button type="button" class="btn btn-accent" data-nav="auth">${esc(t('login_btn'))}</button>
        </div>
      `;
    }
    return `
      <div class="section-head">
        <div>
          <h2>${esc(t('notifications'))}</h2>
          <p>${unreadCount()}</p>
        </div>
        ${unreadCount() > 0 ? `<button type="button" class="btn btn-outline btn-sm" id="mark-all-read-btn">${esc(t('mark_all_read'))}</button>` : ''}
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
      ` : `<div class="card" style="text-align:center; padding:36px;">—</div>`}
    `;
  }

  function renderProfile() {
    const s = state.shopSettings;
    const isAdmin = state.user && state.user.role === 'admin';
    const d = state.settingsDraft;
    const hasPin = D.pinManager.hasPin();

    return `
      <div class="section-head">
        <div>
          <h2>${esc(t('profile_settings'))}</h2>
          <p>${esc(s.shopName)} · ${esc(s.address)}</p>
        </div>
        ${state.settingsSaved ? `<span class="pill pill-emerald">${esc(t('saved_label'))}</span>` : ''}
      </div>

      ${inlineErrorHtml(state.settingsError)}

      <div class="booking-layout">
        <div class="stack">
          <div class="card stack">
            <div class="row-between">
              <div class="row">
                <div class="avatar-circle">${esc(state.user ? state.user.firstName.slice(0, 1).toUpperCase() : 'G')}</div>
                <div>
                  <h3>${esc(state.user ? state.user.fullName : 'Guest')}</h3>
                  <p class="small muted">${esc(state.user ? `${state.user.mobile}${state.user.email ? ` · ${state.user.email}` : ''}` : t('login_to_confirm'))}</p>
                  <div class="row" style="margin-top:4px;">
                    ${state.user ? `<span class="pill ${isAdmin ? 'pill-amber' : 'pill-neutral'}">${esc(isAdmin ? t('nav_admin') : 'Customer')}</span>` : ''}
                    ${state.user && state.user.phoneVerified ? `<span class="pill pill-emerald">${esc(t('verified_badge'))}</span>` : ''}
                    ${state.user && state.user.isBlocked ? `<span class="pill pill-danger">${esc(t('blocked_badge'))}</span>` : ''}
                  </div>
                </div>
              </div>
              ${!state.user ? `<button type="button" class="btn btn-accent btn-sm" data-nav="auth">${esc(t('login_btn'))}</button>` : ''}
            </div>

            ${state.user ? `
              <hr class="divider" />
              <div class="field">
                <label for="draft-fullname">${esc(t('full_name_label'))}</label>
                <input id="draft-fullname" class="input" value="${esc(d.fullName)}" />
              </div>
              <div class="field">
                <label for="draft-mobile">${esc(t('mobile_number_label'))}</label>
                <input id="draft-mobile" class="input mono" maxlength="10" value="${esc(d.mobile)}" />
              </div>
            ` : ''}
          </div>

          ${state.user ? `
            <form id="email-update-form" class="card stack">
              <h4>${esc(t('email_address_card'))}</h4>
              <div class="small muted">${esc(t('current_email_label'))}: <strong>${esc(state.user.email || '—')}</strong></div>
              ${state.emailPendingConfirmation ? `<div class="inline-success">${esc(t('email_confirmation_pending', state.emailPendingConfirmation))}</div>` : ''}
              <div class="field">
                <label for="update-email-input">${esc(t('new_email_label'))}</label>
                <input id="update-email-input" name="newEmail" type="email" class="input" value="${esc(state.user.email || '')}" required />
              </div>
              <button type="submit" class="btn btn-outline btn-sm" ${state.isSubmitting ? 'disabled' : ''}>${esc(t('update_email_btn'))}</button>
            </form>
          ` : ''}

          <div class="card stack">
            <h4>${esc(t('language_section'))}</h4>
            <div class="segment">
              ${I18N.LANGUAGES.map((lang) => `
                <button type="button" class="${d.language === lang.code ? 'active' : ''}" data-draft-lang="${esc(lang.code)}">${esc(lang.nativeLabel)}</button>
              `).join('')}
            </div>

            <h4>${esc(t('appearance'))}</h4>
            <div class="segment">
              <button type="button" class="${d.themeMode === 'light' ? 'active' : ''}" data-draft-theme="light">${esc(t('theme_light'))}</button>
              <button type="button" class="${d.themeMode === 'dark' ? 'active' : ''}" data-draft-theme="dark">${esc(t('theme_dark'))}</button>
              <button type="button" class="${d.themeMode === 'system' ? 'active' : ''}" data-draft-theme="system">${esc(t('theme_system'))}</button>
            </div>

            <div class="stack-sm">
              <span class="small muted"><strong>Accent</strong> (${esc(d.accentHex)})</span>
              <div class="row">
                ${D.ACCENT_PRESETS.map((p) => {
                  const col = resolveIsDark() ? p.dark : p.light;
                  return `<button type="button" class="swatch ${d.accentHex === p.name ? 'active' : ''}" style="background:${col};" data-draft-accent="${esc(p.name)}" title="${esc(p.name)}" aria-label="${esc(p.name)}"></button>`;
                }).join('')}
              </div>
            </div>

            <label class="row-between small" style="cursor:pointer;">
              <span><strong>${esc(t('booking_notifications'))}</strong></span>
              <input type="checkbox" id="draft-notif-toggle" ${d.notificationsEnabled ? 'checked' : ''} />
            </label>

            <p class="small muted">${esc(t('settings_instant_note'))}</p>
            <div class="row-between">
              <button type="button" class="btn btn-accent" id="save-settings-btn" ${state.isSubmitting ? 'disabled' : ''}>${esc(t('save_settings'))}</button>
              ${state.settingsSaved ? `<span class="inline-success" style="padding:7px 14px;">${esc(t('saved_label'))}</span>` : ''}
            </div>
          </div>

          <div class="card stack">
            <h4>${esc(t('downloads_exports_title'))}</h4>
            <p class="small muted">${esc(t('downloads_exports_sub', (I18N.LANGUAGES.find((l) => l.code === activeLang()) || I18N.LANGUAGES[0]).nativeLabel))}</p>
            <div class="row">
              <button type="button" class="btn btn-outline btn-sm" id="download-catalog-btn">${esc(t('download_catalog_btn'))}</button>
              ${state.user ? `<button type="button" class="btn btn-outline btn-sm" id="download-bookings-btn">${esc(t('download_bookings_btn'))}</button>` : ''}
            </div>
          </div>
        </div>

        <div class="stack">
          <div class="card stack-sm">
            <div class="row-between" style="flex-wrap:wrap; gap:10px;">
              <div>
                <h4>${esc(t('style_advisor_title'))}</h4>
                <p class="small muted">${esc(t('style_advisor_sub'))}</p>
              </div>
              <button type="button" class="btn btn-accent btn-sm" data-open-advisor="1">${esc(t('advisor_intro_cta'))}</button>
            </div>
          </div>

          <div class="card stack">
            <h4>${esc(t('app_lock_title'))}</h4>
            <p class="small muted">
              ${hasPin ? 'PIN protection enabled (salted PBKDF2 hash). Locked after 5 wrong tries for 30s.' : 'Set a 4–6 digit PIN to lock Atul Salon when returning from background.'}
            </p>
            <div class="row">
              <button type="button" class="btn btn-outline btn-sm" id="set-pin-btn">${esc(hasPin ? t('change_pin') : t('set_pin'))}</button>
              ${hasPin ? `<button type="button" class="btn btn-danger-soft btn-sm" id="remove-pin-btn">${esc(t('remove_pin'))}</button>` : ''}
            </div>
          </div>

          ${isAdmin ? `
            <div class="card-elevated row-between">
              <div>
                <h4>${esc(t('admin_panel'))}</h4>
                <p class="small muted">${esc(s.shopName)} · ${esc(s.ownerName)}</p>
              </div>
              <button type="button" class="btn btn-accent btn-sm" data-nav="admin">${esc(t('nav_admin'))} →</button>
            </div>
          ` : ''}

          <div class="card" style="padding:0; overflow:hidden;">
            <button type="button" class="list-row" data-nav="notifications">
              <span><strong>${esc(t('notifications'))}</strong><br/><span class="small muted">${unreadCount()}</span></span>
              <span>→</span>
            </button>
            <button type="button" class="list-row" id="profile-upi-btn">
              <span><strong>${esc(t('pay_by_upi'))}</strong><br/><span class="mono small muted">${esc(s.upiId)}</span></span>
              <span>→</span>
            </button>
            <button type="button" class="list-row" data-open-map="1">
              <span><strong>${esc(s.shopName)}</strong><br/><span class="small muted">${esc(s.address)}</span></span>
              <span>→</span>
            </button>
            <a class="list-row" href="privacy.html" style="color:var(--ink);">
              <span><strong>${esc(t('privacy_policy'))}</strong><br/><span class="small muted">privacy.html</span></span>
              <span>→</span>
            </a>
            <a class="list-row" href="terms.html" style="color:var(--ink);">
              <span><strong>${esc(t('terms_of_service'))}</strong><br/><span class="small muted">terms.html</span></span>
              <span>→</span>
            </a>
            <a class="list-row" href="cancellation.html" style="color:var(--ink);">
              <span><strong>${esc(t('cancellation_policy'))}</strong><br/><span class="small muted">cancellation.html</span></span>
              <span>→</span>
            </a>
            <a class="list-row" href="help.html" style="color:var(--ink);">
              <span><strong>${esc(t('help_support'))}</strong><br/><span class="small muted">help.html</span></span>
              <span>→</span>
            </a>
            <button type="button" class="list-row" id="profile-install-btn">
              <span><strong>Install App (PWA)</strong><br/><span class="small muted">Android &amp; iOS</span></span>
              <span>→</span>
            </button>
            ${state.user ? `
              <button type="button" class="list-row" id="change-password-btn">
                <span><strong>${esc(t('change_password'))}</strong></span>
                <span>→</span>
              </button>
              <button type="button" class="list-row" id="delete-account-btn">
                <span style="color:var(--danger);"><strong>${esc(t('delete_account'))}</strong></span>
                <span>→</span>
              </button>
              <button type="button" class="list-row" id="signout-btn">
                <span style="color:var(--danger);"><strong>${esc(t('sign_out'))}</strong></span>
                <span>→</span>
              </button>
            ` : `
              <a class="list-row" href="delete-account.html" style="color:var(--ink);">
                <span><strong>${esc(t('delete_account'))}</strong><br/><span class="small muted">delete-account.html</span></span>
                <span>→</span>
              </a>
            `}
          </div>
        </div>
      </div>
    `;
  }

  function renderAuth(forcedMode = null) {
    const mode = forcedMode || state.authMode;
    const isAdminTab = mode === 'admin';

    return `
      <div style="max-width:460px; width:100%; margin: 12px auto;">
        <div style="text-align:center; margin-bottom:22px;">
          <div class="monogram-badge lg">AS</div>
          <h2>${esc(state.shopSettings.shopName)}</h2>
          <p class="small muted" style="margin-top:4px;">${esc(t('auth_subtitle', state.shopSettings.ownerName, state.shopSettings.address))}</p>
        </div>

        <div class="card stack">
          ${(mode !== 'forgot' && mode !== 'reset') ? `
            <div class="segment">
              <button type="button" class="${mode === 'login' ? 'active' : ''}" data-auth-mode="login">${esc(t('login_tab'))}</button>
              <button type="button" class="${mode === 'signup' ? 'active' : ''}" data-auth-mode="signup">${esc(t('signup_tab'))}</button>
              <button type="button" class="${mode === 'admin' ? 'active' : ''}" data-auth-mode="admin">${esc(t('admin_login_tab'))}</button>
            </div>
          ` : `
            <div class="row-between">
              <h3>${esc(t('reset_password'))}</h3>
              <button type="button" class="text-link" data-auth-mode="login">← ${esc(t('login_tab'))}</button>
            </div>
          `}

          ${inlineErrorHtml(state.authError)}
          ${state.authSuccess ? `<div class="inline-success" role="status">${esc(state.authSuccess)}</div>` : ''}

          <form id="auth-form" class="stack" autocomplete="off">
            ${isAdminTab ? `
              <div class="field">
                <label for="auth-admin-user">${esc(t('admin_username_label'))}</label>
                <input id="auth-admin-user" class="input mono" autocomplete="off" required />
              </div>
              ${passwordInputHtml({ id: 'auth-pass', label: t('admin_password_label'), autocomplete: 'current-password' })}
            ` : mode === 'login' ? `
              <div class="field">
                <label for="auth-mobile">${esc(t('mobile_or_email_label'))}</label>
                <input id="auth-mobile" class="input mono" maxlength="10" inputmode="numeric" autocomplete="off" required />
              </div>
              ${passwordInputHtml({ id: 'auth-pass', label: t('password_label'), autocomplete: 'current-password' })}
              <div style="text-align:right; margin-top:-6px;">
                <button type="button" class="text-link" data-auth-mode="forgot">${esc(t('forgot_password'))}</button>
              </div>
            ` : mode === 'signup' ? `
              <div class="field">
                <label for="auth-name">${esc(t('full_name_label'))}</label>
                <input id="auth-name" class="input" autocomplete="off" required />
              </div>
              <div class="field">
                <label for="auth-mobile">${esc(t('mobile_number_label'))}</label>
                <input id="auth-mobile" class="input mono" maxlength="10" inputmode="numeric" autocomplete="off" required />
              </div>
              <div class="field">
                <label for="auth-email">${esc(t('optional_email_label'))}</label>
                <input id="auth-email" type="email" class="input" autocomplete="off" required />
              </div>
              ${passwordInputHtml({ id: 'auth-pass', label: t('new_password_label'), autocomplete: 'new-password' })}
              <div class="card-elevated small muted" style="padding:10px 12px;">
                ${esc(t('safe_view_note'))}
              </div>
            ` : mode === 'forgot' ? `
              <div class="field">
                <label for="auth-email">${esc(t('optional_email_label'))}</label>
                <input id="auth-email" type="email" class="input" autocomplete="off" required />
              </div>
            ` : (!state.recoveryAccessToken || state.recoveryError) ? `
              <div class="inline-error stack-sm" role="alert">
                <strong>${esc(t('reset_link_invalid_title'))}</strong>
                <span>${esc(state.recoveryError || t('reset_link_invalid_body'))}</span>
              </div>
              <button type="button" class="btn btn-accent btn-block" data-auth-mode="forgot">${esc(t('request_new_reset_link'))}</button>
            ` : `
              ${passwordInputHtml({ id: 'auth-pass', label: t('new_password_label'), autocomplete: 'new-password' })}
              ${passwordInputHtml({ id: 'auth-pass-confirm', label: t('confirm_password_label'), autocomplete: 'new-password' })}
            `}

            ${(mode === 'reset' && (!state.recoveryAccessToken || state.recoveryError)) ? '' : `<button type="submit" class="btn btn-accent btn-block" ${state.isSubmitting ? 'disabled' : ''}>
              ${state.isSubmitting ? `<span class="spinner" style="display:inline-block;width:14px;height:14px;border:2px solid currentColor;border-top-color:transparent;border-radius:50%;animation:spin 0.8s linear infinite;margin-right:8px;vertical-align:middle;"></span>` : ''}
              ${esc(
                state.isSubmitting
                  ? (mode === 'signup' ? (t('creating_account') || 'Creating account...') : (t('please_wait') || 'Please wait...'))
                  : isAdminTab ? t('admin_login_tab')
                  : mode === 'login' ? t('login_tab')
                  : mode === 'signup' ? t('signup_tab')
                  : mode === 'forgot' ? t('send_reset_link')
                  : t('update_password_cta')
              )}
            </button>`}
          </form>
        </div>

        <div class="card-elevated small muted" style="margin-top:16px; padding:12px;">
          ${D.isSupabaseMode
            ? `Supabase Auth · <strong>${esc(state.shopSettings.shopName)}</strong>`
            : `Configure <code>web/supabase-config.example.js</code> with Supabase credentials for live authentication.`}
        </div>
      </div>
    `;
  }

  // ---- Admin Portal ----
  function renderAdmin() {
    if (!state.user || state.user.role !== 'admin') {
      return renderAuth('admin');
    }

    const today = D.todayIso();
    const todayCount = state.bookings.filter((b) => b.bookingDate === today && b.status !== 'cancelled' && b.status !== 'rejected').length;
    const pendingCount = state.bookings.filter((b) => b.status === 'pending').length;
    const upiPendingCount = state.bookings.filter((b) => b.paymentStatus === 'verification_pending').length;
    const earnings = state.adminPayments.filter((p) => p.status === 'paid').reduce((sum, p) => sum + Number(p.amountInr || 0), 0);

    return `
      <div class="section-head">
        <div>
          <h1 style="font-size:2.15rem;">${esc(t('admin_panel'))}</h1>
          <p>${esc(state.shopSettings.shopName)} · ${esc(state.shopSettings.ownerName)} · Asia/Kolkata (IST)</p>
        </div>
        <div class="row" style="gap:8px;">
          <button type="button" class="btn btn-accent" id="admin-walkin-btn">${esc(t('adm_walkin_btn'))}</button>
          <button type="button" class="btn btn-outline btn-danger-soft" id="admin-logout-btn" style="color:var(--danger);">${esc(t('adm_logout_btn'))}</button>
        </div>
      </div>

      ${inlineErrorHtml(state.adminError)}

      <div class="kpi-grid">
        <div class="kpi-card">
          <div class="kpi-label">${esc(t('adm_today_appts'))}</div>
          <div class="kpi-value">${todayCount}</div>
        </div>
        <div class="kpi-card">
          <div class="kpi-label">${esc(t('adm_pending_reqs'))}</div>
          <div class="kpi-value accent">${pendingCount}</div>
        </div>
        <div class="kpi-card">
          <div class="kpi-label">${esc(t('adm_upi_verif'))}</div>
          <div class="kpi-value amber">${upiPendingCount}</div>
        </div>
        <div class="kpi-card">
          <div class="kpi-label">${esc(t('adm_earnings'))}</div>
          <div class="kpi-value emerald">${D.formatInr(earnings)}</div>
        </div>
      </div>

      <div class="chip-row" style="border-bottom:1px solid var(--border); padding-bottom:14px;">
        ${[
          ['appointments', t('adm_tab_appointments')],
          ['reviews', t('admin_reviews_tab')],
          ['services', t('adm_tab_services')],
          ['settings', t('adm_tab_settings')],
          ['ledger', t('adm_tab_ledger')],
          ['audit', t('audit_logs')]
        ].map(([id, label]) => `
          <button type="button" class="chip ${state.adminTab === id ? 'active' : ''}" data-admin-tab="${id}">${esc(label)}</button>
        `).join('')}
      </div>

      ${state.adminTab === 'appointments' ? renderAdminAppointments()
        : state.adminTab === 'reviews' ? renderAdminReviews()
        : state.adminTab === 'services' ? renderAdminServicesOffers()
        : state.adminTab === 'settings' ? renderAdminSettings()
        : state.adminTab === 'audit' ? renderAdminAuditLogs()
        : renderAdminLedger()}
    `;
  }

  function renderAdminReviews() {
    const reviews = state.adminReviews || [];
    const approved = reviews.filter((r) => r.approvalStatus === 'approved' && r.isVisible !== false);
    const avg = approved.length
      ? (approved.reduce((s, r) => s + Number(r.rating || 5), 0) / approved.length).toFixed(1)
      : '—';
    const filtered = reviews.filter((r) => state.adminReviewFilter === 'all' || r.approvalStatus === state.adminReviewFilter);

    return `
      <div class="stack">
        <div class="mini-box row-between">
          <div>
            <strong>${esc(t('reviews_title'))}</strong>
            <div class="small muted">${esc(t('reviews_summary', avg, approved.length))}</div>
          </div>
          <span class="pill pill-amber">${reviews.length}</span>
        </div>

        <div class="chip-row">
          ${[
            ['all', t('filter_all')],
            ['pending', t('filter_pending')],
            ['approved', t('filter_approved')],
            ['rejected', t('filter_rejected')]
          ].map(([key, label]) => `
            <button type="button" class="chip ${state.adminReviewFilter === key ? 'active' : ''}" data-adm-rev-filter="${key}">${esc(label)}</button>
          `).join('')}
        </div>

        ${filtered.length ? filtered.map((r) => `
          <article class="card stack" style="gap:8px;">
            <div class="row-between">
              <div class="row">
                <strong>${esc(r.customerName)}</strong>
                <span class="pill pill-amber">${'★'.repeat(Math.max(1, Math.min(5, r.rating)))}</span>
                <span class="pill ${r.approvalStatus === 'approved' ? 'pill-emerald' : r.approvalStatus === 'rejected' ? 'pill-danger' : 'pill-amber'}">${esc(t('filter_' + r.approvalStatus))}</span>
                ${r.isVisible === false ? `<span class="pill pill-neutral">${esc(t('hidden_badge'))}</span>` : ''}
              </div>
              <span class="mono small muted">${esc((r.createdAt || '').slice(0, 10))}</span>
            </div>
            ${r.serviceName ? `<div class="small muted">${esc(r.serviceName)}${r.stylistRating ? ` · Stylist ★${r.stylistRating}` : ''}</div>` : ''}
            ${r.serviceExperience ? `<div class="small muted">${esc(r.serviceExperience)}</div>` : ''}
            <p class="small">${esc(r.comment)}</p>
            ${r.suggestions ? `<p class="small muted"><em>${esc(r.suggestions)}</em></p>` : ''}
            ${r.moderationNote ? `<p class="small" style="color:var(--danger);">${esc(r.moderationNote)}</p>` : ''}
            <hr class="divider" />
            <div class="row">
              ${r.approvalStatus !== 'approved' ? `<button type="button" class="btn btn-emerald btn-sm" data-adm-rev-approve="${esc(r.id)}">${esc(t('approve_btn'))}</button>` : ''}
              ${r.approvalStatus !== 'rejected' ? `<button type="button" class="btn btn-danger btn-sm" data-adm-rev-reject="${esc(r.id)}">${esc(t('reject_btn'))}</button>` : ''}
              <button type="button" class="btn btn-outline btn-sm" data-adm-rev-vis="${esc(r.id)}" data-vis="${r.isVisible !== false ? '1' : '0'}">${esc(r.isVisible !== false ? t('hide_btn') : t('show_btn'))}</button>
              <button type="button" class="btn btn-danger-soft btn-sm" data-adm-rev-del="${esc(r.id)}">${esc(t('delete_btn'))}</button>
            </div>
          </article>
        `).join('') : `<div class="card muted" style="text-align:center; padding:28px;">${esc(t('no_reviews_yet'))}</div>`}
      </div>
    `;
  }

  function renderAdminAppointments() {
    const filtered = state.bookings.filter((b) => state.adminFilter === 'all' || b.status === state.adminFilter);
    return `
      <div class="stack">
        <div class="chip-row">
          ${['all', 'pending', 'confirmed', 'completed', 'rejected', 'cancelled', 'no_show'].map((f) => `
            <button type="button" class="chip ${state.adminFilter === f ? 'active' : ''}" data-admin-filter="${f}">${esc(f === 'all' ? t('cat_all') : statLabel(f))}</button>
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
              ${b.selectedHairstyle ? `<div class="small muted" style="margin-top:3px;">${esc(t('selected_hairstyle_banner', b.selectedHairstyle))}</div>` : ''}
              ${b.requestedRescheduleDate ? `<div class="small" style="color:var(--amber); margin-top:4px;">Customer requested reschedule: ${esc(D.friendlyDate(b.requestedRescheduleDate))} ${esc(D.formatTime12(b.requestedRescheduleTime))}</div>` : ''}
            </div>
            <hr class="divider" />
            <div class="row">
              <button type="button" class="btn btn-outline btn-sm" data-receipt-id="${esc(b.id)}">${esc(t('view_receipt'))}</button>
              ${b.status === 'pending' ? `
                <button type="button" class="btn btn-emerald btn-sm" data-adm-status="confirmed" data-adm-id="${esc(b.id)}">${esc(t('adm_accept'))}</button>
                <button type="button" class="btn btn-danger btn-sm" data-adm-reject="${esc(b.id)}">${esc(t('adm_reject'))}</button>
              ` : ''}
              ${(b.status === 'pending' || b.status === 'confirmed') ? `
                <button type="button" class="btn btn-elevated btn-sm" data-adm-resched="${esc(b.id)}">${esc(t('reschedule'))}</button>
              ` : ''}
              ${b.status === 'confirmed' ? `
                <button type="button" class="btn btn-emerald btn-sm" data-adm-status="completed" data-adm-id="${esc(b.id)}">${esc(t('adm_complete'))}</button>
                <button type="button" class="btn btn-danger-soft btn-sm" data-adm-status="no_show" data-adm-id="${esc(b.id)}">${esc(t('adm_no_show'))}</button>
              ` : ''}
              ${b.paymentStatus === 'verification_pending' ? `
                <button type="button" class="btn btn-accent btn-sm" data-adm-pay="paid" data-adm-id="${esc(b.id)}">${esc(t('adm_verify_upi'))}</button>
              ` : b.paymentStatus === 'unpaid' && b.status !== 'cancelled' && b.status !== 'rejected' ? `
                <button type="button" class="btn btn-outline btn-sm" data-adm-pay="paid" data-adm-id="${esc(b.id)}">${esc(t('adm_mark_paid'))}</button>
              ` : ''}
              ${b.walkInMobile ? `
                <a class="btn btn-whatsapp btn-sm" href="${whatsappUrl(b.walkInMobile, bookingAlertText(b))}" target="_blank" rel="noopener">${esc(t('whatsapp_alert'))}</a>
                <a class="btn btn-outline btn-sm" href="${smsUrl(b.walkInMobile, bookingAlertText(b))}">${esc(t('sms_alert'))}</a>
              ` : ''}
            </div>
          </article>
        `).join('') : `<div class="card muted" style="text-align:center; padding:32px;">No appointments matching this filter.</div>`}
      </div>
    `;
  }

  function renderAdminServicesOffers() {
    return `
      <div class="stack">
        <div class="card stack">
          <div class="row-between">
            <h3>Banners &amp; Offers (${state.offers.length})</h3>
            <button type="button" class="btn btn-accent btn-sm" id="admin-add-offer-btn">+ Add Banner / Offer</button>
          </div>
          ${state.offers.length ? `
            <div class="stack">
              ${state.offers.map((o) => `
                <div class="mini-box row-between">
                  <div>
                    <div class="row">
                      <span class="promo-code-badge" style="margin:0;">${esc(o.code || 'PROMO')}</span>
                      <strong>${esc(o.title)}</strong>
                      <span class="pill ${o.isActive ? 'pill-emerald' : 'pill-neutral'}">${o.isActive ? 'Active' : 'Off'}</span>
                    </div>
                    <p class="small muted" style="margin-top:4px;">${o.discountPercent}% off · ${esc(o.subtitle)} (${esc(o.validFrom)} → ${esc(o.validTo)})</p>
                  </div>
                  <div class="row">
                    <button type="button" class="btn btn-outline btn-sm" data-toggle-offer="${esc(o.id)}">${o.isActive ? 'Turn Off' : 'Turn On'}</button>
                    <button type="button" class="btn btn-elevated btn-sm" data-edit-offer="${esc(o.id)}">Edit</button>
                    <button type="button" class="btn btn-danger-soft btn-sm" data-del-offer="${esc(o.id)}">Delete</button>
                  </div>
                </div>
              `).join('')}
            </div>
          ` : `<p class="small muted">No active banners yet. Add one when you run a seasonal offer.</p>`}
        </div>

        <div class="card stack">
          <div class="row-between">
            <h3>Service Menu (${state.services.length})</h3>
            <button type="button" class="btn btn-accent btn-sm" id="admin-add-service-btn">+ Add Service</button>
          </div>
          <div class="table-wrap">
            <table>
              <thead><tr><th>Active</th><th>Service</th><th>Category</th><th>Duration</th><th>Price</th><th>Actions</th></tr></thead>
              <tbody>
                ${state.services.map((svc) => `
                  <tr>
                    <td><input type="checkbox" data-toggle-svc="${esc(svc.id)}" ${svc.isActive ? 'checked' : ''} aria-label="Toggle ${esc(svc.name)}" /></td>
                    <td><strong>${esc(svc.name)}</strong> ${svc.isPopular ? '<span class="pill pill-amber">Popular</span>' : ''}</td>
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
    const ov = s.i18nOverrides || {};
    return `
      <div class="booking-layout">
        <div class="stack">
          <form id="admin-shop-form" class="card stack">
            <h3>Shop, Location, Contact &amp; UPI</h3>
            <div class="field"><label>Shop Name</label><input class="input" name="shopName" value="${esc(s.shopName)}" required /></div>
            <div class="grid-2">
              <div class="field"><label>Owner Name</label><input class="input" name="ownerName" value="${esc(s.ownerName)}" required /></div>
              <div class="field"><label>Owner Mobile</label><input class="input mono" name="ownerMobile" value="${esc(s.ownerMobile)}" required /></div>
            </div>
            <div class="grid-2">
              <div class="field"><label>WhatsApp / Admin Alert Mobile</label><input class="input mono" name="whatsappNumber" value="${esc(s.whatsappNumber || s.adminAlertMobile || '9890717399')}" required /></div>
              <div class="field"><label>Contact Email</label><input class="input" name="contactEmail" value="${esc(s.contactEmail || '')}" /></div>
            </div>
            <div class="field"><label>Shop Location / Address</label><input class="input" name="address" value="${esc(s.address)}" required /></div>
            <div class="grid-2">
              <div class="field"><label>UPI ID</label><input class="input mono" name="upiId" value="${esc(s.upiId)}" required /></div>
              <div class="field"><label>Slot Interval (min)</label><input class="input mono" name="slotIntervalMinutes" type="number" min="15" max="60" value="${s.slotIntervalMinutes}" required /></div>
            </div>
            <button type="submit" class="btn btn-accent">Save Shop Settings</button>
          </form>

          <form id="admin-i18n-form" class="card stack">
            <h3>App Text Editor (English / Marathi / Hindi)</h3>
            <p class="small muted">Customize key app labels across all 3 languages without editing code.</p>
            <div class="grid-2">
              <div class="field"><label>App Name (EN)</label><input class="input" name="en_app_name" value="${esc(ov.en?.app_name || '')}" /></div>
              <div class="field"><label>अ‍ॅप नाव (MR)</label><input class="input" name="mr_app_name" value="${esc(ov.mr?.app_name || '')}" /></div>
            </div>
            <div class="field"><label>ऐप नाम (HI)</label><input class="input" name="hi_app_name" value="${esc(ov.hi?.app_name || '')}" /></div>
            <div class="field"><label>Hero Tagline (EN)</label><input class="input" name="en_eyebrow_hero" value="${esc(ov.en?.eyebrow_hero || '')}" /></div>
            <div class="field"><label>टॅगलाइन (MR)</label><input class="input" name="mr_eyebrow_hero" value="${esc(ov.mr?.eyebrow_hero || '')}" /></div>
            <div class="field"><label>टैगलाइन (HI)</label><input class="input" name="hi_eyebrow_hero" value="${esc(ov.hi?.eyebrow_hero || '')}" /></div>
            <button type="submit" class="btn btn-outline">Save Language Text Overrides</button>
          </form>
        </div>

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
              <div class="field"><label>Reason</label><input class="input" name="reason" required /></div>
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
              <thead><tr><th>Name</th><th>Mobile</th><th>Status</th><th>Role</th><th>Action</th></tr></thead>
              <tbody>
                ${state.adminCustomers.map((u) => `
                  <tr>
                    <td><strong>${esc(u.fullName)}</strong>${u.email ? `<div class="small muted">${esc(u.email)}</div>` : ''}</td>
                    <td class="mono">${esc(u.mobile)}</td>
                    <td>
                      ${u.phoneVerified ? `<span class="pill pill-emerald">${esc(t('verified_badge'))}</span>` : `<span class="pill pill-amber">Unverified</span>`}
                      ${u.isBlocked ? `<span class="pill pill-danger">${esc(t('blocked_badge'))}</span>` : ''}
                    </td>
                    <td><span class="pill ${u.role === 'admin' ? 'pill-amber' : 'pill-neutral'}">${esc(u.role)}</span></td>
                    <td>
                      ${u.role !== 'admin' ? `
                        <button type="button" class="btn ${u.isBlocked ? 'btn-emerald' : 'btn-danger-soft'} btn-sm" data-toggle-block="${esc(u.id)}" data-blocked="${u.isBlocked ? '1' : '0'}">
                          ${esc(u.isBlocked ? t('unblock_user') : t('block_user'))}
                        </button>
                      ` : '—'}
                    </td>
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

  function renderAdminAuditLogs() {
    return `
      <div class="card stack">
        <h3>${esc(t('audit_logs'))} (${state.adminAuditLogs.length})</h3>
        ${state.adminAuditLogs.length ? `
          <div class="stack">
            ${state.adminAuditLogs.map((log) => `
              <div class="mini-box">
                <div class="row-between">
                  <strong>${esc(log.action)} · ${esc(log.targetTable)}</strong>
                  <span class="mono small muted">${esc((log.createdAt || '').slice(0, 19).replace('T', ' '))}</span>
                </div>
                <div class="small muted" style="margin-top:4px;">
                  ${esc(log.adminName)}${log.targetId ? ` · #${esc(log.targetId)}` : ''}${log.detailsSummary ? ` · ${esc(log.detailsSummary)}` : ''}
                </div>
              </div>
            `).join('')}
          </div>
        ` : `<p class="small muted">No admin audit logs recorded yet.</p>`}
      </div>
    `;
  }

  // ---- PIN App Lock Overlay (30s timed lockout after 5 wrong tries) ----
  function renderPinLockOverlay() {
    const el = document.getElementById('pin-lock-overlay');
    if (!el) return;
    if (!state.isPinLocked || !D.pinManager.hasPin()) {
      clearInterval(pinLockTimer);
      pinLockTimer = null;
      el.classList.add('hidden');
      el.innerHTML = '';
      return;
    }
    const lockSecs = D.pinManager.remainingLockSeconds();
    const rem = D.pinManager.remainingAttempts();
    if (lockSecs > 0 && !pinLockTimer) {
      pinLockTimer = setInterval(() => {
        if (D.pinManager.remainingLockSeconds() <= 0) {
          clearInterval(pinLockTimer);
          pinLockTimer = null;
          state.pinError = null;
        }
        renderPinLockOverlay();
      }, 1000);
    }
    el.classList.remove('hidden');
    el.innerHTML = `
      <div class="pin-card">
        <div class="monogram-badge lg" style="margin-bottom:0;">AS</div>
        <h3>${esc(t('enter_pin_title'))}</h3>
        <p class="small muted">${esc(t('enter_pin_sub'))}</p>
        <p class="mono small muted">${esc(lockSecs > 0 ? t('pin_locked_wait', lockSecs) : t('pin_remaining_attempts', rem))}</p>
        ${inlineErrorHtml(state.pinError)}
        <form id="pin-unlock-form" class="stack" style="text-align:left;" autocomplete="off">
          <div class="field">
            <label for="pin-unlock-input">${esc(t('pin_label'))}</label>
            <input id="pin-unlock-input" type="password" inputmode="numeric" maxlength="6" class="input mono" autocomplete="off" ${lockSecs > 0 ? 'disabled' : 'required autofocus'} />
          </div>
          <button type="submit" class="btn btn-accent btn-block" ${lockSecs > 0 ? 'disabled' : ''}>${esc(t('enter_pin_title'))}</button>
        </form>
        <button type="button" class="text-link" id="forgot-pin-btn">${esc(t('forgot_pin'))}</button>
      </div>
    `;
    const form = document.getElementById('pin-unlock-form');
    if (form) {
      form.addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const pin = document.getElementById('pin-unlock-input').value;
        const res = await D.pinManager.verifyPin(pin);
        if (res.ok) {
          clearInterval(pinLockTimer);
          pinLockTimer = null;
          state.isPinLocked = false;
          state.pinError = null;
          renderPinLockOverlay();
        } else if (res.lockedOut) {
          state.pinError = t('err_pin_locked_relogin', res.lockSeconds || 30);
          renderPinLockOverlay();
        } else {
          state.pinError = t('err_wrong_pin_attempts', res.remaining);
          renderPinLockOverlay();
        }
      });
    }
    const forgotBtn = document.getElementById('forgot-pin-btn');
    if (forgotBtn) {
      forgotBtn.addEventListener('click', async () => {
        clearInterval(pinLockTimer);
        pinLockTimer = null;
        D.pinManager.clearPin();
        await D.authRepo.signOut();
        state.user = null;
        state.isPinLocked = false;
        state.pinError = null;
        state.authError = t('forgot_pin_relogin');
        renderPinLockOverlay();
        navigate('auth');
      });
    }
  }

  // ---- Modals ----
  function showInstallModal() {
    openModal(`
      <h3>Install ${esc(t('app_name'))}</h3>
      <p class="small muted">Add to home screen for instant booking &amp; alerts.</p>
      <div class="mini-box stack-sm small">
        <strong>Android (Chrome):</strong>
        <span>Tap menu (⋮) → "Add to Home screen" or "Install app".</span>
      </div>
      <div class="mini-box stack-sm small">
        <strong>iPhone / iPad (Safari):</strong>
        <span>Tap Share (□↑) → "Add to Home Screen".</span>
      </div>
      <div class="row" style="justify-content:flex-end;">
        ${deferredInstallPrompt ? `<button type="button" class="btn btn-accent btn-sm" id="pwa-prompt-btn">Install Now</button>` : ''}
        <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('close'))}</button>
      </div>
    `);
  }

  function showUpiModal() {
    const s = state.shopSettings;
    openModal(`
      <h3>${esc(t('pay_by_upi'))}</h3>
      <div class="qr-frame">
        <img src="assets/gpay_qr_code.png" alt="Atul Salon Google Pay QR Code" />
        <span>UPI ID: ${esc(s.upiId)}</span>
      </div>
      <div class="row" style="justify-content:flex-end;">
        <button type="button" class="btn btn-accent btn-sm" id="modal-copy-upi">${esc(t('copy_upi_id'))}</button>
        <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('close'))}</button>
      </div>
    `);
  }

  async function compressImageFileToWebpDataUrl(file) {
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onload = () => {
        const img = new Image();
        img.onload = () => {
          const maxDim = 420;
          const scale = Math.min(1, maxDim / Math.max(img.width, img.height));
          const w = Math.max(1, Math.round(img.width * scale));
          const h = Math.max(1, Math.round(img.height * scale));
          const canvas = document.createElement('canvas');
          canvas.width = w;
          canvas.height = h;
          const ctx = canvas.getContext('2d');
          ctx.drawImage(img, 0, 0, w, h);
          resolve(canvas.toDataURL('image/webp', 0.78));
        };
        img.onerror = () => reject(new Error('Invalid image file.'));
        img.src = reader.result;
      };
      reader.onerror = () => reject(new Error('Unable to read selected file.'));
      reader.readAsDataURL(file);
    });
  }

  // ---- Master Render & Bindings ----
  function render() {
    applyTheme();
    updateOfflineBanner();
    renderTopAndBottomNav();
    const root = document.getElementById('screen-root');
    if (state.isBooting) {
      root.innerHTML = renderLoadingSkeletons();
      return;
    }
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
    renderPinLockOverlay();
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

    const draftName = document.getElementById('draft-fullname');
    if (draftName) draftName.addEventListener('input', (e) => { state.settingsDraft.fullName = e.target.value; state.settingsSaved = false; });

    const draftMobile = document.getElementById('draft-mobile');
    if (draftMobile) draftMobile.addEventListener('input', (e) => { state.settingsDraft.mobile = e.target.value; state.settingsSaved = false; });

    const draftNotif = document.getElementById('draft-notif-toggle');
    if (draftNotif) draftNotif.addEventListener('change', (e) => { state.settingsDraft.notificationsEnabled = e.target.checked; state.settingsSaved = false; });

    const advisorFileIn = document.getElementById('advisor-file-input');
    if (advisorFileIn) {
      advisorFileIn.addEventListener('change', async (ev) => {
        const f = ev.target.files && ev.target.files[0];
        if (!f) return;
        stopAdvisorCamera();
        state.advisorWorkspaceOpen = true;
        state.advisorAnalyzing = true;
        state.advisorStage = 'preparing';
        state.advisorError = null;
        render();
        try {
          if (F && F.optimizeAdvisorImage) {
            const opt = await F.optimizeAdvisorImage(f);
            state.advisorOptimizedInput = opt;
            state.advisorSelfieDataUrl = opt.tryOnDataUrl;
          } else {
            state.advisorSelfieDataUrl = await compressImageFileToWebpDataUrl(f);
            state.advisorOptimizedInput = null;
          }
          state.advisorResult = null;
          state.advisorMetrics = null;
        } catch (err) {
          state.advisorError = err.message || 'Unable to load image.';
        } finally {
          state.advisorAnalyzing = false;
          state.advisorStage = null;
          render();
        }
      });
    }

    const advisorConsentCheck = document.getElementById('advisor-consent-check');
    if (advisorConsentCheck) {
      advisorConsentCheck.addEventListener('change', (ev) => {
        state.advisorConsent = ev.target.checked;
        if (state.advisorConsent) state.advisorError = null;
      });
    }

    const emailUpdateForm = document.getElementById('email-update-form');
    if (emailUpdateForm) {
      emailUpdateForm.addEventListener('submit', async (ev) => {
        ev.preventDefault();
        state.settingsError = null;
        state.emailPendingConfirmation = null;
        const fd = new FormData(emailUpdateForm);
        const newEmail = String(fd.get('newEmail') || '').trim().toLowerCase();
        if (!D.validators.isValidEmail(newEmail)) {
          state.settingsError = t('err_invalid_email');
          render();
          return;
        }
        if (state.user && (state.user.email || '').toLowerCase() === newEmail) {
          state.settingsError = t('email_same_error');
          render();
          return;
        }
        state.isSubmitting = true;
        render();
        try {
          const res = await D.authRepo.updateEmail(state.user.id, newEmail);
          if (res && res.profile) state.user = res.profile;
          if (res && res.confirmationPending) {
            state.emailPendingConfirmation = res.pendingEmail || newEmail;
          } else {
            showToast(t('email_updated_toast'));
          }
        } catch (err) {
          state.settingsError = err.message || 'Unable to update email.';
        } finally {
          state.isSubmitting = false;
          render();
        }
      });
    }

    // Customer & Admin Login / Signup / Forgot / Recovery Password form
    const authForm = document.getElementById('auth-form');
    if (authForm) {
      authForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        state.authError = null;
        state.authSuccess = null;
        const mode = state.page === 'admin' ? 'admin' : state.authMode;
        state.isSubmitting = true;
        try {
          if (mode === 'admin') {
            const username = (document.getElementById('auth-admin-user')?.value || '').trim();
            const pass = document.getElementById('auth-pass').value;
            if (!username) {
              throw new Error(t('err_admin_username'));
            }
            if (!D.validators.isValidAdminPassword(pass)) {
              throw new Error(t('err_admin_password'));
            }
            const user = await D.authRepo.signIn(username, pass, true);
            if (user.role !== 'admin') {
              await D.authRepo.signOut();
              throw new Error('Admin privileges required.');
            }
            state.user = user;
            state.lastAdminActivityAt = Date.now();
            syncSettingsDraftFromState();
            await refreshData();
            showToast(t('admin_panel'));
            state.isSubmitting = false;
            navigate('admin');
            return;
          } else if (mode === 'login') {
            const mobile = (document.getElementById('auth-mobile')?.value || '').trim();
            const pass = document.getElementById('auth-pass').value;
            if (!D.validators.isValidMobile(mobile)) throw new Error(t('err_invalid_mobile'));
            if (!D.validators.isValidPassword(pass)) throw new Error(t('err_invalid_password'));
            state.user = await D.authRepo.signIn(mobile, pass);
            syncSettingsDraftFromState();
            await refreshData();
            showToast(`${state.user.firstName}`);
            state.isSubmitting = false;
            navigate(state.user.role === 'admin' ? 'admin' : 'home');
            return;
          } else if (mode === 'signup') {
            const name = document.getElementById('auth-name').value;
            const mobile = document.getElementById('auth-mobile').value;
            const email = (document.getElementById('auth-email')?.value || '').trim();
            const pass = document.getElementById('auth-pass').value;
            if (!D.validators.isValidName(name)) throw new Error(t('err_invalid_name'));
            if (!D.validators.isValidMobile(mobile)) throw new Error(t('err_invalid_mobile'));
            if (!D.validators.isValidEmail(email)) throw new Error(t('err_invalid_email'));
            if (!D.validators.isValidPassword(pass)) throw new Error(t('err_invalid_password'));
            state.user = await D.authRepo.signUp({
              fullName: name,
              mobile,
              email,
              password: pass
            });
            syncSettingsDraftFromState();
            await refreshData();
            showToast(state.shopSettings.shopName);
            state.isSubmitting = false;
            navigate('home');
            return;
          } else if (mode === 'forgot') {
            const email = (document.getElementById('auth-email')?.value || '').trim();
            if (!D.validators.isValidEmail(email)) throw new Error(t('err_invalid_email'));
            const redirectTo = window.location.origin + window.location.pathname;
            await D.authRepo.sendPasswordReset(email, redirectTo);
            state.recoveryError = null;
            state.authSuccess = t('reset_link_sent');
          } else if (mode === 'reset') {
            if (!state.recoveryAccessToken || state.recoveryError) {
              throw new Error(t('reset_link_invalid_body'));
            }
            const pass = document.getElementById('auth-pass')?.value || '';
            const confirmPass = document.getElementById('auth-pass-confirm')?.value || '';
            if (!D.validators.isValidPassword(pass)) throw new Error(t('err_invalid_password'));
            if (pass !== confirmPass) throw new Error(t('err_passwords_mismatch'));
            await D.authRepo.updatePasswordWithToken(state.recoveryAccessToken, pass);
            state.recoveryAccessToken = null;
            state.recoveryError = null;
            if (window.history && window.history.replaceState) {
              window.history.replaceState(null, '', window.location.pathname);
            }
            state.authMode = 'login';
            state.authSuccess = t('password_updated_exact');
          }
        } catch (err) {
          state.authError = err.message || 'Authentication failed.';
        } finally {
          state.isSubmitting = false;
          render();
        }
      });
    }

    const shopForm = document.getElementById('admin-shop-form');
    if (shopForm) {
      shopForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        state.adminError = null;
        const fd = new FormData(shopForm);
        const alertMobile = fd.get('whatsappNumber').trim();
        try {
          await D.settingsRepo.saveShopSettings({
            ...state.shopSettings,
            shopName: fd.get('shopName').trim(),
            ownerName: fd.get('ownerName').trim(),
            ownerMobile: fd.get('ownerMobile').trim(),
            whatsappNumber: alertMobile,
            adminAlertMobile: alertMobile,
            contactEmail: fd.get('contactEmail').trim(),
            address: fd.get('address').trim(),
            upiId: fd.get('upiId').trim(),
            slotIntervalMinutes: Number(fd.get('slotIntervalMinutes')) || 30
          });
          await refreshData();
          showToast('Shop settings saved.');
          render();
        } catch (err) {
          state.adminError = err.message;
          render();
        }
      });
    }

    const i18nForm = document.getElementById('admin-i18n-form');
    if (i18nForm) {
      i18nForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        state.adminError = null;
        const fd = new FormData(i18nForm);
        const nextOverrides = JSON.parse(JSON.stringify(state.shopSettings.i18nOverrides || {}));
        ['en', 'mr', 'hi'].forEach((lang) => {
          nextOverrides[lang] = nextOverrides[lang] || {};
          ['app_name', 'eyebrow_hero'].forEach((k) => {
            const v = String(fd.get(`${lang}_${k}`) || '').trim();
            if (v) nextOverrides[lang][k] = v;
            else delete nextOverrides[lang][k];
          });
        });
        try {
          await D.settingsRepo.saveShopSettings({
            ...state.shopSettings,
            i18nOverrides: nextOverrides
          });
          await refreshData();
          showToast('Language text saved.');
          render();
        } catch (err) {
          state.adminError = err.message;
          render();
        }
      });
    }

    const blockForm = document.getElementById('admin-block-form');
    if (blockForm) {
      blockForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        state.adminError = null;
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
          state.adminError = err.message;
          render();
        }
      });
    }
  }

  // ---- Activity tracking for 15-min Admin inactivity logout ----
  function touchActivity() {
    if (state.user && state.user.role === 'admin') {
      state.lastAdminActivityAt = Date.now();
    }
  }
  ['pointerdown', 'keydown', 'scroll'].forEach((evt) => {
    window.addEventListener(evt, touchActivity, { passive: true });
  });

  setInterval(async () => {
    if (state.user && state.user.role === 'admin') {
      if (Date.now() - state.lastAdminActivityAt >= ADMIN_IDLE_MS) {
        await D.authRepo.signOut();
        state.user = null;
        await refreshData();
        state.authMode = 'admin';
        state.authError = t('admin_inactivity_logout');
        state.page = 'auth';
        render();
      }
    }
  }, 15000);

  // Global Click Delegation
  document.addEventListener('click', async (e) => {
    const target = e.target;

    const navEl = target.closest('[data-nav]');
    if (navEl) { navigate(navEl.dataset.nav); return; }

    if (target.closest('[data-close-modal]') || target.id === 'modal-backdrop') { closeModal(); return; }

    if (target.closest('#footer-install-btn') || target.closest('#profile-install-btn')) { showInstallModal(); return; }
    if (target.closest('#pwa-prompt-btn') && deferredInstallPrompt) {
      deferredInstallPrompt.prompt();
      deferredInstallPrompt = null;
      closeModal();
      return;
    }

    if (target.closest('[data-open-map]')) { window.open(mapUrl(), '_blank', 'noopener'); return; }
    if (target.closest('#contact-copy-upi') || target.closest('#copy-upi-btn') || target.closest('#modal-copy-upi')) {
      copyText(state.shopSettings.upiId, 'UPI ID');
      return;
    }
    if (target.closest('#profile-upi-btn')) { showUpiModal(); return; }

    const catEl = target.closest('[data-cat]');
    if (catEl) { state.selectedCategory = catEl.dataset.cat; render(); return; }

    if (target.closest('#reset-filter-btn')) { state.selectedCategory = 'All'; state.searchQuery = ''; render(); return; }
    if (target.closest('#toggle-full-menu-btn')) { state.showFullMenu = !state.showFullMenu; render(); return; }

    const claimEl = target.closest('[data-claim-offer]');
    if (claimEl) {
      navigate('book', { serviceId: claimEl.dataset.offerService || state.selectedServiceId, offerId: claimEl.dataset.claimOffer });
      return;
    }

    const svcCard = target.closest('[data-book-service]');
    if (svcCard) { navigate('book', { serviceId: svcCard.dataset.bookService, slotTime: null }); return; }

    const dateEl = target.closest('[data-date]');
    if (dateEl) { state.selectedDate = dateEl.dataset.date; state.selectedSlotTime = null; render(); return; }

    const slotEl = target.closest('[data-slot]');
    if (slotEl && !slotEl.disabled) { state.selectedSlotTime = slotEl.dataset.slot; state.bookingError = null; render(); return; }

    const payEl = target.closest('[data-pay]');
    if (payEl) { state.paymentMethod = payEl.dataset.pay; render(); return; }

    if (target.closest('#toggle-offer-btn')) { state.applyOffer = !state.applyOffer; render(); return; }

    const togglePassBtn = target.closest('[data-toggle-pass]');
    if (togglePassBtn) {
      const inputEl = document.getElementById(togglePassBtn.dataset.togglePass);
      if (inputEl) {
        const show = inputEl.type === 'password';
        inputEl.type = show ? 'text' : 'password';
        togglePassBtn.setAttribute('aria-label', show ? t('hide_password') : t('show_password'));
      }
      return;
    }

    if (target.closest('#clear-hairstyle-btn')) {
      state.selectedHairstyle = null;
      state.hairstyleNotes = '';
      render();
      return;
    }

    // Atul Advisor Camera / Gallery / Analyze / Cancel / Save / Book
    if (target.closest('[data-open-advisor]')) {
      state.page = 'home';
      state.advisorWorkspaceOpen = true;
      state.advisorError = null;
      render();
      requestAnimationFrame(() => {
        const el = document.getElementById('atul-advisor-section');
        if (el && el.scrollIntoView) el.scrollIntoView({ behavior: 'smooth', block: 'start' });
      });
      return;
    }

    if (target.closest('#advisor-start-btn')) {
      state.advisorWorkspaceOpen = true;
      state.advisorError = null;
      render();
      return;
    }

    if (target.closest('#advisor-camera-btn')) {
      state.advisorWorkspaceOpen = true;
      state.advisorError = null;
      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        state.advisorError = t('camera_permission_denied');
        render();
        return;
      }
      try {
        stopAdvisorCamera();
        activeCameraStream = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'user' } });
        state.advisorCameraActive = true;
        render();
        const vid = document.getElementById('advisor-video');
        if (vid) vid.srcObject = activeCameraStream;
      } catch {
        state.advisorError = t('camera_permission_denied');
        render();
      }
      return;
    }

    if (target.closest('#advisor-stop-camera-btn')) {
      stopAdvisorCamera();
      render();
      return;
    }

    if (target.closest('#advisor-capture-btn')) {
      const vid = document.getElementById('advisor-video');
      if (vid && vid.videoWidth && vid.videoHeight) {
        const canvas = document.createElement('canvas');
        canvas.width = Math.min(768, vid.videoWidth);
        canvas.height = Math.round((vid.videoHeight / vid.videoWidth) * canvas.width);
        canvas.getContext('2d').drawImage(vid, 0, 0, canvas.width, canvas.height);
        if (F && F.optimizeAdvisorImage) {
          const opt = await F.optimizeAdvisorImage(canvas);
          state.advisorOptimizedInput = opt;
          state.advisorSelfieDataUrl = opt.tryOnDataUrl;
        } else {
          state.advisorSelfieDataUrl = canvas.toDataURL('image/webp', 0.82);
          state.advisorOptimizedInput = null;
        }
        state.advisorResult = null;
        state.advisorMetrics = null;
      }
      stopAdvisorCamera();
      render();
      return;
    }

    if (target.closest('#advisor-remove-photo')) {
      if (state.advisorAbortController) {
        state.advisorAbortController.abort();
        state.advisorAbortController = null;
      }
      stopAdvisorCamera();
      state.advisorSelfieDataUrl = null;
      state.advisorOptimizedInput = null;
      state.advisorAnalyzing = false;
      state.advisorStage = null;
      state.advisorResult = null;
      state.advisorMetrics = null;
      state.advisorError = null;
      render();
      return;
    }

    if (target.closest('#advisor-cancel-btn')) {
      if (state.advisorAbortController) {
        state.advisorAbortController.abort();
        state.advisorAbortController = null;
      }
      state.advisorAnalyzing = false;
      state.advisorStage = null;
      render();
      return;
    }

    if (target.closest('#advisor-analyze-btn') || target.closest('#advisor-retry-btn')) {
      if (!state.advisorConsent) {
        state.advisorError = t('privacy_consent_required');
        render();
        return;
      }
      if (!F || !state.advisorSelfieDataUrl || state.advisorAnalyzing) return;
      const controller = typeof AbortController !== 'undefined' ? new AbortController() : null;
      state.advisorAbortController = controller;
      state.advisorAnalyzing = true;
      state.advisorStage = 'preparing';
      state.advisorError = null;
      render();
      try {
        const inputPayload = state.advisorOptimizedInput || state.advisorSelfieDataUrl;
        const res = await F.analyzeSelfieWithGemini(inputPayload, state.services, {
          lang: activeLang(),
          signal: controller ? controller.signal : undefined,
          onStage: (st) => {
            state.advisorStage = st;
            render();
          }
        });
        if (!res.configured) {
          state.advisorError = t('ai_config_web_notice');
        } else {
          state.advisorResult = res.analysis;
          state.advisorMetrics = res.metrics || null;
        }
      } catch (err) {
        if (err && err.name === 'AbortError') {
          state.advisorError = null;
        } else {
          state.advisorError = (err && err.message) || 'Atul Advisor could not analyze your selfie right now. Please tap Retry.';
        }
      } finally {
        state.advisorAbortController = null;
        state.advisorAnalyzing = false;
        state.advisorStage = null;
        render();
      }
      return;
    }

    const saveStyleBtn = target.closest('[data-save-style]');
    if (saveStyleBtn && D.styleRepo) {
      try {
        await D.styleRepo.saveFavorite({
          userId: state.user.id,
          styleName: saveStyleBtn.dataset.saveStyle,
          faceShape: saveStyleBtn.dataset.styleShape || '',
          notes: saveStyleBtn.dataset.styleNote || ''
        });
        await refreshData();
        showToast(t('saved_label'));
        render();
      } catch (err) { showToast(err.message); }
      return;
    }

    const delStyleBtn = target.closest('[data-del-style]');
    if (delStyleBtn && D.styleRepo) {
      try {
        await D.styleRepo.deleteFavorite(delStyleBtn.dataset.delStyle);
        await refreshData();
        render();
      } catch {}
      return;
    }

    const bookStyleBtn = target.closest('[data-book-style]');
    if (bookStyleBtn) {
      state.selectedHairstyle = bookStyleBtn.dataset.bookStyle;
      state.hairstyleNotes = bookStyleBtn.dataset.styleNote || '';
      navigate('book', { serviceId: bookStyleBtn.dataset.styleSvc || state.selectedServiceId });
      return;
    }

    // Translated Downloads & Digital Receipt modal
    if (target.closest('#download-catalog-btn') && F) {
      F.downloadTranslatedCatalog(state.services, state.shopSettings, activeLang(), t, I18N, D);
      showToast(t('download_catalog_btn'));
      return;
    }
    if (target.closest('#download-bookings-btn') && F) {
      F.downloadTranslatedBookings(state.bookings, state.user, state.shopSettings, activeLang(), t, D, statLabel);
      showToast(t('download_bookings_btn'));
      return;
    }

    const receiptBtn = target.closest('[data-receipt-id]');
    if (receiptBtn && F) {
      const b = state.bookings.find((x) => x.id === receiptBtn.dataset.receiptId);
      if (b) {
        const model = F.buildReceiptModel(b, state.user, state.shopSettings);
        const sheetHtml = F.renderReceiptSheetHtml(model, t, D, statLabel);
        openModal(`
          ${sheetHtml}
          <div class="row no-print" style="justify-content:flex-end; flex-wrap:wrap;">
            <button type="button" class="btn btn-outline btn-sm" id="rcp-download-btn">${esc(t('download_receipt'))}</button>
            <button type="button" class="btn btn-outline btn-sm" id="rcp-share-btn">${esc(t('share_receipt'))}</button>
            <button type="button" class="btn btn-accent btn-sm" id="rcp-print-btn">${esc(t('print_receipt'))}</button>
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('close'))}</button>
          </div>
        `);
        document.getElementById('rcp-download-btn')?.addEventListener('click', () => F.downloadReceiptHtml(model, t, D, statLabel));
        document.getElementById('rcp-print-btn')?.addEventListener('click', () => window.print());
        document.getElementById('rcp-share-btn')?.addEventListener('click', async () => {
          const summary = F.receiptShareSummary(model, t, D, statLabel);
          if (navigator.share) {
            try { await navigator.share({ title: model.receiptNo, text: summary }); return; } catch {}
          }
          copyText(summary, model.receiptNo);
        });
      }
      return;
    }

    const reviewBtn = target.closest('[data-review-booking]');
    if (reviewBtn && D.reviewRepo) {
      const b = state.bookings.find((x) => x.id === reviewBtn.dataset.reviewBooking);
      if (b) {
        let selectedRating = 5;
        let selectedStylistRating = 5;
        openModal(`
          <h3>${esc(t('write_review'))}</h3>
          <p class="small muted">${esc(b.serviceName)} · #${esc(b.bookingCode)}</p>
          <div id="modal-error" class="inline-error hidden"></div>
          <form id="review-submit-form" class="stack">
            <div class="field">
              <label>${esc(t('overall_rating_label'))}</label>
              <div class="star-row" id="rev-overall-stars">
                ${[1, 2, 3, 4, 5].map((n) => `<button type="button" class="star-btn active" data-star="${n}">★</button>`).join('')}
              </div>
            </div>
            <div class="field">
              <label>${esc(t('stylist_rating_label'))}</label>
              <div class="star-row" id="rev-stylist-stars">
                ${[1, 2, 3, 4, 5].map((n) => `<button type="button" class="star-btn active" data-sstar="${n}">★</button>`).join('')}
              </div>
            </div>
            <div class="field"><label>${esc(t('service_experience_label'))}</label><input class="input" name="experience" maxlength="120" /></div>
            <div class="field"><label>${esc(t('review_comment_label'))}</label><textarea class="input" name="comment" rows="3" required></textarea></div>
            <div class="field"><label>${esc(t('suggestions_label'))}</label><input class="input" name="suggestions" maxlength="200" /></div>
            <div class="row" style="justify-content:flex-end;">
              <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
              <button type="submit" class="btn btn-accent btn-sm">${esc(t('submit_review_btn'))}</button>
            </div>
          </form>
        `);
        document.querySelectorAll('#rev-overall-stars [data-star]').forEach((btn) => {
          btn.addEventListener('click', () => {
            selectedRating = Number(btn.dataset.star);
            document.querySelectorAll('#rev-overall-stars [data-star]').forEach((bEl) => {
              bEl.classList.toggle('active', Number(bEl.dataset.star) <= selectedRating);
            });
          });
        });
        document.querySelectorAll('#rev-stylist-stars [data-sstar]').forEach((btn) => {
          btn.addEventListener('click', () => {
            selectedStylistRating = Number(btn.dataset.sstar);
            document.querySelectorAll('#rev-stylist-stars [data-sstar]').forEach((bEl) => {
              bEl.classList.toggle('active', Number(bEl.dataset.sstar) <= selectedStylistRating);
            });
          });
        });
        document.getElementById('review-submit-form').addEventListener('submit', async (ev) => {
          ev.preventDefault();
          const fd = new FormData(ev.target);
          try {
            await D.reviewRepo.submitReview({
              user: state.user,
              booking: b,
              rating: selectedRating,
              stylistRating: selectedStylistRating,
              serviceExperience: fd.get('experience'),
              comment: fd.get('comment'),
              suggestions: fd.get('suggestions')
            });
            closeModal();
            await refreshData();
            showToast(t('review_pending_notice'));
            render();
          } catch (err) { setModalError(err.message); }
        });
      }
      return;
    }

    if (target.closest('#confirm-booking-btn')) {
      if (state.isSubmitting) return;
      if (!state.user) { showToast(t('login_to_confirm')); navigate('auth'); return; }
      const svc = state.services.find((x) => x.id === state.selectedServiceId);
      if (!svc) { state.bookingError = 'Please select a valid service.'; render(); return; }
      if (!state.selectedDate || !state.selectedSlotTime) { state.bookingError = 'Please select an available date and time slot.'; render(); return; }
      if (state.paymentMethod === 'upi' && !D.validators.isValidUtr(state.utrRef)) {
        state.bookingError = t('err_invalid_utr');
        render();
        return;
      }
      const offer = state.offers.find((o) => o.isActive && (!o.serviceId || o.serviceId === svc.id) && state.selectedDate >= o.validFrom && state.selectedDate <= o.validTo) || null;
      state.isSubmitting = true;
      state.bookingError = null;
      render();
      try {
        await D.bookingRepo.createBooking({
          customer: state.user,
          serviceId: state.selectedServiceId,
          bookingDate: state.selectedDate,
          startTime: state.selectedSlotTime,
          paymentMethod: state.paymentMethod,
          utrReference: state.paymentMethod === 'upi' ? state.utrRef.trim() : null,
          customerNote: state.customerNote.trim(),
          offerId: (state.applyOffer && offer) ? offer.id : null,
          selectedHairstyle: state.selectedHairstyle,
          hairstyleNotes: state.hairstyleNotes
        });
        state.utrRef = '';
        state.customerNote = '';
        state.selectedSlotTime = null;
        state.selectedHairstyle = null;
        state.hairstyleNotes = '';
        await refreshData();
        showToast(state.paymentMethod === 'upi' ? t('pay_status_verification_pending') : 'Your booking was successful!');
        state.isSubmitting = false;
        navigate('bookings');
      } catch (err) {
        console.error('[AtulSalonBooking]', err);
        state.isSubmitting = false;
        const msg = String((err && err.message) || '');
        state.bookingError = /gen_random_bytes|42883|does not exist|PGRST/i.test(msg)
          ? 'Unable to complete your booking. Please try again.'
          : (msg || 'Unable to complete your booking. Please try again.');
        render();
      }
      return;
    }

    const btab = target.closest('[data-btab]');
    if (btab) { state.bookingsTab = btab.dataset.btab; render(); return; }

    const cancelEl = target.closest('[data-cancel-id]');
    if (cancelEl) {
      if (confirm(t('cancel') + '?')) {
        try {
          state.bookingsError = null;
          await D.bookingRepo.cancelBooking(state.user.id, cancelEl.dataset.cancelId);
          await refreshData();
          showToast(t('status_cancelled'));
          render();
        } catch (err) {
          state.bookingsError = err.message;
          render();
        }
      }
      return;
    }

    const reschedEl = target.closest('[data-resched-id]');
    if (reschedEl) {
      const id = reschedEl.dataset.reschedId;
      openModal(`
        <h3>${esc(t('reschedule'))}</h3>
        <div id="modal-error" class="inline-error hidden"></div>
        <form id="resched-form" class="stack">
          <div class="field"><label>${esc(t('select_date'))}</label><input class="input mono" name="date" type="date" value="${D.addDaysIso(D.todayIso(), 1)}" required /></div>
          <div class="field"><label>Time</label><input class="input mono" name="time" type="time" value="11:00" required /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
            <button type="submit" class="btn btn-accent btn-sm">${esc(t('reschedule'))}</button>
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
          showToast(t('status_pending'));
          render();
        } catch (err) { setModalError(err.message); }
      });
      return;
    }

    const notifEl = target.closest('[data-read-notif]');
    if (notifEl) {
      await D.notificationRepo.markRead(notifEl.dataset.readNotif);
      await refreshData();
      render();
      return;
    }
    if (target.closest('#mark-all-read-btn')) {
      await D.notificationRepo.markAllRead(state.user.id);
      await refreshData();
      render();
      return;
    }

    const authModeEl = target.closest('[data-auth-mode]');
    if (authModeEl) {
      state.authMode = authModeEl.dataset.authMode;
      state.authError = null;
      state.authSuccess = null;
      render();
      return;
    }

    // Settings Draft controls (preview instantly; Save persists, leaving restores previous)
    const draftLang = target.closest('[data-draft-lang]');
    if (draftLang) { state.settingsDraft.language = draftLang.dataset.draftLang; state.settingsSaved = false; render(); return; }

    const draftTheme = target.closest('[data-draft-theme]');
    if (draftTheme) { state.settingsDraft.themeMode = draftTheme.dataset.draftTheme; state.settingsSaved = false; render(); return; }

    const draftAccent = target.closest('[data-draft-accent]');
    if (draftAccent) { state.settingsDraft.accentHex = draftAccent.dataset.draftAccent; state.settingsSaved = false; render(); return; }

    // Explicit Save button in Settings
    if (target.closest('#save-settings-btn')) {
      state.settingsError = null;
      state.settingsSaved = false;
      state.isSubmitting = true;
      render();
      try {
        if (state.user) {
          if (!D.validators.isValidName(state.settingsDraft.fullName)) throw new Error(t('err_invalid_name'));
          if (!D.validators.isValidMobile(state.settingsDraft.mobile)) throw new Error(t('err_invalid_mobile'));
          state.user = await D.authRepo.updateProfile(
            state.user.id,
            state.settingsDraft.fullName,
            state.settingsDraft.mobile,
            state.settingsDraft.language
          );
        }
        state.prefs = {
          language: state.settingsDraft.language,
          themeMode: state.settingsDraft.themeMode,
          accentHex: state.settingsDraft.accentHex,
          notificationsEnabled: state.settingsDraft.notificationsEnabled
        };
        D.savePrefs(state.prefs);
        state.settingsSaved = true;
        showToast(t('saved_label'));
      } catch (err) {
        state.settingsError = err.message || 'Unable to save settings.';
      } finally {
        state.isSubmitting = false;
        render();
      }
      return;
    }

    // App Lock PIN modal (requires old PIN to change or remove)
    if (target.closest('#set-pin-btn')) {
      const hasExistingPin = D.pinManager.hasPin();
      openModal(`
        <h3>${esc(hasExistingPin ? t('change_pin') : t('set_pin'))}</h3>
        <div id="modal-error" class="inline-error hidden"></div>
        <form id="set-pin-form" class="stack" autocomplete="off">
          ${hasExistingPin ? `<div class="field"><label for="pin-old-in">${esc(t('old_pin_label'))}</label><input id="pin-old-in" class="input mono" type="password" inputmode="numeric" maxlength="6" required /></div>` : ''}
          <div class="field"><label for="pin-new-in">${esc(t('pin_label'))}</label><input id="pin-new-in" class="input mono" type="password" inputmode="numeric" maxlength="6" required /></div>
          <div class="field"><label for="pin-conf-in">${esc(t('pin_confirm_label'))}</label><input id="pin-conf-in" class="input mono" type="password" inputmode="numeric" maxlength="6" required /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
            <button type="submit" class="btn btn-accent btn-sm">${esc(t('save_settings'))}</button>
          </div>
        </form>
      `);
      document.getElementById('set-pin-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const oldPin = document.getElementById('pin-old-in')?.value?.trim() || '';
        const p1 = document.getElementById('pin-new-in').value.trim();
        const p2 = document.getElementById('pin-conf-in').value.trim();
        if (!D.validators.isValidPin(p1)) { setModalError(t('err_invalid_pin')); return; }
        if (p1 !== p2) { setModalError(t('err_pin_mismatch')); return; }
        try {
          if (hasExistingPin) {
            await D.pinManager.changePin(oldPin, p1);
          } else {
            await D.pinManager.setPin(p1);
          }
          closeModal();
          showToast(t('saved_label'));
          render();
        } catch (err) { setModalError(err.message); }
      });
      return;
    }

    if (target.closest('#remove-pin-btn')) {
      openModal(`
        <h3>${esc(t('remove_pin'))}</h3>
        <div id="modal-error" class="inline-error hidden"></div>
        <form id="remove-pin-form" class="stack" autocomplete="off">
          <div class="field"><label for="pin-rm-old-in">${esc(t('old_pin_label'))}</label><input id="pin-rm-old-in" class="input mono" type="password" inputmode="numeric" maxlength="6" required /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
            <button type="submit" class="btn btn-danger btn-sm">${esc(t('remove_pin'))}</button>
          </div>
        </form>
      `);
      document.getElementById('remove-pin-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const oldPin = document.getElementById('pin-rm-old-in').value.trim();
        const res = await D.pinManager.verifyPin(oldPin);
        if (!res.ok) {
          setModalError(res.lockedOut ? t('err_pin_locked_relogin', res.lockSeconds || 30) : t('err_wrong_pin_attempts', res.remaining));
          return;
        }
        D.pinManager.clearPin();
        closeModal();
        showToast(t('remove_pin'));
        render();
      });
      return;
    }

    if (target.closest('#signout-btn') || target.closest('#admin-logout-btn')) {
      await D.authRepo.signOut();
      state.user = null;
      syncSettingsDraftFromState();
      await refreshData();
      navigate('home');
      return;
    }

    if (target.closest('#delete-account-btn')) {
      openModal(`
        <h3>${esc(t('delete_account'))}</h3>
        <div id="modal-error" class="inline-error hidden"></div>
        <p class="small muted">${esc(t('delete_confirm_body'))}</p>
        <div class="row" style="justify-content:flex-end;">
          <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
          <button type="button" class="btn btn-danger btn-sm" id="confirm-delete-account">${esc(t('delete_account'))}</button>
        </div>
      `);
      return;
    }

    if (target.closest('#confirm-delete-account')) {
      try {
        await D.authRepo.deleteAccount(state.user.id);
        state.user = null;
        closeModal();
        syncSettingsDraftFromState();
        await refreshData();
        navigate('home');
      } catch (err) { setModalError(err.message); }
      return;
    }

    if (target.closest('#change-password-btn')) {
      openModal(`
        <h3>${esc(t('change_password'))}</h3>
        <div id="modal-error" class="inline-error hidden"></div>
        <form id="chg-pass-form" class="stack" autocomplete="off">
          ${passwordInputHtml({ id: 'chg-cur-pass', name: 'currentPass', label: t('current_password_label'), minLength: 1, autocomplete: 'current-password' })}
          ${passwordInputHtml({ id: 'chg-new-pass', name: 'newPass', label: t('new_password_label'), minLength: 8, autocomplete: 'new-password' })}
          ${passwordInputHtml({ id: 'chg-conf-pass', name: 'confirmPass', label: t('confirm_password_label'), minLength: 8, autocomplete: 'new-password' })}
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
            <button type="submit" class="btn btn-accent btn-sm">${esc(t('update_password_cta'))}</button>
          </div>
        </form>
      `);
      document.getElementById('chg-pass-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        const curPass = String(fd.get('currentPass') || '');
        const newPass = String(fd.get('newPass') || '');
        const confPass = String(fd.get('confirmPass') || '');
        if (!curPass) { setModalError(t('err_wrong_current_password')); return; }
        if (!D.validators.isValidPassword(newPass)) { setModalError(t('err_invalid_password')); return; }
        if (newPass !== confPass) { setModalError(t('err_passwords_mismatch')); return; }
        try {
          await D.authRepo.changePassword(state.user.id, curPass, newPass);
          closeModal();
          showToast(t('password_updated_exact'));
        } catch (err) { setModalError(err.message); }
      });
      return;
    }

    // ---- Admin Controls ----
    const admTab = target.closest('[data-admin-tab]');
    if (admTab) { state.adminTab = admTab.dataset.adminTab; render(); return; }

    const admFilter = target.closest('[data-admin-filter]');
    if (admFilter) { state.adminFilter = admFilter.dataset.adminFilter; render(); return; }

    const admRevFilter = target.closest('[data-adm-rev-filter]');
    if (admRevFilter) { state.adminReviewFilter = admRevFilter.dataset.admRevFilter; render(); return; }

    const admRevApprove = target.closest('[data-adm-rev-approve]');
    if (admRevApprove && D.reviewRepo) {
      try {
        await D.reviewRepo.moderateReview({ reviewId: admRevApprove.dataset.admRevApprove, approvalStatus: 'approved', isVisible: true });
        await refreshData();
        showToast(t('filter_approved'));
        render();
      } catch (err) { state.adminError = err.message; render(); }
      return;
    }

    const admRevReject = target.closest('[data-adm-rev-reject]');
    if (admRevReject && D.reviewRepo) {
      const rid = admRevReject.dataset.admRevReject;
      openModal(`
        <h3>${esc(t('reject_btn'))}</h3>
        <div id="modal-error" class="inline-error hidden"></div>
        <form id="rev-reject-form" class="stack">
          <div class="field"><label>${esc(t('moderation_note_label'))}</label><input class="input" name="note" maxlength="200" /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
            <button type="submit" class="btn btn-danger btn-sm">${esc(t('reject_btn'))}</button>
          </div>
        </form>
      `);
      document.getElementById('rev-reject-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        try {
          await D.reviewRepo.moderateReview({ reviewId: rid, approvalStatus: 'rejected', isVisible: false, moderationNote: fd.get('note') });
          closeModal();
          await refreshData();
          showToast(t('filter_rejected'));
          render();
        } catch (err) { setModalError(err.message); }
      });
      return;
    }

    const admRevVis = target.closest('[data-adm-rev-vis]');
    if (admRevVis && D.reviewRepo) {
      const curVisible = admRevVis.dataset.vis === '1';
      try {
        const rev = state.adminReviews.find((x) => x.id === admRevVis.dataset.admRevVis);
        await D.reviewRepo.moderateReview({
          reviewId: admRevVis.dataset.admRevVis,
          approvalStatus: (rev && rev.approvalStatus) || 'approved',
          isVisible: !curVisible
        });
        await refreshData();
        render();
      } catch (err) { state.adminError = err.message; render(); }
      return;
    }

    const admRevDel = target.closest('[data-adm-rev-del]');
    if (admRevDel && D.reviewRepo && confirm(t('delete_btn') + '?')) {
      try {
        await D.reviewRepo.deleteReview(admRevDel.dataset.admRevDel);
        await refreshData();
        render();
      } catch (err) { state.adminError = err.message; render(); }
      return;
    }

    const admStatus = target.closest('[data-adm-status]');
    if (admStatus) {
      try {
        state.adminError = null;
        await D.bookingRepo.adminUpdateBooking(admStatus.dataset.admId, admStatus.dataset.admStatus);
        await refreshData();
        showToast('Booking updated.');
        render();
      } catch (err) { state.adminError = err.message; render(); }
      return;
    }

    const admReject = target.closest('[data-adm-reject]');
    if (admReject) {
      const id = admReject.dataset.admReject;
      openModal(`
        <h3>Reject Booking</h3>
        <div id="modal-error" class="inline-error hidden"></div>
        <form id="reject-form" class="stack">
          <div class="field"><label>Reason (required)</label><input class="input" name="reason" required /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
            <button type="submit" class="btn btn-danger btn-sm">Reject</button>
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
        } catch (err) { setModalError(err.message); }
      });
      return;
    }

    const admResched = target.closest('[data-adm-resched]');
    if (admResched) {
      const id = admResched.dataset.admResched;
      openModal(`
        <h3>Reschedule Appointment</h3>
        <div id="modal-error" class="inline-error hidden"></div>
        <form id="adm-resched-form" class="stack">
          <div class="field"><label>New Date</label><input class="input mono" name="date" type="date" value="${D.todayIso()}" required /></div>
          <div class="field"><label>New Time</label><input class="input mono" name="time" type="time" value="15:00" required /></div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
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
        } catch (err) { setModalError(err.message); }
      });
      return;
    }

    const admPay = target.closest('[data-adm-pay]');
    if (admPay) {
      try {
        state.adminError = null;
        await D.bookingRepo.adminVerifyPayment(admPay.dataset.admId, admPay.dataset.admPay);
        await refreshData();
        showToast('Payment verified.');
        render();
      } catch (err) { state.adminError = err.message; render(); }
      return;
    }

    const toggleBlockBtn = target.closest('[data-toggle-block]');
    if (toggleBlockBtn) {
      const uid = toggleBlockBtn.dataset.toggleBlock;
      const currentlyBlocked = toggleBlockBtn.dataset.blocked === '1';
      if (currentlyBlocked) {
        try {
          state.adminError = null;
          await D.authRepo.toggleUserBlock(uid, false, null);
          await refreshData();
          showToast('Customer unblocked.');
          render();
        } catch (err) { state.adminError = err.message; render(); }
      } else {
        openModal(`
          <h3>Block Customer</h3>
          <div id="modal-error" class="inline-error hidden"></div>
          <form id="block-user-form" class="stack">
            <div class="field"><label>Reason (optional)</label><input class="input" name="reason" /></div>
            <div class="row" style="justify-content:flex-end;">
              <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
              <button type="submit" class="btn btn-danger btn-sm">${esc(t('block_user'))}</button>
            </div>
          </form>
        `);
        document.getElementById('block-user-form').addEventListener('submit', async (ev) => {
          ev.preventDefault();
          const fd = new FormData(ev.target);
          try {
            await D.authRepo.toggleUserBlock(uid, true, fd.get('reason'));
            closeModal();
            await refreshData();
            showToast('Customer blocked.');
            render();
          } catch (err) { setModalError(err.message); }
        });
      }
      return;
    }

    if (target.closest('#admin-walkin-btn')) {
      openModal(`
        <h3>Add Walk-In Booking</h3>
        <div id="modal-error" class="inline-error hidden"></div>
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
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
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
        } catch (err) { setModalError(err.message); }
      });
      return;
    }

    if (target.closest('#admin-add-service-btn') || target.closest('[data-edit-svc]')) {
      const editId = target.closest('[data-edit-svc]') ? target.closest('[data-edit-svc]').dataset.editSvc : null;
      const svc = editId ? state.services.find((x) => x.id === editId) : { name: '', category: D.SERVICE_CATEGORIES[0], description: '', durationMinutes: 30, priceInr: 150, imageKey: 'haircut', photoUrl: '', isPopular: false, isActive: true };
      openModal(`
        <h3>${editId ? 'Edit Service' : 'Add Service'}</h3>
        <div id="modal-error" class="inline-error hidden"></div>
        <form id="svc-form" class="stack">
          <div class="field"><label>Service Name</label><input class="input" name="name" value="${esc(svc.name)}" required /></div>
          <div class="grid-2">
            <div class="field">
              <label>Category</label>
              <select class="select" name="category">
                ${D.SERVICE_CATEGORIES.map((c) => `<option ${svc.category === c ? 'selected' : ''}>${esc(c)}</option>`).join('')}
              </select>
            </div>
            <div class="field"><label>Price (₹)</label><input class="input mono" name="priceInr" type="number" min="10" value="${svc.priceInr}" required /></div>
          </div>
          <div class="grid-2">
            <div class="field"><label>Duration (min)</label><input class="input mono" name="durationMinutes" type="number" min="10" value="${svc.durationMinutes}" required /></div>
            <div class="field"><label>Upload Photo (Compressed WebP)</label><input class="input" id="svc-file-in" type="file" accept="image/*" /></div>
          </div>
          <div class="field">
            <label>Preset Service Artwork</label>
            <input type="hidden" name="imageKey" id="svc-image-key-in" value="${esc(svc.imageKey || 'haircut')}" />
            <div class="preset-row">
              ${D.SERVICE_ARTWORK_PRESETS.map((p) => `
                <button type="button" class="preset-pill ${(svc.imageKey || 'haircut') === p.key ? 'active' : ''}" data-svc-preset="${esc(p.key)}">
                  <img src="${esc(p.src)}" alt="" />
                  <span>${esc(p.label)}</span>
                </button>
              `).join('')}
            </div>
          </div>
          <div class="field"><label>Custom Photo URL (Optional)</label><input class="input" id="svc-photo-url-in" name="photoUrl" value="${esc(svc.photoUrl || '')}" /></div>
          <div class="field"><label>Description</label><input class="input" name="description" value="${esc(svc.description)}" /></div>
          <div class="row">
            <label class="row small"><input type="checkbox" name="isPopular" ${svc.isPopular ? 'checked' : ''} /> Popular on Home</label>
            <label class="row small"><input type="checkbox" name="isActive" ${svc.isActive !== false ? 'checked' : ''} /> Service Active</label>
          </div>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
            <button type="submit" class="btn btn-accent btn-sm">Save Service</button>
          </div>
        </form>
      `);
      document.querySelectorAll('[data-svc-preset]').forEach((btn) => {
        btn.addEventListener('click', () => {
          document.querySelectorAll('[data-svc-preset]').forEach((b) => b.classList.remove('active'));
          btn.classList.add('active');
          document.getElementById('svc-image-key-in').value = btn.dataset.svcPreset;
          document.getElementById('svc-photo-url-in').value = '';
        });
      });
      const fileIn = document.getElementById('svc-file-in');
      if (fileIn) {
        fileIn.addEventListener('change', async (ev) => {
          const f = ev.target.files && ev.target.files[0];
          if (!f) return;
          try {
            const compressed = await compressImageFileToWebpDataUrl(f);
            document.getElementById('svc-photo-url-in').value = compressed;
          } catch (err) { setModalError(err.message); }
        });
      }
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
            imageKey: fd.get('imageKey') || fd.get('category').toLowerCase(),
            photoUrl: fd.get('photoUrl').trim() || null,
            isPopular: !!fd.get('isPopular'),
            isActive: !!fd.get('isActive')
          }, !editId);
          closeModal();
          await refreshData();
          showToast(editId ? 'Service updated.' : 'Service added.');
          render();
        } catch (err) { setModalError(err.message); }
      });
      return;
    }

    const delSvc = target.closest('[data-del-svc]');
    if (delSvc && confirm('Delete this service?')) {
      try {
        await D.serviceRepo.deleteService(delSvc.dataset.delSvc);
        await refreshData();
        showToast('Service deleted.');
        render();
      } catch (err) { state.adminError = err.message; render(); }
      return;
    }

    if (target.closest('#admin-add-offer-btn') || target.closest('[data-edit-offer]')) {
      const editId = target.closest('[data-edit-offer]') ? target.closest('[data-edit-offer]').dataset.editOffer : null;
      const o = editId
        ? state.offers.find((x) => x.id === editId)
        : { code: 'SAVE10', title: '', subtitle: '', discountPercent: 10, validFrom: D.todayIso(), validTo: D.addDaysIso(D.todayIso(), 30), isActive: true };
      openModal(`
        <h3>${editId ? 'Edit Banner / Offer' : 'Add Banner / Offer'}</h3>
        <div id="modal-error" class="inline-error hidden"></div>
        <form id="offer-form" class="stack">
          <div class="grid-2">
            <div class="field"><label>Code</label><input class="input mono" name="code" value="${esc(o.code)}" required /></div>
            <div class="field"><label>Discount (%)</label><input class="input mono" name="discountPercent" type="number" min="1" max="80" value="${o.discountPercent}" required /></div>
          </div>
          <div class="field"><label>Title</label><input class="input" name="title" value="${esc(o.title)}" required /></div>
          <div class="field"><label>Subtitle</label><input class="input" name="subtitle" value="${esc(o.subtitle)}" /></div>
          <div class="grid-2">
            <div class="field"><label>Valid From</label><input class="input mono" name="validFrom" type="date" value="${esc(o.validFrom)}" required /></div>
            <div class="field"><label>Valid To</label><input class="input mono" name="validTo" type="date" value="${esc(o.validTo)}" required /></div>
          </div>
          <label class="row small"><input type="checkbox" name="isActive" ${o.isActive !== false ? 'checked' : ''} /> Banner Active</label>
          <div class="row" style="justify-content:flex-end;">
            <button type="button" class="btn btn-outline btn-sm" data-close-modal="1">${esc(t('cancel'))}</button>
            <button type="submit" class="btn btn-accent btn-sm">Save Banner</button>
          </div>
        </form>
      `);
      document.getElementById('offer-form').addEventListener('submit', async (ev) => {
        ev.preventDefault();
        const fd = new FormData(ev.target);
        try {
          await D.serviceRepo.upsertOffer({
            ...o,
            id: editId,
            code: fd.get('code').trim().toUpperCase(),
            title: fd.get('title').trim(),
            subtitle: fd.get('subtitle').trim(),
            discountPercent: Number(fd.get('discountPercent')),
            validFrom: fd.get('validFrom'),
            validTo: fd.get('validTo'),
            isActive: !!fd.get('isActive')
          }, !editId);
          closeModal();
          await refreshData();
          showToast('Banner saved.');
          render();
        } catch (err) { setModalError(err.message); }
      });
      return;
    }

    const toggleOffer = target.closest('[data-toggle-offer]');
    if (toggleOffer) {
      const o = state.offers.find((x) => x.id === toggleOffer.dataset.toggleOffer);
      if (o) {
        await D.serviceRepo.upsertOffer({ ...o, isActive: !o.isActive }, false);
        await refreshData();
        render();
      }
      return;
    }

    const delOffer = target.closest('[data-del-offer]');
    if (delOffer && confirm('Delete this banner/offer?')) {
      await D.serviceRepo.deleteOffer(delOffer.dataset.delOffer);
      await refreshData();
      showToast('Banner deleted.');
      render();
      return;
    }

    const delBlk = target.closest('[data-del-block]');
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
      return;
    }

    const svcToggle = e.target.closest('[data-toggle-svc]');
    if (svcToggle) {
      const svc = state.services.find((x) => x.id === svcToggle.dataset.toggleSvc);
      if (svc) {
        await D.serviceRepo.upsertService({ ...svc, isActive: svcToggle.checked }, false);
        await refreshData();
        render();
      }
    }
  });

  // Lock immediately when returning from background if PIN is set
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'hidden') {
      state.hiddenSinceAt = Date.now();
    } else if (document.visibilityState === 'visible') {
      if (D.pinManager.hasPin() && state.hiddenSinceAt) {
        state.isPinLocked = true;
        renderPinLockOverlay();
      }
      state.hiddenSinceAt = null;
    }
  });

  // Online/Offline Events (Browser + Capacitor)
  window.addEventListener('online', async () => {
    state.isOffline = false;
    updateOfflineBanner();
    try { await refreshData(); render(); } catch {}
  });
  window.addEventListener('offline', () => {
    state.isOffline = true;
    updateOfflineBanner();
  });

  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    deferredInstallPrompt = e;
  });

  async function initCapacitorPlugins() {
    const cap = window.Capacitor;
    if (!cap || !cap.Plugins) return;
    try {
      if (cap.Plugins.SplashScreen) {
        await cap.Plugins.SplashScreen.hide();
      }
    } catch {}
    try {
      if (cap.Plugins.Network) {
        const status = await cap.Plugins.Network.getStatus();
        state.isOffline = !status.connected;
        updateOfflineBanner();
        cap.Plugins.Network.addListener('networkStatusChange', async (s) => {
          state.isOffline = !s.connected;
          updateOfflineBanner();
          if (s.connected) {
            try { await refreshData(); render(); } catch {}
          }
        });
      }
    } catch {}
    try {
      if (cap.Plugins.PushNotifications) {
        const perm = await cap.Plugins.PushNotifications.requestPermissions();
        if (perm && perm.receive === 'granted') {
          await cap.Plugins.PushNotifications.register();
          cap.Plugins.PushNotifications.addListener('registration', async (token) => {
            if (token && token.value && state.user) {
              try { await D.authRepo.registerPushToken('android', token.value); } catch {}
            }
          });
        }
      }
    } catch {}
  }

  function detectRecoveryState() {
    try {
      const hashParams = new URLSearchParams(String(window.location.hash || '').replace(/^#/, ''));
      const queryParams = new URLSearchParams(window.location.search || '');
      const errDesc = hashParams.get('error_description') || queryParams.get('error_description') || '';
      const errCode = hashParams.get('error_code') || queryParams.get('error_code') || hashParams.get('error') || queryParams.get('error') || '';
      if (errDesc || errCode) {
        return { token: null, error: errDesc || errCode };
      }
      const type = hashParams.get('type') || queryParams.get('type');
      const token = hashParams.get('access_token') || queryParams.get('access_token');
      if (type === 'recovery' && token) return { token, error: null };
    } catch {}
    return { token: null, error: null };
  }

  // Boot (English default, NO language popup on startup, loading skeletons while syncing)
  (async function boot() {
    render();
    await D.initStore();
    state.user = await D.authRepo.restoreSession();
    syncSettingsDraftFromState();
    await refreshData();
    const recovery = detectRecoveryState();
    if (recovery.token || recovery.error) {
      state.recoveryAccessToken = recovery.token;
      state.recoveryError = recovery.error;
      state.authMode = 'reset';
      state.page = 'auth';
    }
    state.isBooting = false;
    render();
    initCapacitorPlugins();
    if (D.connectRealtime) {
      realtimeDisconnect = D.connectRealtime(async () => {
        try {
          await refreshData();
          render();
        } catch {}
      });
    }
    if ('serviceWorker' in navigator && location.protocol.startsWith('http')) {
      navigator.serviceWorker.register('sw.js').catch(() => {});
    }
  })();
})();
