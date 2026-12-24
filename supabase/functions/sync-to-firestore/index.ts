// Atul Salon — Server-Side Supabase -> Firebase Firestore Sync Edge Function
// Drains public.firestore_sync_queue with exponential backoff retry.
// Never copies passwords or auth secrets. Requires FIREBASE_PROJECT_ID and
// FIREBASE_SERVICE_ACCOUNT_JSON secrets in Supabase Edge Functions.

import { createClient } from 'https://esm.sh/@supabase/supabase-js@2';

const CORS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type',
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
};

function base64Url(input: Uint8Array | string): string {
  const bytes = typeof input === 'string' ? new TextEncoder().encode(input) : input;
  let bin = '';
  for (const b of bytes) bin += String.fromCharCode(b);
  return btoa(bin).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

async function getGoogleAccessToken(sa: { client_email: string; private_key: string }): Promise<string> {
  const now = Math.floor(Date.now() / 1000);
  const header = base64Url(JSON.stringify({ alg: 'RS256', typ: 'JWT' }));
  const claim = base64Url(JSON.stringify({
    iss: sa.client_email,
    scope: 'https://www.googleapis.com/auth/datastore',
    aud: 'https://oauth2.googleapis.com/token',
    iat: now,
    exp: now + 3600,
  }));
  const pem = sa.private_key
    .replace(/-----BEGIN PRIVATE KEY-----/, '')
    .replace(/-----END PRIVATE KEY-----/, '')
    .replace(/\s+/g, '');
  const der = Uint8Array.from(atob(pem), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey(
    'pkcs8',
    der,
    { name: 'RSASSA-PKCS1-v1_5', hash: 'SHA-256' },
    false,
    ['sign'],
  );
  const sig = new Uint8Array(
    await crypto.subtle.sign('RSASSA-PKCS1-v1_5', key, new TextEncoder().encode(`${header}.${claim}`)),
  );
  const assertion = `${header}.${claim}.${base64Url(sig)}`;
  const res = await fetch('https://oauth2.googleapis.com/token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: `grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=${assertion}`,
  });
  if (!res.ok) throw new Error(`Google OAuth token failed: ${await res.text()}`);
  const data = await res.json();
  return data.access_token;
}

function toFirestoreValue(val: unknown): Record<string, unknown> {
  if (val === null || val === undefined) return { nullValue: null };
  if (typeof val === 'boolean') return { booleanValue: val };
  if (typeof val === 'number') return Number.isInteger(val) ? { integerValue: String(val) } : { doubleValue: val };
  if (typeof val === 'string') return { stringValue: val };
  if (Array.isArray(val)) return { arrayValue: { values: val.map(toFirestoreValue) } };
  if (typeof val === 'object') {
    const fields: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(val as Record<string, unknown>)) {
      if (k.toLowerCase().includes('password')) continue; // hard guardrail
      fields[k] = toFirestoreValue(v);
    }
    return { mapValue: { fields } };
  }
  return { stringValue: String(val) };
}

function toFirestoreFields(obj: Record<string, unknown>): Record<string, unknown> {
  const fields: Record<string, unknown> = {};
  for (const [k, v] of Object.entries(obj)) {
    if (k.toLowerCase().includes('password')) continue;
    fields[k] = toFirestoreValue(v);
  }
  return fields;
}

Deno.serve(async (req) => {
  if (req.method === 'OPTIONS') return new Response('ok', { headers: CORS });

  const supabaseUrl = Deno.env.get('SUPABASE_URL') ?? '';
  const serviceKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '';
  const fbProjectId = Deno.env.get('FIREBASE_PROJECT_ID') ?? '';
  const fbSaJson = Deno.env.get('FIREBASE_SERVICE_ACCOUNT_JSON') ?? '';

  if (!supabaseUrl || !serviceKey) {
    return new Response(JSON.stringify({ error: 'Supabase env missing.' }), { status: 500, headers: CORS });
  }
  if (!fbProjectId || !fbSaJson) {
    return new Response(JSON.stringify({
      skipped: true,
      reason: 'FIREBASE_PROJECT_ID or FIREBASE_SERVICE_ACCOUNT_JSON not configured yet.',
    }), { status: 200, headers: { ...CORS, 'Content-Type': 'application/json' } });
  }

  const admin = createClient(supabaseUrl, serviceKey, { auth: { persistSession: false } });
  const sa = JSON.parse(fbSaJson);
  const token = await getGoogleAccessToken(sa);

  const { data: rows, error } = await admin
    .from('firestore_sync_queue')
    .select('*')
    .in('status', ['pending', 'failed'])
    .lt('attempts', 5)
    .lte('next_retry_at', new Date().toISOString())
    .order('created_at', { ascending: true })
    .limit(40);

  if (error) {
    return new Response(JSON.stringify({ error: error.message }), { status: 500, headers: CORS });
  }

  let synced = 0;
  let failed = 0;
  for (const row of rows ?? []) {
    const collection = row.entity_type === 'profile' ? 'profiles' : 'bookings';
    const docUrl = `https://firestore.googleapis.com/v1/projects/${fbProjectId}/databases/(default)/documents/${collection}/${row.entity_id}`;
    try {
      const payload = (row.payload ?? {}) as Record<string, unknown>;
      const fields = toFirestoreFields({ ...payload, synced_at: new Date().toISOString() });
      const res = await fetch(docUrl, {
        method: 'PATCH',
        headers: {
          Authorization: `Bearer ${token}`,
          'Content-Type': 'application/json',
        },
        body: JSON.stringify({ fields }),
      });
      if (!res.ok) throw new Error(await res.text());
      await admin
        .from('firestore_sync_queue')
        .update({ status: 'synced', synced_at: new Date().toISOString(), last_error: null })
        .eq('id', row.id);
      synced++;
    } catch (e) {
      const attempts = (row.attempts ?? 0) + 1;
      const delayMinutes = Math.min(60, Math.pow(2, attempts));
      const nextRetry = new Date(Date.now() + delayMinutes * 60_000).toISOString();
      await admin
        .from('firestore_sync_queue')
        .update({
          status: 'failed',
          attempts,
          last_error: String(e).slice(0, 500),
          next_retry_at: nextRetry,
        })
        .eq('id', row.id);
      failed++;
    }
  }

  return new Response(JSON.stringify({ synced, failed, checked: (rows ?? []).length }), {
    status: 200,
    headers: { ...CORS, 'Content-Type': 'application/json' },
  });
});
