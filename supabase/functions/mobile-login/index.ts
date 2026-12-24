// Atul Salon — Secure Mobile / Username / Email Login Edge Function
// Resolves mobile number or admin username ('Atul2026') to the internal Supabase Auth email
// strictly server-side using SUPABASE_SERVICE_ROLE_KEY, enforces rate limiting (5 wrong tries),
// and signs in through Supabase Auth without exposing email addresses or storing passwords.

import { createClient } from 'https://esm.sh/@supabase/supabase-js@2';

const CORS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type',
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
};

function json(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { ...CORS, 'Content-Type': 'application/json' },
  });
}

function normalizeMobile(raw: string): string {
  let digits = raw.replace(/\D/g, '');
  if (digits.length === 12 && digits.startsWith('91')) digits = digits.slice(2);
  return digits;
}

Deno.serve(async (req) => {
  if (req.method === 'OPTIONS') return new Response('ok', { headers: CORS });
  if (req.method !== 'POST') return json(405, { error: 'Method not allowed.' });

  const supabaseUrl = Deno.env.get('SUPABASE_URL') ?? '';
  const serviceKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '';
  const anonKey = Deno.env.get('SUPABASE_ANON_KEY') ?? '';
  if (!supabaseUrl || !serviceKey || !anonKey) {
    return json(500, { error: 'Server auth configuration is missing.' });
  }

  let body: Record<string, unknown>;
  try {
    body = await req.json();
  } catch {
    return json(400, { error: 'Invalid JSON request body.' });
  }

  const rawIdentifier = String(body.identifier ?? '').trim();
  const password = String(body.password ?? '');
  const isAdminIntent = Boolean(body.isAdminLogin) || rawIdentifier.toLowerCase() === 'atul2026';

  if (!rawIdentifier) return json(400, { error: 'Enter your mobile number, email, or username.' });
  if (password.length < 8) return json(400, { error: 'Password must be at least 8 characters.' });

  const admin = createClient(supabaseUrl, serviceKey, { auth: { persistSession: false } });
  const publicClient = createClient(supabaseUrl, anonKey, { auth: { persistSession: false } });
  const action = isAdminIntent ? 'admin_login' : 'login';

  // Enforce server-side brute-force lockout (5 attempts -> delay lock)
  const { data: lockStatus } = await admin.rpc('check_auth_lock_status', {
    p_identifier: rawIdentifier.toLowerCase(),
    p_action: action,
  });
  if (lockStatus?.is_locked) {
    return json(429, {
      error: 'Too many wrong attempts. Please wait 15 minutes and try again.',
      locked_until: lockStatus.locked_until,
    });
  }

  // Resolve email strictly server-side
  let authEmail = '';
  if (rawIdentifier.includes('@')) {
    const { data: row } = await admin
      .from('profiles')
      .select('auth_email,email')
      .or(`email.ilike.${rawIdentifier},auth_email.ilike.${rawIdentifier}`)
      .limit(1)
      .maybeSingle();
    authEmail = (row?.auth_email || row?.email || rawIdentifier).toLowerCase();
  } else {
    const digits = normalizeMobile(rawIdentifier);
    if (/^[6-9][0-9]{9}$/.test(digits)) {
      const { data: row } = await admin
        .from('profiles')
        .select('auth_email,email')
        .eq('mobile', digits)
        .limit(1)
        .maybeSingle();
      authEmail = (row?.auth_email || row?.email || '').toLowerCase();
    } else {
      const { data: row } = await admin
        .from('profiles')
        .select('auth_email,email')
        .ilike('username', rawIdentifier)
        .limit(1)
        .maybeSingle();
      authEmail = (row?.auth_email || row?.email || '').toLowerCase();
    }
  }

  if (!authEmail) {
    const { data: updatedLock } = await admin.rpc('record_auth_attempt', {
      p_identifier: rawIdentifier.toLowerCase(),
      p_action: action,
      p_success: false,
    });
    const remaining = updatedLock?.remaining_attempts ?? 4;
    return json(401, {
      error: updatedLock?.is_locked
        ? 'Too many wrong attempts. Account locked for 15 minutes.'
        : `Invalid login credentials. ${remaining} attempt(s) remaining.`,
    });
  }

  const { data: signInData, error: signInError } = await publicClient.auth.signInWithPassword({
    email: authEmail,
    password,
  });

  if (signInError || !signInData.session || !signInData.user) {
    const { data: updatedLock } = await admin.rpc('record_auth_attempt', {
      p_identifier: rawIdentifier.toLowerCase(),
      p_action: action,
      p_success: false,
    });
    const remaining = updatedLock?.remaining_attempts ?? 4;
    return json(401, {
      error: updatedLock?.is_locked
        ? 'Too many wrong attempts. Account locked for 15 minutes.'
        : `Invalid login credentials. ${remaining} attempt(s) remaining.`,
    });
  }

  const { data: profile, error: profError } = await admin
    .from('profiles')
    .select('*')
    .eq('id', signInData.user.id)
    .single();

  if (profError || !profile) {
    return json(500, { error: 'Account profile not found. Please contact salon support.' });
  }

  if (profile.is_blocked) {
    await admin.auth.admin.signOut(signInData.session.access_token).catch(() => {});
    return json(403, {
      error: profile.blocked_reason
        ? `Account restricted: ${profile.blocked_reason}`
        : 'Your account has been restricted by the salon admin.',
    });
  }

  if (isAdminIntent && profile.role !== 'admin') {
    await admin.auth.admin.signOut(signInData.session.access_token).catch(() => {});
    return json(403, { error: 'This account does not have admin access.' });
  }

  await admin.rpc('record_auth_attempt', {
    p_identifier: rawIdentifier.toLowerCase(),
    p_action: action,
    p_success: true,
  });

  return json(200, {
    session: {
      access_token: signInData.session.access_token,
      refresh_token: signInData.session.refresh_token,
      user_id: signInData.user.id,
      email: signInData.user.email ?? authEmail,
    },
    profile,
  });
});
