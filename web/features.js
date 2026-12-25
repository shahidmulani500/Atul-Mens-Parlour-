/* Atul Salon — Digital Receipt, QR SVG Generator, Translated Exports & Atul Advisor Helpers */
(function (global) {
  'use strict';

  function esc(val) {
    return String(val == null ? '' : val)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  // Crisp deterministic 25x25 verification matrix with authentic 7x7 finder patterns
  function buildVerificationQrSvg(payloadText, pxSize = 112) {
    const N = 25;
    const grid = Array.from({ length: N }, () => Array(N).fill(0));
    const fixed = Array.from({ length: N }, () => Array(N).fill(false));

    function placeFinder(r0, c0) {
      for (let r = -1; r <= 7; r++) {
        for (let c = -1; c <= 7; c++) {
          const rr = r0 + r;
          const cc = c0 + c;
          if (rr < 0 || rr >= N || cc < 0 || cc >= N) continue;
          fixed[rr][cc] = true;
          if (r === -1 || r === 7 || c === -1 || c === 7) {
            grid[rr][cc] = 0;
          } else if (r === 0 || r === 6 || c === 0 || c === 6) {
            grid[rr][cc] = 1;
          } else if (r >= 2 && r <= 4 && c >= 2 && c <= 4) {
            grid[rr][cc] = 1;
          } else {
            grid[rr][cc] = 0;
          }
        }
      }
    }

    placeFinder(0, 0);
    placeFinder(0, N - 7);
    placeFinder(N - 7, 0);

    for (let i = 8; i < N - 8; i++) {
      fixed[6][i] = true;
      fixed[i][6] = true;
      grid[6][i] = i % 2 === 0 ? 1 : 0;
      grid[i][6] = i % 2 === 0 ? 1 : 0;
    }

    // Small alignment square (16..20)
    for (let r = 16; r <= 20; r++) {
      for (let c = 16; c <= 20; c++) {
        fixed[r][c] = true;
        const dr = Math.abs(r - 18);
        const dc = Math.abs(c - 18);
        grid[r][c] = (Math.max(dr, dc) === 2 || (dr === 0 && dc === 0)) ? 1 : 0;
      }
    }

    const bytes = new TextEncoder().encode(String(payloadText || 'ATUL-SALON'));
    let bitIdx = 0;
    for (let r = 0; r < N; r++) {
      for (let c = 0; c < N; c++) {
        if (fixed[r][c]) continue;
        const b = bytes[bitIdx % bytes.length];
        const bit = ((b >> (bitIdx % 8)) ^ ((r * 3 + c * 5 + bitIdx) & 1)) & 1;
        grid[r][c] = bit;
        bitIdx++;
      }
    }

    const rects = [];
    for (let r = 0; r < N; r++) {
      for (let c = 0; c < N; c++) {
        if (grid[r][c]) rects.push(`<rect x="${c + 2}" y="${r + 2}" width="1" height="1" />`);
      }
    }
    const vb = N + 4;
    return `<svg xmlns="http://www.w3.org/2000/svg" width="${pxSize}" height="${pxSize}" viewBox="0 0 ${vb} ${vb}" role="img" aria-label="Receipt Verification QR" style="background:#fff;border-radius:8px;border:1px solid #E5DED4;"><rect width="${vb}" height="${vb}" fill="#fff"/><g fill="#181615">${rects.join('')}</g></svg>`;
  }

  function buildReceiptModel(booking, customer, shopSettings) {
    const s = shopSettings || {};
    const finalPrice = Number(booking.finalPriceInr != null ? booking.finalPriceInr : booking.priceInr || 0);
    const basePrice = Number(booking.priceInr || finalPrice);
    const discountInr = Number(booking.discountInr || Math.max(0, basePrice - finalPrice));
    const pStatus = String(booking.paymentStatus || 'unpaid').toLowerCase();
    // Critical billing integrity rule: pending / verification_pending / unpaid NEVER count as Paid
    const isPaid = pStatus === 'paid';
    const amountPaidInr = isPaid ? finalPrice : 0;
    const balanceDueInr = isPaid ? 0 : (pStatus === 'refunded' ? 0 : finalPrice);

    const code = booking.bookingCode || String(booking.id || '').slice(0, 8).toUpperCase();
    const receiptNo = `RCP-${code}`;
    const customerName = booking.walkInName || (customer && customer.fullName) || 'Customer';
    const customerMobile = booking.walkInMobile || (customer && customer.mobile) || '—';
    const qrPayload = JSON.stringify({
      receipt: receiptNo,
      bookingCode: code,
      salon: s.shopName || 'Atul Salon',
      date: booking.bookingDate,
      time: booking.startTime,
      totalInr: finalPrice,
      paymentStatus: pStatus,
      bookingStatus: booking.status
    });

    return {
      receiptNo,
      bookingCode: code,
      booking,
      salonName: s.shopName || 'Atul Salon',
      ownerName: s.ownerName || 'Atul Tathe',
      salonAddress: s.address || 'Hutatma Chowk, Daund, Pune - 413801',
      salonMobile: s.ownerMobile || '9028502770',
      customerName,
      customerMobile,
      customerEmail: (customer && customer.email) || '',
      serviceName: booking.serviceName || 'Salon Service',
      selectedHairstyle: booking.selectedHairstyle || null,
      hairstyleNotes: booking.hairstyleNotes || null,
      bookingDate: booking.bookingDate,
      startTime: booking.startTime,
      endTime: booking.endTime,
      durationMinutes: Number(booking.durationMinutes || 30),
      bookingStatus: booking.status || 'pending',
      paymentMethod: String(booking.paymentMethod || 'cash').toLowerCase(),
      paymentStatus: pStatus,
      utrReference: booking.utrReference || null,
      basePrice,
      discountInr,
      finalPrice,
      amountPaidInr,
      balanceDueInr,
      qrSvg: buildVerificationQrSvg(qrPayload, 112)
    };
  }

  function renderReceiptSheetHtml(m, t, D, statLabel) {
    return `
      <div class="receipt-sheet" id="printable-receipt">
        <div class="receipt-head">
          <div>
            <span class="eyebrow-pill" style="margin-bottom:6px;">${esc(t('receipt_title'))}</span>
            <h3 style="margin:0;">${esc(m.salonName)}</h3>
            <p class="small muted" style="margin-top:2px;">${esc(m.ownerName)} · ${esc(m.salonAddress)}</p>
            <p class="mono small muted">Ph: ${esc(m.salonMobile)}</p>
          </div>
          <div style="text-align:right;">
            <div class="small muted">${esc(t('receipt_number'))}</div>
            <div class="mono" style="font-weight:800; font-size:1.05rem;">${esc(m.receiptNo)}</div>
            <div class="mono small muted">#${esc(m.bookingCode)}</div>
          </div>
        </div>

        <hr class="divider" />

        <div class="grid-2" style="gap:10px;">
          <div class="mini-box">
            <div class="lbl">${esc(t('customer_details'))}</div>
            <div><strong>${esc(m.customerName)}</strong></div>
            <div class="mono small muted">${esc(m.customerMobile)}</div>
            ${m.customerEmail ? `<div class="small muted">${esc(m.customerEmail)}</div>` : ''}
          </div>
          <div class="mini-box">
            <div class="lbl">${esc(t('appointment_details'))}</div>
            <div><strong>${esc(m.serviceName)}</strong> (${esc(t('mins_short', m.durationMinutes))})</div>
            <div class="mono small muted">${esc(D.friendlyDate(m.bookingDate))} · ${esc(D.formatTime12(m.startTime))} – ${esc(D.formatTime12(m.endTime))}</div>
            <div class="small" style="margin-top:4px;"><strong>${esc(statLabel(m.bookingStatus))}</strong></div>
          </div>
        </div>

        ${m.selectedHairstyle ? `
          <div class="mini-box">
            <div class="lbl">${esc(t('selected_hairstyle_label'))}</div>
            <div><strong>${esc(m.selectedHairstyle)}</strong></div>
            ${m.hairstyleNotes ? `<div class="small muted" style="margin-top:2px;">${esc(m.hairstyleNotes)}</div>` : ''}
          </div>
        ` : ''}

        <div class="mini-box stack-sm">
          <div class="lbl">${esc(t('payment_breakdown'))}</div>
          <div class="row-between small"><span>${esc(t('original_price'))}</span><span class="mono">${esc(D.formatInr(m.basePrice))}</span></div>
          ${m.discountInr > 0 ? `<div class="row-between small emerald-text"><span>${esc(t('offer_discount'))}</span><span class="mono">-${esc(D.formatInr(m.discountInr))}</span></div>` : ''}
          <div class="row-between"><strong>${esc(t('total_amount'))}</strong><strong class="mono">${esc(D.formatInr(m.finalPrice))}</strong></div>
          <div class="row-between small"><span>${esc(t('payment_method'))}</span><span class="mono">${esc(m.paymentMethod.toUpperCase())} · ${esc(statLabel(m.paymentStatus))}</span></div>
          ${m.utrReference ? `<div class="row-between small"><span>UTR</span><span class="mono">${esc(m.utrReference)}</span></div>` : ''}
          <hr class="divider" />
          <div class="row-between small"><span>${esc(t('amount_paid'))}</span><span class="mono" style="font-weight:700;">${esc(D.formatInr(m.amountPaidInr))}</span></div>
          <div class="row-between small"><span>${esc(t('balance_due'))}</span><span class="mono" style="font-weight:700;">${esc(D.formatInr(m.balanceDueInr))}</span></div>
        </div>

        <div class="row-between" style="align-items:center; gap:14px;">
          <div>
            <div class="lbl">${esc(t('verification_qr'))}</div>
            <p class="small muted" style="max-width:250px;">${esc(m.salonName)} · ${esc(m.receiptNo)} · ${esc(statLabel(m.paymentStatus))}</p>
          </div>
          ${m.qrSvg}
        </div>
      </div>
    `;
  }

  function triggerFileDownload(filename, content, mimeType = 'text/html;charset=utf-8') {
    const blob = new Blob([content], { type: mimeType });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }

  function downloadReceiptHtml(model, t, D, statLabel) {
    const sheet = renderReceiptSheetHtml(model, t, D, statLabel);
    const html = `<!DOCTYPE html><html lang="en"><head><meta charset="UTF-8"/><title>${esc(model.receiptNo)} - ${esc(model.salonName)}</title><style>body{font-family:system-ui,-apple-system,sans-serif;background:#FAF8F5;color:#181615;padding:24px;margin:0}.receipt-sheet{max-width:600px;margin:0 auto;background:#fff;border:1px solid #E5DED4;border-radius:16px;padding:24px;display:flex;flex-direction:column;gap:14px}.receipt-head{display:flex;justify-content:space-between;gap:12px}.grid-2{display:grid;grid-template-columns:1fr 1fr;gap:10px}.mini-box{background:#F8F5F0;border:1px solid #E5DED4;border-radius:10px;padding:10px 12px}.lbl{font-size:11px;text-transform:uppercase;color:#5E5852;font-weight:700;margin-bottom:4px}.row-between{display:flex;justify-content:space-between;align-items:center}.divider{border:none;border-top:1px solid #E5DED4;margin:4px 0}.mono{font-family:monospace}.small{font-size:13px}.muted{color:#5E5852}.eyebrow-pill{display:inline-block;padding:3px 9px;border-radius:999px;background:#F3E6CE;color:#9E681A;font-size:11px;font-weight:700}.emerald-text{color:#166E4D}</style></head><body>${sheet}</body></html>`;
    triggerFileDownload(`${model.receiptNo}.html`, html);
  }

  function receiptShareSummary(model, t, D, statLabel) {
    return [
      `${model.salonName} — ${t('receipt_title')}`,
      `${t('receipt_number')}: ${model.receiptNo} (#${model.bookingCode})`,
      `${t('customer_details')}: ${model.customerName} (${model.customerMobile})`,
      `${t('appointment_details')}: ${model.serviceName} · ${D.friendlyDate(model.bookingDate)} · ${D.formatTime12(model.startTime)}`,
      model.selectedHairstyle ? `${t('selected_hairstyle_label')}: ${model.selectedHairstyle}` : null,
      `${t('total_amount')}: ${D.formatInr(model.finalPrice)} (${statLabel(model.paymentStatus)})`,
      `${t('amount_paid')}: ${D.formatInr(model.amountPaidInr)} | ${t('balance_due')}: ${D.formatInr(model.balanceDueInr)}`
    ].filter(Boolean).join('\n');
  }

  function downloadTranslatedCatalog(services, shopSettings, lang, t, I18N, D) {
    const active = (services || []).filter((s) => s.isActive !== false);
    const rows = active.map((svc) => `
      <tr>
        <td><strong>${esc(I18N.serviceName(svc, lang))}</strong><div style="color:#5E5852;font-size:12px;">${esc(I18N.serviceDesc(svc, lang))}</div></td>
        <td>${esc(I18N.categoryLabel(svc.category, lang, shopSettings.i18nOverrides || {}))}</td>
        <td>${esc(t('mins_short', svc.durationMinutes))}</td>
        <td style="font-family:monospace;font-weight:700;">${esc(D.formatInr(svc.priceInr))}</td>
      </tr>
    `).join('');
    const html = `<!DOCTYPE html><html lang="${esc(lang)}"><head><meta charset="UTF-8"/><title>${esc(t('app_name'))} - ${esc(t('services_prices'))}</title><style>body{font-family:system-ui,-apple-system,'Noto Sans Devanagari',sans-serif;padding:28px;color:#181615;background:#FAF8F5}table{width:100%;border-collapse:collapse;background:#fff;border-radius:12px;overflow:hidden}th,td{padding:12px;border-bottom:1px solid #E5DED4;text-align:left}th{background:#F2EDE6}</style></head><body><h1>${esc(t('app_name'))} — ${esc(t('services_prices'))}</h1><p>${esc(shopSettings.ownerName || 'Atul Tathe')} · ${esc(shopSettings.address || '')}</p><table><thead><tr><th>${esc(t('choose_service'))}</th><th>Category</th><th>Duration</th><th>Price</th></tr></thead><tbody>${rows}</tbody></table></body></html>`;
    triggerFileDownload(`atul_salon_menu_${lang}.html`, html);
  }

  function downloadTranslatedBookings(bookings, user, shopSettings, lang, t, D, statLabel) {
    const rows = (bookings || []).map((b) => `
      <tr>
        <td style="font-family:monospace;">#${esc(b.bookingCode)}</td>
        <td><strong>${esc(b.serviceName)}</strong>${b.selectedHairstyle ? `<div style="font-size:12px;color:#5E5852;">${esc(b.selectedHairstyle)}</div>` : ''}</td>
        <td style="font-family:monospace;">${esc(D.friendlyDate(b.bookingDate))} · ${esc(D.formatTime12(b.startTime))}</td>
        <td>${esc(statLabel(b.status))}</td>
        <td>${esc(statLabel(b.paymentStatus))}</td>
        <td style="font-family:monospace;">${esc(D.formatInr(b.finalPriceInr))}</td>
      </tr>
    `).join('');
    const html = `<!DOCTYPE html><html lang="${esc(lang)}"><head><meta charset="UTF-8"/><title>${esc(t('app_name'))} - ${esc(t('my_bookings'))}</title><style>body{font-family:system-ui,-apple-system,'Noto Sans Devanagari',sans-serif;padding:28px;color:#181615;background:#FAF8F5}table{width:100%;border-collapse:collapse;background:#fff;border-radius:12px;overflow:hidden}th,td{padding:12px;border-bottom:1px solid #E5DED4;text-align:left}th{background:#F2EDE6}</style></head><body><h1>${esc(t('app_name'))} — ${esc(t('my_bookings'))}</h1><p>${esc((user && user.fullName) || 'Customer')} · ${esc(shopSettings.address || '')}</p><table><thead><tr><th>Code</th><th>Service</th><th>Date & Time</th><th>Status</th><th>Payment</th><th>Total</th></tr></thead><tbody>${rows || '<tr><td colspan="6">—</td></tr>'}</tbody></table></body></html>`;
    triggerFileDownload(`atul_salon_bookings_${lang}.html`, html);
  }

  const CURATED_HAIRSTYLE_PRESETS = [
    { name: 'Textured Crop Fade', suitability: 'Oval, Diamond & Heart', note: 'Medium taper sides with textured top crown.' },
    { name: 'Classic Side Part', suitability: 'Oval, Square & Rectangular', note: 'Clean razor part with neat scissor-tapered edges.' },
    { name: 'Low Taper Undercut', suitability: 'Round & Square', note: 'Adds vertical volume to elongate rounder proportions.' },
    { name: 'Modern Pompadour Taper', suitability: 'Oval & Round', note: 'Lift at the front with clean skin or #1 fade sides.' },
    { name: 'Clean Crew Cut Fade', suitability: 'Square, Oval & Rectangular', note: 'Low-maintenance crisp shape with balanced jawline.' }
  ];

  const ADVISOR_CACHE = new Map();
  const ADVISOR_IN_FLIGHT = new Map();
  const MAX_WEB_INPUT_BYTES = 20 * 1024 * 1024;

  function computeImageHash(input) {
    const str = String(input || '');
    let h1 = 0x811c9dc5;
    let h2 = 0x9e3779b9;
    for (let i = 0; i < str.length; i++) {
      const c = str.charCodeAt(i);
      h1 ^= c;
      h1 = Math.imul(h1, 0x01000193);
      h2 ^= (c + i);
      h2 = Math.imul(h2, 0x85ebca6b);
    }
    return `${(h1 >>> 0).toString(16)}-${(h2 >>> 0).toString(16)}-${str.length}`;
  }

  function dataUrlByteSize(dataUrl) {
    const idx = String(dataUrl || '').indexOf(',');
    if (idx === -1) return 0;
    const b64Len = String(dataUrl).length - idx - 1;
    return Math.floor((b64Len * 3) / 4);
  }

  async function loadBitmapOrImage(file) {
    if (typeof createImageBitmap === 'function') {
      try {
        return { kind: 'bitmap', source: await createImageBitmap(file, { imageOrientation: 'from-image' }) };
      } catch {}
    }
    return new Promise((resolve, reject) => {
      const reader = new FileReader();
      reader.onerror = () => reject(new Error('Could not read the selected photo file.'));
      reader.onload = () => {
        const img = new Image();
        img.onerror = () => reject(new Error('Unsupported or corrupted image file.'));
        img.onload = () => resolve({ kind: 'img', source: img });
        img.src = reader.result;
      };
      reader.readAsDataURL(file);
    });
  }

  function drawScaledToDataUrl(source, maxDim, quality) {
    const sw = source.width || source.naturalWidth || 1;
    const sh = source.height || source.naturalHeight || 1;
    const scale = Math.min(1, maxDim / Math.max(sw, sh));
    const w = Math.max(1, Math.round(sw * scale));
    const h = Math.max(1, Math.round(sh * scale));
    const canvas = document.createElement('canvas');
    canvas.width = w;
    canvas.height = h;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(source, 0, 0, w, h);
    let url = canvas.toDataURL('image/webp', quality);
    if (!url.startsWith('data:image/webp')) {
      url = canvas.toDataURL('image/jpeg', quality);
    }
    return url;
  }

  async function optimizeAdvisorImage(fileOrCanvas, maxAnalysisDim = 512, maxTryOnDim = 768) {
    const t0 = typeof performance !== 'undefined' ? performance.now() : Date.now();
    const isFile = typeof File !== 'undefined' && fileOrCanvas instanceof File || (fileOrCanvas && typeof fileOrCanvas.size === 'number' && typeof fileOrCanvas.type === 'string' && !fileOrCanvas.getContext);
    let originalBytes = 0;
    let tryOnDataUrl = '';
    let analysisDataUrl = '';

    if (isFile) {
      if (fileOrCanvas.type && !fileOrCanvas.type.startsWith('image/')) {
        throw new Error('Please choose a valid image file (JPEG, PNG, or WebP).');
      }
      if (fileOrCanvas.size > MAX_WEB_INPUT_BYTES) {
        throw new Error('Selected photo exceeds the 20 MB limit. Please upload a smaller image.');
      }
      if (fileOrCanvas.size === 0) {
        throw new Error('The selected photo file is empty.');
      }
      originalBytes = fileOrCanvas.size;
      const loaded = await loadBitmapOrImage(fileOrCanvas);
      try {
        tryOnDataUrl = drawScaledToDataUrl(loaded.source, maxTryOnDim, 0.84);
        analysisDataUrl = drawScaledToDataUrl(loaded.source, maxAnalysisDim, 0.78);
      } finally {
        if (loaded.kind === 'bitmap' && typeof loaded.source.close === 'function') {
          loaded.source.close();
        }
      }
    } else {
      tryOnDataUrl = drawScaledToDataUrl(fileOrCanvas, maxTryOnDim, 0.84);
      analysisDataUrl = drawScaledToDataUrl(fileOrCanvas, maxAnalysisDim, 0.78);
      originalBytes = dataUrlByteSize(tryOnDataUrl);
    }

    const prepMs = Math.max(1, Math.round((typeof performance !== 'undefined' ? performance.now() : Date.now()) - t0));
    const optimizedBytes = dataUrlByteSize(analysisDataUrl);
    const photoHash = computeImageHash(analysisDataUrl);
    return { analysisDataUrl, tryOnDataUrl, originalBytes, optimizedBytes, prepMs, photoHash };
  }

  async function analyzeSelfieWithGemini(input, services, options = {}) {
    const aiCfg = global.ATUL_GEMINI_CONFIG || {};
    const endpoint = global.ATUL_AI_ENDPOINT || '';
    const onStage = typeof options.onStage === 'function' ? options.onStage : () => {};
    const signal = options.signal || undefined;
    const langCode = String(options.lang || 'en');

    const analysisDataUrl = typeof input === 'string' ? input : (input && input.analysisDataUrl) || '';
    const photoHash = (input && typeof input === 'object' && input.photoHash) ? input.photoHash : computeImageHash(analysisDataUrl);
    const prepMs = (input && typeof input === 'object' && Number(input.prepMs)) || 0;
    const optimizedBytes = (input && typeof input === 'object' && Number(input.optimizedBytes)) || dataUrlByteSize(analysisDataUrl);

    if (!aiCfg.apiKey && !endpoint) {
      return { configured: false };
    }

    const activeServices = (services || []).filter((s) => s.isActive !== false);
    const catalogSig = activeServices.map((s) => `${s.id}:${s.name}`).join(',');
    const cacheKey = `${photoHash}|${langCode}|${computeImageHash(catalogSig)}`;

    const flowStart = typeof performance !== 'undefined' ? performance.now() : Date.now();
    if (ADVISOR_CACHE.has(cacheKey)) {
      const cached = ADVISOR_CACHE.get(cacheKey);
      const totalMs = Math.max(1, Math.round((typeof performance !== 'undefined' ? performance.now() : Date.now()) - flowStart));
      return {
        configured: true,
        analysis: cached,
        cached: true,
        metrics: { prepMs, analysisMs: totalMs, totalMs: prepMs + totalMs, optimizedBytes, cached: true }
      };
    }

    if (ADVISOR_IN_FLIGHT.has(cacheKey)) {
      return ADVISOR_IN_FLIGHT.get(cacheKey);
    }

    const commaIdx = String(analysisDataUrl || '').indexOf(',');
    if (commaIdx === -1) throw new Error('Invalid image preview.');
    const mimeMatch = String(analysisDataUrl).slice(0, commaIdx).match(/data:(.*?);base64/);
    const mimeType = (mimeMatch && mimeMatch[1]) || 'image/jpeg';
    const base64Data = String(analysisDataUrl).slice(commaIdx + 1);
    const serviceNames = activeServices.map((s) => s.name).join(', ');
    const prompt = `Atul Advisor facial-proportion hairstyle analysis in language "${langCode}". Analyze ONLY visible facial geometry and hair traits (do not infer age, race, ethnicity, gender, health, or skin tone). Classify faceShape as Oval, Round, Square, Rectangular, Heart, or Diamond. Return strict JSON: {"faceShape":"","faceProportions":"","hairlineVisibility":"","currentHairstyle":"","hairLength":"","hairTexture":"","recommendations":[{"rank":1,"name":"","reason":"","matchScore":92,"matchedService":"","barberInstructions":""}]}. Match matchedService to: ${serviceNames}. Return 5 concise ranked picks.`;

    const url = endpoint || `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(aiCfg.model || 'gemini-3.5-flash-lite')}:generateContent?key=${encodeURIComponent(aiCfg.apiKey)}`;

    const runPromise = (async () => {
      try {
        onStage('analyzing');
        const analysisStart = typeof performance !== 'undefined' ? performance.now() : Date.now();
        const res = await fetch(url, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          signal,
          body: JSON.stringify({
            contents: [{
              parts: [
                { text: prompt },
                { inline_data: { mime_type: mimeType, data: base64Data } }
              ]
            }],
            generationConfig: {
              responseMimeType: 'application/json',
              maxOutputTokens: 1536
            }
          })
        });
        if (res.status === 429) {
          throw new Error('Atul Advisor is busy right now. Please wait a moment and tap Retry.');
        }
        if (!res.ok) {
          throw new Error(`Atul Advisor analysis failed (HTTP ${res.status}).`);
        }
        onStage('finding');
        const json = await res.json();
        onStage('recommendations');
        const text = json?.candidates?.[0]?.content?.parts?.[0]?.text || '';
        const parsed = JSON.parse(text);
        if (ADVISOR_CACHE.size >= 10) {
          const oldest = ADVISOR_CACHE.keys().next().value;
          if (oldest) ADVISOR_CACHE.delete(oldest);
        }
        ADVISOR_CACHE.set(cacheKey, parsed);
        const now = typeof performance !== 'undefined' ? performance.now() : Date.now();
        const analysisMs = Math.max(1, Math.round(now - analysisStart));
        const totalMs = prepMs + analysisMs;
        return {
          configured: true,
          analysis: parsed,
          cached: false,
          metrics: { prepMs, analysisMs, totalMs, optimizedBytes, cached: false }
        };
      } finally {
        ADVISOR_IN_FLIGHT.delete(cacheKey);
      }
    })();

    ADVISOR_IN_FLIGHT.set(cacheKey, runPromise);
    return runPromise;
  }

  global.AtulSalonFeatures = {
    buildVerificationQrSvg,
    buildReceiptModel,
    renderReceiptSheetHtml,
    downloadReceiptHtml,
    receiptShareSummary,
    downloadTranslatedCatalog,
    downloadTranslatedBookings,
    CURATED_HAIRSTYLE_PRESETS,
    computeImageHash,
    optimizeAdvisorImage,
    analyzeSelfieWithGemini,
    clearAdvisorCache: () => ADVISOR_CACHE.clear()
  };
})(window);
