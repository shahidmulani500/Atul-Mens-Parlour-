// Atul Salon — Scheduled Reminder Edge Function
// Run every 5 minutes via Supabase Cron:
// - 60 min before accepted/confirmed booking -> Customer push + in-app notification
// - 15 min before accepted/confirmed booking -> Admin push + in-app notification

import { createClient } from 'https://esm.sh/@supabase/supabase-js@2';

const CORS = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type',
  'Access-Control-Allow-Methods': 'POST, OPTIONS',
};

function istNow(): Date {
  return new Date(new Date().toLocaleString('en-US', { timeZone: 'Asia/Kolkata' }));
}

function pad(n: number): string {
  return String(n).padStart(2, '0');
}

Deno.serve(async (req) => {
  if (req.method === 'OPTIONS') return new Response('ok', { headers: CORS });

  const supabaseUrl = Deno.env.get('SUPABASE_URL') ?? '';
  const serviceKey = Deno.env.get('SUPABASE_SERVICE_ROLE_KEY') ?? '';
  const admin = createClient(supabaseUrl, serviceKey, { auth: { persistSession: false } });

  const now = istNow();
  const today = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;

  const { data: bookings } = await admin
    .from('bookings')
    .select('id,booking_code,customer_id,walk_in_name,service_name_snapshot,booking_date,start_time,customer_reminder_sent,admin_reminder_sent')
    .eq('booking_date', today)
    .in('status', ['confirmed', 'accepted']);

  const { data: admins } = await admin.from('profiles').select('id').eq('role', 'admin');
  const adminIds = (admins ?? []).map((a) => a.id);

  let sentCustomer = 0;
  let sentAdmin = 0;

  for (const b of bookings ?? []) {
    const [hh, mm] = String(b.start_time).slice(0, 5).split(':').map(Number);
    const slotTime = new Date(now);
    slotTime.setHours(hh, mm, 0, 0);
    const diffMin = Math.round((slotTime.getTime() - now.getTime()) / 60_000);

    // 1-hour customer reminder (55..65 min window)
    if (b.customer_id && !b.customer_reminder_sent && diffMin >= 50 && diffMin <= 65) {
      await admin.from('notifications').insert({
        recipient_id: b.customer_id,
        booking_id: b.id,
        title: 'Upcoming appointment in 1 hour',
        message: `${b.service_name_snapshot} at ${String(b.start_time).slice(0, 5)} (${b.booking_code}) at Atul Salon, Hutatma Chowk.`,
        type: 'reminder',
      });
      await admin.from('bookings').update({ customer_reminder_sent: true }).eq('id', b.id);
      sentCustomer++;
    }

    // 15-minute admin reminder (10..20 min window)
    if (!b.admin_reminder_sent && diffMin >= 10 && diffMin <= 20) {
      for (const adminId of adminIds) {
        await admin.from('notifications').insert({
          recipient_id: adminId,
          booking_id: b.id,
          title: 'Next booking in 15 minutes',
          message: `${b.walk_in_name || 'Customer'} — ${b.service_name_snapshot} at ${String(b.start_time).slice(0, 5)} (${b.booking_code}).`,
          type: 'admin_reminder',
        });
      }
      await admin.from('bookings').update({ admin_reminder_sent: true }).eq('id', b.id);
      sentAdmin++;
    }
  }

  return new Response(JSON.stringify({ sentCustomer, sentAdmin, checked: (bookings ?? []).length }), {
    status: 200,
    headers: { ...CORS, 'Content-Type': 'application/json' },
  });
});
