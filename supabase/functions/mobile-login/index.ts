// Atul Salon — Secure Mobile / Username / Email Login Edge Function
// Resolves mobile number, email, or admin username ('Atul2026') to the authoritative Supabase Auth email
// strictly server-side using SUPABASE_SERVICE_ROLE_KEY, enforces rate limiting (5 wrong tries),
// verifies admin role securely, and returns specific non-leaky error codes/messages.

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
  if (req.method !== 'POST') return json(405, { error: 'Method not allowed.', code: 'method_not_allowed' });

  const supabaseUrl = Deno.env.get('SUPABASE_URL') ?? '';
  const serviceKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '';
  const anonKey = Deno.env.get('SUPABASE_ANON_KEY') ?? '';
  if (!supabaseUrl || !serviceKey || !anonKey) {
    return json(500, { error: 'Server auth configuration is missing.', code: 'config_missing' });
  }

  let body: Record<string, unknown>;
  try {
    body = await req.json();
  } catch {
    return json(400, { error: 'Invalid JSON request body.', code: 'bad_request' });
  }

  const rawIdentifier = String(body.identifier ?? '').trim();
  const password = String(body.password ?? '');
  const isAdminIntent = Boolean(body.isAdminLogin) || rawIdentifier.toLowerCase() === 'atul2026';

  if (!rawIdentifier) {
    return json(400, { error: isAdminIntent ? 'Enter your admin username or email.' : 'Enter your mobile number, email, or username.', code: 'missing_identifier' });
  }
  if (password.length < 8) {
    return json(400, { error: 'Password must be at least 8 characters.', code: 'invalid_password' });
  }

  const admin = createClient(supabaseUrl, serviceKey, { auth: { persistSession: false } });
  const publicClient = createClient(supabaseUrl, anonKey, { auth: { persistSession: false } });
  const action = isAdminIntent ? 'admin_login' : 'login';
  const normalizedId = rawIdentifier.toLowerCase();

  // Enforce server-side brute-force lockout (5 attempts -> delay lock)
  const { data: lockStatus } = await admin.rpc('check_auth_lock_status', {
    p_identifier: normalizedId,
    p_action: action,
  });
  if (lockStatus?.is_locked) {
    return json(429, {
      error: 'Too many failed login attempts. Please wait 30 minutes and try again.',
      code: 'account_locked',
      locked_until: lockStatus.locked_until,
    });
  }

  // Resolve authoritative Supabase Auth email strictly server-side
  let authEmail = '';
  let matchedProfileId = '';
  if (rawIdentifier.includes('@')) {
    const cleanEmail = normalizedId;
    const { data: byEmail } = await admin
      .from('profiles')
      .select('id,auth_email,email')
      .ilike('email', cleanEmail)
      .limit(1)
      .maybeSingle();
    const { data: byAuthEmail } = !byEmail
      ? await admin
          .from('profiles')
          .select('id,auth_email,email')
          .ilike('auth_email', cleanEmail)
          .limit(1)
          .maybeSingle()
      : { data: byEmail };
    const row = byEmail || byAuthEmail;
    matchedProfileId = row?.id || '';
    authEmail = (row?.auth_email || row?.email || cleanEmail).trim().toLowerCase();
  } else {
    const digits = normalizeMobile(rawIdentifier);
    if (/^[6-9][0-9]{9}$/.test(digits)) {
      const { data: row } = await admin
        .from('profiles')
        .select('id,auth_email,email,role')
        .eq('mobile', digits)
        .limit(1)
        .maybeSingle();
      matchedProfileId = row?.id || '';
      authEmail = (row?.auth_email || row?.email || '').trim().toLowerCase();
    } else {
      const { data: row } = await admin
        .from('profiles')
        .select('id,auth_email,email,role')
        .ilike('username', rawIdentifier)
        .limit(1)
        .maybeSingle();
      matchedProfileId = row?.id || '';
      authEmail = (row?.auth_email || row?.email || '').trim().toLowerCase();
    }
  }

  // If we found a profile row, verify against auth.users via admin API to recover from stale auth_email
  if (matchedProfileId) {
    const { data: authUserLookup } = await admin.auth.admin.getUserById(matchedProfileId);
    if (authUserLookup?.user?.email) {
      authEmail = authUserLookup.user.email.trim().toLowerCase();
      if (authUserLookup.user.banned_until && new Date(authUserLookup.user.banned_until).getTime() > Date.now()) {
        return json(403, { error: 'This account is currently disabled. Please contact salon support.', code: 'account_disabled' });
      }
    }
  }

  if (!authEmail) {
    const { data: updatedLock } = await admin.rpc('record_auth_attempt', {
      p_identifier: normalizedId,
      p_action: action,
      p_success: false,
    });
    const remaining = updatedLock?.remaining_attempts ?? 4;
    return json(404, {
      code: 'account_not_found',
      error: updatedLock?.is_locked
        ? 'Too many failed attempts. Please wait 30 minutes and try again.'
        : isAdminIntent
          ? `Admin account not found. Please check your username or email (${remaining} attempt(s) remaining).`
          : `Account not found. Please check your mobile number or email (${remaining} attempt(s) remaining).`,
    });
  }

  const { data: signInData, error: signInError } = await publicClient.auth.signInWithPassword({
    email: authEmail,
    password,
  });

  if (signInError || !signInData.session || !signInData.user) {
    const rawMsg = (signInError?.message || '').toLowerCase();
    if (rawMsg.includes('email not confirmed')) {
      return json(403, {
        code: 'email_not_confirmed',
        error: 'This account email is not confirmed in Supabase Authentication yet. Please confirm it in the Supabase dashboard and try again.',
      });
    }
    if (rawMsg.includes('banned') || rawMsg.includes('disabled')) {
      return json(403, {
        code: 'account_disabled',
        error: 'This account is currently disabled or unavailable.',
      });
    }
    const { data: updatedLock } = await admin.rpc('record_auth_attempt', {
      p_identifier: normalizedId,
      p_action: action,
      p_success: false,
    });
    const remaining = updatedLock?.remaining_attempts ?? 4;
    return json(401, {
      code: 'invalid_credentials',
      error: updatedLock?.is_locked
        ? 'Too many failed attempts. Please wait 30 minutes and try again.'
        : `Incorrect email or password (${remaining} attempt(s) remaining).`,
    });
  }

  const { data: profile, error: profError } = await admin
    .from('profiles')
    .select('*')
    .eq('id', signInData.user.id)
    .maybeSingle();

  if (profError) {
    return json(500, { code: 'profile_load_failed', error: 'Unable to load account profile. Please try again.' });
  }
  if (!profile) {
    return json(404, { code: 'profile_not_found', error: 'Account profile is missing. Please contact salon support.' });
  }

  // Keep profiles.auth_email synchronized silently with authoritative Auth email
  if (signInData.user.email && (profile.auth_email || '').toLowerCase() !== signInData.user.email.toLowerCase()) {
    await admin.from('profiles').update({ auth_email: signInData.user.email.toLowerCase() }).eq('id', signInData.user.id);
    profile.auth_email = signInData.user.email.toLowerCase();
  }

  if (profile.is_blocked) {
    await admin.auth.admin.signOut(signInData.session.access_token).catch(() => {});
    return json(403, {
      code: 'account_disabled',
      error: profile.blocked_reason
        ? `Account restricted: ${profile.blocked_reason}`
        : 'Your account has been restricted by the salon admin.',
    });
  }

  if (isAdminIntent && String(profile.role || '').toLowerCase() !== 'admin') {
    await admin.auth.admin.signOut(signInData.session.access_token).catch(() => {});
    return json(403, {
      code: 'role_not_assigned',
      error: 'Admin role is not assigned to this account.',
    });
  }

  await admin.rpc('record_auth_attempt', {
    p_identifier: normalizedId,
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
