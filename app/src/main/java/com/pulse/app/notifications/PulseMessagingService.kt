package com.pulse.app.notifications

import android.app.Service
import android.content.Intent
import android.os.IBinder

/**
 * Firebase Cloud Messaging removed during Supabase migration.
 * Replace with Supabase Realtime / Edge Function push handling when ready.
 */
class PulseMessagingService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null
}
