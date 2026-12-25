/* Atul Salon — Zero-Dependency Supabase Auth + PostgREST + RPC + Edge Function Client for /web/
 * Activates automatically when window.ATUL_SUPABASE_CONFIG has a valid https URL
 * and a real ANON / PUBLISHABLE key (never use service_role in browser code).
 */
(function (global) {
  'use strict';

  const SESSION_STORAGE_KEY = 'atul_salon_supabase_session_v3';

  function normalizeConfig(raw) {
    const url = String((raw && raw.url) || '').trim().replace(/\/+$/, '');
    const anonKey = String((raw && raw.anonKey) || '').trim();
    const isConfigured =
      url.startsWith('https://') &&
      !/YOUR_PROJECT_REF/i.test(url) &&
      anonKey.length > 0 &&
      !/YOUR_SUPABASE_ANON_KEY/i.test(anonKey);
    return {
      url,
      anonKey,
      isConfigured
    };
  }

  function extractErrorMessage(bodyText, status) {
    if (!bodyText) return `Request failed (HTTP ${status}).`;
    try {
      const json = JSON.parse(bodyText);
      return (
        json.msg ||
        json.error_description ||
        json.message ||
        json.details ||
        json.error ||
        `Request failed (HTTP ${status}).`
      );
    } catch {
      return `Request failed (HTTP ${status}).`;
    }
  }

  function parseProfile(o) {
    return {
      id: o.id,
      fullName: o.full_name || 'Customer',
      firstName: o.first_name || 'Guest',
      mobile: o.mobile || '',
      email: o.email || '',
      username: o.username || null,
      phoneVerified: Boolean(o.phone_verified),
      isBlocked: Boolean(o.is_blocked),
      blockedReason: o.blocked_reason || null,
      role: o.role || 'customer',
      themeMode: o.theme_mode || 'system',
      accentColor: o.accent_color || 'Warm Gold',
      notificationsEnabled: o.notifications_enabled !== false,
      preferredLanguage: o.preferred_language || 'en',
      createdAt: o.created_at || ''
    };
  }

  function parseBooking(o) {
    return {
      id: o.id,
      bookingCode: o.booking_code || '',
      customerId: o.customer_id || null,
      walkInName: o.walk_in_name || null,
      walkInMobile: o.walk_in_mobile || null,
      serviceId: o.service_id || null,
      serviceName: o.service_name_snapshot || 'Salon Service',
      priceInr: Number(o.price_inr_snapshot || 0),
      durationMinutes: Number(o.duration_minutes_snapshot || 30),
      offerId: o.offer_id || null,
      discountInr: Number(o.discount_inr_snapshot || 0),
      finalPriceInr: Number(o.final_price_inr != null ? o.final_price_inr : o.price_inr_snapshot || 0),
      bookingDate: o.booking_date || '',
      startTime: String(o.start_time || '09:00').slice(0, 5),
      endTime: String(o.end_time || '09:30').slice(0, 5),
      status: o.status || 'pending',
      paymentMethod: o.payment_method || 'cash',
      paymentStatus: o.payment_status || 'unpaid',
      utrReference: o.utr_reference || null,
      rejectionReason: o.rejection_reason || null,
      customerNote: o.customer_note || null,
      requestedRescheduleDate: o.requested_reschedule_date || null,
      requestedRescheduleTime: o.requested_reschedule_time ? String(o.requested_reschedule_time).slice(0, 5) : null,
      isWalkIn: Boolean(o.is_walk_in),
      createdAt: o.created_at || ''
    };
  }

  function parseService(o) {
    return {
      id: o.id,
      name: o.name,
      category: o.category,
      description: o.description || '',
      durationMinutes: Number(o.duration_minutes || 30),
      priceInr: Number(o.price_inr || 0),
      imageKey: o.image_key || 'haircut',
      photoUrl: o.photo_url || null,
      isPopular: Boolean(o.is_popular),
      isActive: o.is_active !== false,
      sortOrder: Number(o.sort_order || 0)
    };
  }

  function parseOffer(o) {
    return {
      id: o.id,
      code: o.code || 'ATUL',
      title: o.title,
      subtitle: o.subtitle || '',
      discountPercent: Number(o.discount_percent || 0),
      validFrom: o.valid_from,
      validTo: o.valid_to,
      serviceId: o.service_id || null,
      isActive: o.is_active !== false
    };
  }

  function parseAuditLog(o) {
    const details = o.details && typeof o.details === 'object' ? o.details : {};
    const summary = Object.entries(details)
      .filter(([, v]) => v !== '' && v != null)
      .map(([k, v]) => `${k}=${v}`)
      .join(', ');
    return {
      id: o.id,
      adminName: o.admin_name || 'Admin',
      action: o.action || '',
      targetTable: o.target_table || '',
      targetId: o.target_id || '',
      detailsSummary: summary,
      createdAt: o.created_at || ''
    };
  }

  function createSupabaseAdapter(cfg) {
    let session = null;

    function loadSavedSession() {
      try {
        const raw = global.sessionStorage.getItem(SESSION_STORAGE_KEY);
        return raw ? JSON.parse(raw) : null;
      } catch {
        return null;
      }
    }

    function saveSession(next) {
      session = next;
      try {
        if (next) {
          global.sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(next));
        } else {
          global.sessionStorage.removeItem(SESSION_STORAGE_KEY);
        }
      } catch {}
    }

    async function request(path, options = {}, useAuthToken = true, retries = 1) {
      const token = useAuthToken && session && session.accessToken ? session.accessToken : cfg.anonKey;
      const headers = Object.assign(
        {
          apikey: cfg.anonKey,
          Authorization: `Bearer ${token}`,
          Accept: 'application/json'
        },
        options.headers || {}
      );
      if (options.body !== undefined && !headers['Content-Type']) {
        headers['Content-Type'] = 'application/json';
      }
      const controller = typeof AbortController !== 'undefined' ? new AbortController() : null;
      const timer = controller ? setTimeout(() => controller.abort(), 15000) : null;
      let res;
      try {
        res = await fetch(`${cfg.url}${path}`, Object.assign({}, options, {
          headers,
          signal: controller ? controller.signal : undefined
        }));
      } catch (err) {
        if (timer) clearTimeout(timer);
        if (retries > 0) {
          return request(path, options, useAuthToken, retries - 1);
        }
        throw new Error('Network timeout. Please check your internet connection.');
      }
      if (timer) clearTimeout(timer);
      const text = await res.text();
      if (!res.ok) {
        const msg = extractErrorMessage(text, res.status);
        const err = new Error(msg);
        err.status = res.status;
        throw err;
      }
      if (!text) return null;
      try {
        return JSON.parse(text);
      } catch {
        return null;
      }
    }

    function requireToken() {
      if (!session || !session.accessToken) {
        throw new Error('Please sign in to continue.');
      }
      return session.accessToken;
    }

    async function fetchMyProfile(userId) {
      const rows = await request(`/rest/v1/profiles?id=eq.${encodeURIComponent(userId)}&select=*`);
      return Array.isArray(rows) && rows.length ? parseProfile(rows[0]) : null;
    }

    async function resolveLoginEmail(identifier) {
      const clean = String(identifier || '').trim();
      if (clean.includes('@')) return clean;
      const email = await request(
        '/rest/v1/rpc/resolve_login_email',
        { method: 'POST', body: JSON.stringify({ p_identifier: clean }) },
        false
      );
      if (!email || typeof email !== 'string' || !email.includes('@')) {
        throw new Error(`No account found for "${clean}".`);
      }
      return email.trim();
    }

    const authRepo = {
      async restoreSession() {
        const saved = loadSavedSession();
        if (!saved) return null;
        session = saved;
        if (saved.refreshToken) {
          try {
            const refreshed = await request(
              '/auth/v1/token?grant_type=refresh_token',
              { method: 'POST', body: JSON.stringify({ refresh_token: saved.refreshToken }) },
              false
            );
            if (refreshed && refreshed.access_token && refreshed.user) {
              saveSession({
                accessToken: refreshed.access_token,
                refreshToken: refreshed.refresh_token || saved.refreshToken,
                userId: refreshed.user.id,
                email: refreshed.user.email || saved.email
              });
            }
          } catch {
            saveSession(null);
            return null;
          }
        }
        try {
          const profile = await fetchMyProfile(session.userId);
          if (!profile || profile.isBlocked) {
            saveSession(null);
            return null;
          }
          return profile;
        } catch {
          saveSession(null);
          return null;
        }
      },
      async checkAuthLock(identifier, action) {
        try {
          const res = await request(
            '/rest/v1/rpc/check_auth_lock_status',
            { method: 'POST', body: JSON.stringify({ p_identifier: identifier, p_action: action }) },
            false
          );
          return {
            isLocked: Boolean(res && res.is_locked),
            remainingAttempts: Number(res && res.remaining_attempts != null ? res.remaining_attempts : 5),
            lockedUntil: (res && res.locked_until) || null
          };
        } catch {
          return { isLocked: false, remainingAttempts: 5, lockedUntil: null };
        }
      },
      async recordAuthAttempt(identifier, action, success) {
        try {
          const res = await request(
            '/rest/v1/rpc/record_auth_attempt',
            { method: 'POST', body: JSON.stringify({ p_identifier: identifier, p_action: action, p_success: Boolean(success) }) },
            false
          );
          return {
            isLocked: Boolean(res && res.is_locked),
            remainingAttempts: Number(res && res.remaining_attempts != null ? res.remaining_attempts : 5),
            lockedUntil: (res && res.locked_until) || null
          };
        } catch {
          return { isLocked: false, remainingAttempts: 5, lockedUntil: null };
        }
      },
      async signIn(identifier, password) {
        const cleanId = String(identifier || '').trim();
        if (!cleanId) throw new Error('Enter your mobile number or admin username.');
        if (String(password || '').length < 8) {
          throw new Error('Password must be at least 8 characters.');
        }

        let data = null;
        try {
          data = await request(
            '/functions/v1/mobile-login',
            { method: 'POST', body: JSON.stringify({ identifier: cleanId, password }) },
            false,
            0
          );
        } catch (edgeErr) {
          if (edgeErr && edgeErr.status !== 404 && !cleanId.includes('@')) {
            throw edgeErr;
          }
          const resolvedEmail = cleanId.includes('@') ? cleanId : await resolveLoginEmail(cleanId);
          data = await request(
            '/auth/v1/token?grant_type=password',
            { method: 'POST', body: JSON.stringify({ email: resolvedEmail, password }) },
            false
          );
        }

        const accessToken = data.access_token || data.accessToken;
        const refreshToken = data.refresh_token || data.refreshToken || '';
        const user = data.user || {};
        if (!accessToken || !user.id) {
          throw new Error('Unable to start login session. Please check your credentials.');
        }

        saveSession({
          accessToken,
          refreshToken,
          userId: user.id,
          email: user.email || cleanId
        });
        const profile = await fetchMyProfile(user.id);
        if (!profile) {
          saveSession(null);
          throw new Error('Profile not found. Make sure supabase/schema.sql has been executed.');
        }
        if (profile.isBlocked) {
          await authRepo.signOut();
          throw new Error(profile.blockedReason || 'Your account is blocked by Atul Salon.');
        }
        return profile;
      },
      async signUp({ fullName, mobile, email, password }) {
        const cleanName = String(fullName || '').trim();
        const cleanMobile = global.AtulSaloonData.normalizeIndianMobile(mobile);
        const cleanEmail = String(email || '').trim().toLowerCase();
        const authEmail = `user_${cleanMobile}_${Date.now()}@atulsalon.com`;
        if (cleanName.length < 2) throw new Error('Enter your full name.');
        if (!global.AtulSaloonData.validators.isValidMobile(cleanMobile)) {
          throw new Error('Enter a valid 10-digit Indian mobile number.');
        }
        if (!global.AtulSaloonData.validators.isValidEmail(cleanEmail)) {
          throw new Error('Enter a valid email address.');
        }
        if (String(password || '').length < 8) {
          throw new Error('Password must be at least 8 characters.');
        }

        try {
          await request(
            '/rest/v1/rpc/register_customer',
            {
              method: 'POST',
              body: JSON.stringify({
                p_full_name: cleanName,
                p_mobile: cleanMobile,
                p_email: cleanEmail,
                p_password: password
              })
            },
            false
          );
        } catch (e) {
          const msg = e.message || '';
          if (msg.includes('email address already exists') || msg.includes('profiles_email_key')) {
            throw new Error('An account with this email address already exists. Please log in or use another email.');
          }
          if (msg.includes('mobile number is already registered') || msg.includes('profiles_mobile_key')) {
            throw new Error('This mobile number is already registered. Please log in or use another mobile number.');
          }
          if (msg.includes('confirmed_at')) {
            throw new Error('Please run the updated SQL query in Supabase SQL Editor once to fix the generated column issue.');
          }
          throw e;
        }

        return await authRepo.signIn(cleanEmail, password);
      },
      async sendPasswordReset(email, redirectTo) {
        const clean = String(email || '').trim().toLowerCase();
        if (!global.AtulSaloonData.validators.isValidEmail(clean)) {
          throw new Error('Enter a valid email address.');
        }
        const target = redirectTo || `${global.location.origin}${global.location.pathname}`;
        await request(
          `/auth/v1/recover?redirect_to=${encodeURIComponent(target)}`,
          { method: 'POST', body: JSON.stringify({ email: clean }) },
          false
        );
      },
      async updatePasswordWithToken(accessToken, newPassword) {
        if (String(newPassword || '').length < 8) {
          throw new Error('Password must be at least 8 characters.');
        }
        await request(
          '/auth/v1/user',
          {
            method: 'PUT',
            headers: { Authorization: `Bearer ${accessToken}` },
            body: JSON.stringify({ password: newPassword })
          },
          false
        );
      },
      async changePassword(_userId, newPassword) {
        requireToken();
        await request('/auth/v1/user', {
          method: 'PUT',
          body: JSON.stringify({ password: newPassword })
        });
      },
      async updateProfile(userId, fullName, mobile, preferredLanguage) {
        requireToken();
        const body = {
          full_name: String(fullName || '').trim(),
          mobile: global.AtulSaloonData.normalizeIndianMobile(mobile)
        };
        if (preferredLanguage) body.preferred_language = preferredLanguage;
        await request(`/rest/v1/profiles?id=eq.${encodeURIComponent(userId)}`, {
          method: 'PATCH',
          headers: { Prefer: 'return=minimal' },
          body: JSON.stringify(body)
        });
        const updated = await fetchMyProfile(userId);
        if (!updated) throw new Error('Unable to reload updated profile.');
        return updated;
      },
      async toggleUserBlock(userId, blocked, reason = null) {
        requireToken();
        const row = await request('/rest/v1/rpc/admin_toggle_user_block', {
          method: 'POST',
          body: JSON.stringify({
            p_user_id: userId,
            p_blocked: Boolean(blocked),
            p_reason: reason || null
          })
        });
        return parseProfile(row);
      },
      async fetchAuditLogs() {
        requireToken();
        const rows = await request('/rest/v1/admin_audit_logs?select=*&order=created_at.desc&limit=100');
        return (rows || []).map(parseAuditLog);
      },
      async registerPushToken(platform, token) {
        if (!session || !session.accessToken || !token) return;
        await request('/rest/v1/rpc/register_push_token', {
          method: 'POST',
          body: JSON.stringify({ p_platform: platform, p_token: token })
        });
      },
      async deleteAccount() {
        requireToken();
        await request('/rest/v1/rpc/delete_my_account', { method: 'POST', body: '{}' });
        saveSession(null);
      },
      async signOut() {
        if (session && session.accessToken) {
          try {
            await request('/auth/v1/logout', { method: 'POST', body: '{}' });
          } catch {}
        }
        saveSession(null);
      },
      async fetchAllCustomers() {
        requireToken();
        const rows = await request('/rest/v1/profiles?select=*&order=created_at.desc');
        return (rows || []).map(parseProfile);
      }
    };

    const serviceRepo = {
      async fetchServices(includeInactive = false) {
        const filter = includeInactive ? '' : '&is_active=eq.true';
        const rows = await request(`/rest/v1/services?select=*${filter}&order=sort_order.asc,name.asc`, {}, false);
        return (rows || []).map(parseService);
      },
      async upsertService(service, isNew) {
        requireToken();
        const payload = {
          name: String(service.name || '').trim(),
          category: service.category,
          description: String(service.description || '').trim(),
          duration_minutes: Number(service.durationMinutes || 30),
          price_inr: Number(service.priceInr || 0),
          image_key: service.imageKey || 'haircut',
          photo_url: service.photoUrl ? String(service.photoUrl).trim() : null,
          is_popular: Boolean(service.isPopular),
          is_active: service.isActive !== false,
          sort_order: Number(service.sortOrder || 0)
        };
        if (isNew || !service.id) {
          await request('/rest/v1/services', { method: 'POST', body: JSON.stringify(payload) });
        } else {
          await request(`/rest/v1/services?id=eq.${encodeURIComponent(service.id)}`, {
            method: 'PATCH',
            body: JSON.stringify(payload)
          });
        }
        return serviceRepo.fetchServices(true);
      },
      async deleteService(serviceId) {
        requireToken();
        await request(`/rest/v1/services?id=eq.${encodeURIComponent(serviceId)}`, { method: 'DELETE' });
        return serviceRepo.fetchServices(true);
      },
      async fetchOffers(includeInactive = false) {
        const filter = includeInactive ? '' : '&is_active=eq.true';
        const rows = await request(`/rest/v1/offers?select=*${filter}&order=valid_to.asc`, {}, false);
        return (rows || []).map(parseOffer);
      },
      async upsertOffer(offer, isNew) {
        requireToken();
        const payload = {
          code: String(offer.code || 'ATUL').trim().toUpperCase(),
          title: String(offer.title || '').trim(),
          subtitle: String(offer.subtitle || '').trim(),
          discount_percent: Number(offer.discountPercent || 0),
          valid_from: offer.validFrom,
          valid_to: offer.validTo,
          service_id: offer.serviceId || null,
          is_active: offer.isActive !== false
        };
        if (isNew || !offer.id) {
          await request('/rest/v1/offers', { method: 'POST', body: JSON.stringify(payload) });
        } else {
          await request(`/rest/v1/offers?id=eq.${encodeURIComponent(offer.id)}`, {
            method: 'PATCH',
            body: JSON.stringify(payload)
          });
        }
        return serviceRepo.fetchOffers(true);
      },
      async deleteOffer(offerId) {
        requireToken();
        await request(`/rest/v1/offers?id=eq.${encodeURIComponent(offerId)}`, { method: 'DELETE' });
        return serviceRepo.fetchOffers(true);
      }
    };

    const bookingRepo = {
      async fetchSlotBoard(fromDate) {
        const rows = await request(
          `/rest/v1/slot_board?booking_date=gte.${encodeURIComponent(fromDate)}&select=id,booking_date,start_time,end_time,status,first_name&order=booking_date.asc,start_time.asc`,
          {},
          false
        );
        return (rows || []).map((o) => ({
          id: o.id,
          bookingDate: o.booking_date,
          startTime: String(o.start_time || '').slice(0, 5),
          endTime: String(o.end_time || '').slice(0, 5),
          status: o.status,
          firstName: o.first_name
        }));
      },
      async fetchBookings(userId, isAdmin) {
        requireToken();
        const filter = isAdmin ? '' : `&customer_id=eq.${encodeURIComponent(userId)}`;
        const rows = await request(`/rest/v1/bookings?select=*${filter}&order=booking_date.desc,start_time.desc`);
        return (rows || []).map(parseBooking);
      },
      async fetchPayments() {
        requireToken();
        const rows = await request('/rest/v1/payments?select=*&order=created_at.desc');
        return (rows || []).map((o) => ({
          id: o.id,
          bookingId: o.booking_id,
          customerId: o.customer_id || null,
          customerName: o.customer_name || 'Customer',
          amountInr: Number(o.amount_inr || 0),
          method: o.method,
          status: o.status,
          utrReference: o.utr_reference || null,
          verifiedAt: o.verified_at || null,
          createdAt: o.created_at || ''
        }));
      },
      async createBooking({ serviceId, bookingDate, startTime, paymentMethod, utrReference, customerNote, offerId }) {
        requireToken();
        const row = await request('/rest/v1/rpc/create_booking_secure', {
          method: 'POST',
          body: JSON.stringify({
            p_service_id: serviceId,
            p_booking_date: bookingDate,
            p_start_time: startTime,
            p_payment_method: paymentMethod,
            p_utr_reference: utrReference || null,
            p_customer_note: customerNote || null,
            p_offer_id: offerId || null
          })
        });
        return parseBooking(row);
      },
      async createWalkIn({ customerName, customerMobile, serviceId, bookingDate, startTime, paymentMethod, markPaid }) {
        requireToken();
        const row = await request('/rest/v1/rpc/create_walk_in_booking', {
          method: 'POST',
          body: JSON.stringify({
            p_customer_name: String(customerName || '').trim(),
            p_customer_mobile: String(customerMobile || '').trim(),
            p_service_id: serviceId,
            p_booking_date: bookingDate,
            p_start_time: startTime,
            p_payment_method: paymentMethod || 'cash',
            p_mark_paid: Boolean(markPaid)
          })
        });
        return parseBooking(row);
      },
      async cancelBooking(_userId, bookingId) {
        requireToken();
        await request('/rest/v1/rpc/customer_cancel_booking', {
          method: 'POST',
          body: JSON.stringify({ p_booking_id: bookingId })
        });
      },
      async requestReschedule(_userId, bookingId, newDate, newTime) {
        requireToken();
        await request('/rest/v1/rpc/customer_request_reschedule', {
          method: 'POST',
          body: JSON.stringify({
            p_booking_id: bookingId,
            p_new_date: newDate,
            p_new_time: newTime
          })
        });
      },
      async adminUpdateBooking(bookingId, newStatus, reason = null, newDate = null, newTime = null) {
        requireToken();
        await request('/rest/v1/rpc/admin_update_booking_status', {
          method: 'POST',
          body: JSON.stringify({
            p_booking_id: bookingId,
            p_new_status: newStatus,
            p_reason: reason || null,
            p_new_date: newDate || null,
            p_new_start_time: newTime || null
          })
        });
      },
      async adminVerifyPayment(bookingId, status) {
        requireToken();
        await request('/rest/v1/rpc/admin_verify_payment', {
          method: 'POST',
          body: JSON.stringify({ p_booking_id: bookingId, p_status: status })
        });
      }
    };

    const notificationRepo = {
      async fetchNotifications(userId) {
        requireToken();
        const rows = await request(
          `/rest/v1/notifications?recipient_id=eq.${encodeURIComponent(userId)}&select=*&order=created_at.desc&limit=50`
        );
        return (rows || []).map((o) => ({
          id: o.id,
          recipientId: o.recipient_id,
          bookingId: o.booking_id || null,
          title: o.title,
          message: o.message,
          type: o.type || 'booking',
          isRead: Boolean(o.is_read),
          createdAt: o.created_at || ''
        }));
      },
      async markRead(notificationId) {
        requireToken();
        await request(`/rest/v1/notifications?id=eq.${encodeURIComponent(notificationId)}`, {
          method: 'PATCH',
          body: JSON.stringify({ is_read: true })
        });
      },
      async markAllRead(userId) {
        requireToken();
        await request(`/rest/v1/notifications?recipient_id=eq.${encodeURIComponent(userId)}&is_read=eq.false`, {
          method: 'PATCH',
          body: JSON.stringify({ is_read: true })
        });
      }
    };

    const settingsRepo = {
      async fetchShopSettings() {
        const rows = await request('/rest/v1/shop_settings?id=eq.1&select=*', {}, false);
        if (!Array.isArray(rows) || !rows.length) {
          return {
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
            address: 'Hutatma Chowk, Daund, Pune - 413801',
            i18nOverrides: {}
          };
        }
        const o = rows[0];
        return {
          shopName: o.shop_name || 'Atul Salon',
          ownerName: o.owner_name || 'Atul Tathe',
          ownerMobile: o.owner_mobile || '9028502770',
          whatsappNumber: o.whatsapp_number || '9890717399',
          adminAlertMobile: o.admin_alert_mobile || '9890717399',
          contactEmail: o.contact_email || '',
          upiId: o.upi_id || 'shahidmulani500@oksbi',
          upiPayeeName: o.upi_payee_name || 'Atul Salon',
          timezone: o.timezone || 'Asia/Kolkata',
          slotIntervalMinutes: Number(o.slot_interval_minutes || 30),
          cancellationWindowHours: Number(o.cancellation_window_hours || 2),
          address: o.address || 'Hutatma Chowk, Daund, Pune - 413801',
          i18nOverrides: (o.i18n_overrides && typeof o.i18n_overrides === 'object') ? o.i18n_overrides : {}
        };
      },
      async saveShopSettings(settings) {
        requireToken();
        await request('/rest/v1/shop_settings?id=eq.1', {
          method: 'PATCH',
          body: JSON.stringify({
            shop_name: String(settings.shopName || '').trim(),
            owner_name: String(settings.ownerName || '').trim(),
            owner_mobile: String(settings.ownerMobile || '').trim(),
            whatsapp_number: String(settings.whatsappNumber || '9890717399').trim(),
            admin_alert_mobile: String(settings.adminAlertMobile || '9890717399').trim(),
            contact_email: String(settings.contactEmail || '').trim(),
            upi_id: String(settings.upiId || '').trim(),
            upi_payee_name: String(settings.upiPayeeName || '').trim(),
            slot_interval_minutes: Number(settings.slotIntervalMinutes || 30),
            cancellation_window_hours: Number(settings.cancellationWindowHours || 2),
            address: String(settings.address || '').trim(),
            i18n_overrides: settings.i18nOverrides || {}
          })
        });
      },
      async fetchWorkingHours() {
        const rows = await request('/rest/v1/working_hours?select=*&order=day_of_week.asc', {}, false);
        return (rows || []).map((o) => ({
          dayOfWeek: Number(o.day_of_week),
          dayName: o.day_name,
          isOpen: Boolean(o.is_open),
          openTime: String(o.open_time || '09:00').slice(0, 5),
          closeTime: String(o.close_time || '21:00').slice(0, 5)
        }));
      },
      async saveWorkingHour(hour) {
        requireToken();
        await request(`/rest/v1/working_hours?day_of_week=eq.${encodeURIComponent(hour.dayOfWeek)}`, {
          method: 'PATCH',
          body: JSON.stringify({
            is_open: Boolean(hour.isOpen),
            open_time: hour.openTime,
            close_time: hour.closeTime
          })
        });
      },
      async fetchBlockedSlots() {
        const rows = await request('/rest/v1/holidays_blocked_slots?select=*&order=block_date.asc', {}, false);
        return (rows || []).map((o) => ({
          id: o.id,
          blockDate: o.block_date,
          isFullDay: Boolean(o.is_full_day),
          startTime: o.start_time ? String(o.start_time).slice(0, 5) : null,
          endTime: o.end_time ? String(o.end_time).slice(0, 5) : null,
          reason: o.reason || 'Closed'
        }));
      },
      async addBlockedSlot(block) {
        requireToken();
        await request('/rest/v1/holidays_blocked_slots', {
          method: 'POST',
          body: JSON.stringify({
            block_date: block.blockDate,
            is_full_day: Boolean(block.isFullDay),
            start_time: block.isFullDay ? null : block.startTime,
            end_time: block.isFullDay ? null : block.endTime,
            reason: String(block.reason || 'Shop Closed').trim()
          })
        });
      },
      async deleteBlockedSlot(id) {
        requireToken();
        await request(`/rest/v1/holidays_blocked_slots?id=eq.${encodeURIComponent(id)}`, { method: 'DELETE' });
      }
    };

    // Lightweight Supabase Realtime WebSocket listener (Phoenix protocol v2)
    function connectRealtime(onDataChange) {
      let ws = null;
      let hb = null;
      let closed = false;
      const wsBase = cfg.url.replace(/^https:\/\//i, 'wss://').replace(/^http:\/\//i, 'ws://');
      const wsUrl = `${wsBase}/realtime/v1/websocket?apikey=${encodeURIComponent(cfg.anonKey)}&vsn=1.0.0`;

      function start() {
        if (closed || typeof WebSocket === 'undefined') return;
        try {
          ws = new WebSocket(wsUrl);
        } catch {
          return;
        }
        ws.onopen = () => {
          const token = (session && session.accessToken) || cfg.anonKey;
          ws.send(JSON.stringify({
            topic: 'realtime:public',
            event: 'phx_join',
            payload: {
              config: {
                broadcast: { self: false },
                presence: { key: '' },
                postgres_changes: [
                  { event: '*', schema: 'public', table: 'slot_board' },
                  { event: '*', schema: 'public', table: 'bookings' },
                  { event: '*', schema: 'public', table: 'services' },
                  { event: '*', schema: 'public', table: 'offers' },
                  { event: '*', schema: 'public', table: 'shop_settings' },
                  { event: '*', schema: 'public', table: 'notifications' }
                ]
              },
              access_token: token
            },
            ref: '1'
          }));
          hb = setInterval(() => {
            if (ws && ws.readyState === WebSocket.OPEN) {
              ws.send(JSON.stringify({ topic: 'phoenix', event: 'heartbeat', payload: {}, ref: 'hb' }));
            }
          }, 25000);
        };
        ws.onmessage = (evt) => {
          try {
            const msg = JSON.parse(evt.data);
            if (msg && msg.event === 'postgres_changes') {
              onDataChange();
            }
          } catch {}
        };
        ws.onclose = () => {
          clearInterval(hb);
          if (!closed) {
            setTimeout(start, 6000);
          }
        };
      }

      start();
      return () => {
        closed = true;
        clearInterval(hb);
        if (ws) { try { ws.close(); } catch {} }
      };
    }

    return {
      authRepo,
      serviceRepo,
      bookingRepo,
      notificationRepo,
      settingsRepo,
      connectRealtime
    };
  }

  const cfg = normalizeConfig(global.ATUL_SUPABASE_CONFIG);
  if (global.AtulSaloonData) {
    global.AtulSaloonData.supabaseProjectUrl = cfg.url || 'https://vhvjedixzuwscenohveo.supabase.co';
    global.AtulSaloonData.isSupabaseMode = cfg.isConfigured;
    global.AtulSaloonData.isSupabaseConfigValid = normalizeConfig;

    if (cfg.isConfigured) {
      const adapter = createSupabaseAdapter(cfg);
      global.AtulSaloonData.authRepo = adapter.authRepo;
      global.AtulSaloonData.serviceRepo = adapter.serviceRepo;
      global.AtulSaloonData.bookingRepo = adapter.bookingRepo;
      global.AtulSaloonData.notificationRepo = adapter.notificationRepo;
      global.AtulSaloonData.settingsRepo = adapter.settingsRepo;
      global.AtulSaloonData.connectRealtime = adapter.connectRealtime;
      global.AtulSaloonData.initStore = async () => {};
    } else {
      global.AtulSaloonData.connectRealtime = () => () => {};
    }
  }
})(window);
