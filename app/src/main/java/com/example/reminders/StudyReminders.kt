package com.example.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.data.billing.accountHash
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.Calendar

/** Local, best-effort reminders only. Never a source of purchase or access authority. */
internal object StudyReminders {
    private const val PREFS = "lsa_study_reminders"
    private const val CHANNEL = "lsa_study_membership_reminders"
    private const val ID = 28104
    private const val ACTION = "com.example.reminders.DUE"
    private const val DAY = 86400000L
    internal const val INTERVAL = 2 * DAY
    private const val FREE_FRESHNESS = 7 * DAY
    private const val PREMIUM_FRESHNESS = 30 * DAY
    private var foreground = false

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun uid() = runCatching { Firebase.auth.currentUser?.uid }.getOrNull()
    private fun account(c: Context): String? {
        val current = uid()?.let(::accountHash)
        val p = prefs(c)
        if (p.getString("account", null) != current) {
            cancel(c)
            p.edit().remove("tier").remove("verified").remove("expiry")
                .remove("lastSent").remove("lastVisit").putString("account", current).apply()
        }
        return current
    }

    fun enabled(c: Context) = prefs(c).getBoolean("enabled", true)
    fun permissionPrompted(c: Context) = prefs(c).getBoolean("prompted", false)
    fun markPrompted(c: Context) { prefs(c).edit().putBoolean("prompted", true).apply() }
    fun permitted(c: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(c).areNotificationsEnabled()

    private fun alarm(c: Context) = checkNotNull(c.getSystemService(AlarmManager::class.java))
    private fun intent(c: Context) = PendingIntent.getBroadcast(c, ID,
        Intent(c, ReminderReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    private fun cancel(c: Context) {
        alarm(c).cancel(intent(c))
        NotificationManagerCompat.from(c).cancel(ID)
    }

    fun setEnabled(c: Context, value: Boolean) {
        prefs(c).edit().putBoolean("enabled", value).apply()
        if (value) schedule(c) else cancel(c)
    }
    fun accountChanged(c: Context) { account(c); schedule(c) }
    fun appStarted(c: Context) {
        foreground = true
        account(c)
        cancel(c)
    }
    fun appStopped(c: Context) {
        foreground = false
        if (account(c) != null) prefs(c).edit().putLong("lastVisit", System.currentTimeMillis()).apply()
        schedule(c)
    }

    /** Only called after a successful online membership check, not on transient failure. */
    fun recordMembership(c: Context, user: String, expiry: Long?) {
        if (uid() != user || account(c) != accountHash(user)) return
        val now = System.currentTimeMillis()
        prefs(c).edit().putString("tier", if (expiry != null && expiry > now) "premium" else "free")
            .putLong("expiry", expiry ?: 0L).putLong("verified", now).apply()
        // Remove any stale upsell after a purchase.
        NotificationManagerCompat.from(c).cancel(ID)
        schedule(c)
    }
    internal fun quietAdjusted(time: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = time }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        if (hour in 10..18) return time
        if (hour >= 19) cal.add(Calendar.DAY_OF_YEAR, 1)
        cal.set(Calendar.HOUR_OF_DAY, 10)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
    private fun tier(c: Context, now: Long): String? {
        val p = prefs(c)
        val age = now - p.getLong("verified", 0L)
        if (age < 0L) return null
        return when (p.getString("tier", null)) {
            "free" -> if (age <= FREE_FRESHNESS) "free" else null
            "premium" -> if (age <= PREMIUM_FRESHNESS && p.getLong("expiry", 0L) > now) "premium" else null
            else -> null
        }
    }
    fun schedule(c: Context) {
        val now = System.currentTimeMillis()
        if (account(c) == null || !enabled(c) || !permitted(c) || foreground || tier(c, now) == null) {
            alarm(c).cancel(intent(c))
            return
        }
        val p = prefs(c)
        val baseline = maxOf(p.getLong("lastVisit", 0L), p.getLong("lastSent", 0L), p.getLong("verified", 0L))
        val next = quietAdjusted(maxOf(now + 60_000L, baseline + INTERVAL))
        // No exact-alarm permission, no wake lock, no background network calls.
        alarm(c).set(AlarmManager.RTC_WAKEUP, next, intent(c))
    }
    fun receive(c: Context, action: String?) {
        if (action != ACTION) { schedule(c); return }
        val now = System.currentTimeMillis()
        if (account(c) == null || !enabled(c) || !permitted(c) || foreground) { schedule(c); return }
        val t = tier(c, now) ?: return
        val p = prefs(c)
        val baseline = maxOf(p.getLong("lastVisit", 0L), p.getLong("lastSent", 0L), p.getLong("verified", 0L))
        if (now - baseline < INTERVAL || quietAdjusted(now) != now) { schedule(c); return }
        val manager = c.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Study and membership reminders", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Occasional Life Science Academy reminders, at most once every two days"
                setShowBadge(false)
            })
            if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) return
        }
        val open = PendingIntent.getActivity(c, ID, Intent(c, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val title = if (t == "premium") "Ready to resume your studies?" else "Explore Life Science Academy Premium"
        val body = if (t == "premium") "Continue your CSIR NET or State SET preparation at your own pace."
            else "Unit 1 is free. Explore Premium whenever you are ready to unlock the full syllabus."
        val n = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(title).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW).setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .build()
        try {
            manager.notify(ID, n)
            p.edit().putLong("lastSent", now).apply()
        } catch (_: SecurityException) { return }
        schedule(c)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        StudyReminders.receive(context.applicationContext, intent.action)
    }
}
