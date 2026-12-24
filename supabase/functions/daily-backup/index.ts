// Atul Salon — Daily Database Backup Edge Function
// Run daily via Supabase Cron to save a JSON backup snapshot into the private 'backups' Storage bucket.
// Never includes password hashes or auth secrets.

import { createClient } from 'https://esm.sh/@supabase/supabase-js@2';

const CORS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type',
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
};

Deno.serve(async (req) => {
  if (req.method === 'OPTIONS') return new Response('ok', { headers: CORS });

  const supabaseUrl = Deno.env.get('SUPABASE_URL') ?? '';
  const serviceKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '';
  const admin = createClient(supabaseUrl, serviceKey, { auth: { persistSession: false } });

  const tables = [
    'shop_settings',
    'working_hours',
    'holidays_blocked_slots',
    'services',
    'stylists',
    'offers',
    'gallery_photos',
    'profiles',
    'bookings',
    'payments',
    'reviews',
  ];

  const snapshot: Record<string, unknown> = {
    exported_at: new Date().toISOString(),
    project: 'Atul Salon',
  };

  for (const tbl of tables) {
    const { data, error } = await admin.from(tbl).select('*');
    if (error) {
      snapshot[tbl] = { error: error.message };
    } else {
      snapshot[tbl] = data ?? [];
    }
  }

  const dateKey = new Date().toISOString().slice(0, 10);
  const path = `daily/atul-salon-backup-${dateKey}.json`;
  const bytes = new TextEncoder().encode(JSON.stringify(snapshot, null, 2));

  await admin.storage.createBucket('backups', { public: false }).catch(() => {});
  const { error: uploadError } = await admin.storage
    .from('backups')
    .upload(path, bytes, { contentType: 'application/json', upsert: true });

  if (uploadError) {
    return new Response(JSON.stringify({ error: uploadError.message }), { status: 500, headers: CORS });
  }

  return new Response(JSON.stringify({ ok: true, path, bytes: bytes.length }), {
    status: 200,
    headers: { ...CORS, 'Content-Type': 'application/json' },
  });
});
