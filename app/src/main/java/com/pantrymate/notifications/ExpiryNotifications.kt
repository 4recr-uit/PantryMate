package com.pantrymate.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.*
import com.google.firebase.auth.FirebaseAuth
import com.pantrymate.MainActivity
import com.pantrymate.R
import com.pantrymate.data.model.Ingredient
import com.pantrymate.data.model.Kitchen
import com.pantrymate.data.model.newId
import com.pantrymate.data.model.today
import java.util.concurrent.TimeUnit

object ExpiryNotifications {
    const val EXTRA_KITCHEN = "expiry_kitchen"
    const val EXTRA_UID = "expiry_uid"
    const val SESSION = "session"
    private const val CHANNEL = "ingredient_expiry"
    private const val PERIODIC = "ingredient-expiry-daily"
    private const val CHECK = "ingredient-expiry-check"
    private const val PREFS = "expiry_reminders"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)
    private fun tag(kitchenId: String) = "expiry:$kitchenId"

    fun createChannel(baseContext: Context) {
        val context = com.pantrymate.Language.wrap(baseContext)
        if (Build.VERSION.SDK_INT >= 26) {
            manager(context).createNotificationChannel(NotificationChannel(
                CHANNEL, context.getString(R.string.expiry_channel), NotificationManager.IMPORTANCE_DEFAULT
            ).apply { description = context.getString(R.string.expiry_channel_description) })
        }
    }

    fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 26 || manager(context).getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE)
    }

    fun permissionAsked(context: Context) = prefs(context).getBoolean("permissionAsked", false)
    fun markPermissionAsked(context: Context) { prefs(context).edit().putBoolean("permissionAsked", true).apply() }

    @Synchronized
    fun start(context: Context, uid: String) {
        if (FirebaseAuth.getInstance().currentUser?.let { it.uid == uid && it.isEmailVerified } != true) return
        createChannel(context)
        val preferences = prefs(context)
        val changed = preferences.getString("uid", null) != uid
        if (changed) {
            clearNotifications(context)
            preferences.edit().putString("uid", uid).putString(SESSION, newId())
                .remove("kitchens").apply()
            WorkManager.getInstance(context).cancelUniqueWork(CHECK)
        }
        val data = workDataOf(EXTRA_UID to uid, SESSION to preferences.getString(SESSION, null))
        val request = PeriodicWorkRequestBuilder<ExpiryWorker>(24, TimeUnit.HOURS)
            .setInputData(data).setConstraints(network()).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC,
            if (changed) ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE else ExistingPeriodicWorkPolicy.KEEP, request)
    }

    @Synchronized
    fun stop(context: Context, expectedUid: String? = null, expectedSession: String? = null) {
        val preferences = prefs(context)
        if (preferences.getString("uid", null) == null) return
        if (expectedUid != null && preferences.getString("uid", null) != expectedUid ||
            expectedSession != null && preferences.getString(SESSION, null) != expectedSession) return
        preferences.edit().remove("uid").remove(SESSION).remove("kitchens").apply()
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
        WorkManager.getInstance(context).cancelUniqueWork(CHECK)
        clearNotifications(context)
    }

    private fun clearNotifications(context: Context) {
        manager(context).activeNotifications.filter { it.tag?.startsWith("expiry:") == true }
            .forEach { manager(context).cancel(it.tag, it.id) }
    }

    private fun network() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    @Synchronized
    fun checkSoon(context: Context) {
        val preferences = prefs(context)
        val uid = preferences.getString("uid", null) ?: return
        if (!canNotify(context)) return
        val request = OneTimeWorkRequestBuilder<ExpiryWorker>()
            .setInputData(workDataOf(EXTRA_UID to uid, SESSION to preferences.getString(SESSION, null)))
            .setInitialDelay(10, TimeUnit.SECONDS).setConstraints(network()).build()
        WorkManager.getInstance(context).enqueueUniqueWork(CHECK, ExistingWorkPolicy.REPLACE, request)
    }

    @Synchronized
    fun isCurrent(context: Context, uid: String, session: String): Boolean =
        prefs(context).getString("uid", null) == uid && prefs(context).getString(SESSION, null) == session &&
            FirebaseAuth.getInstance().currentUser?.let { it.uid == uid && it.isEmailVerified } == true

    @Synchronized
    fun retainKitchens(context: Context, uid: String, kitchenIds: Set<String>, session: String? = null) {
        val preferences = prefs(context)
        if (preferences.getString("uid", null) != uid ||
            session != null && !isCurrent(context, uid, session)) return
        val oldIds = preferences.getStringSet("kitchens", emptySet()).orEmpty()
        (oldIds - kitchenIds).forEach { manager(context).cancel(tag(it), 0) }
        preferences.edit().putStringSet("kitchens", kitchenIds).apply()
    }

    @Synchronized
    fun show(baseContext: Context, uid: String, session: String, kitchen: Kitchen, alerts: List<Ingredient>) {
        val context = com.pantrymate.Language.wrap(baseContext)
        if (!isCurrent(context, uid, session)) return
        if (alerts.isEmpty()) {
            manager(context).cancel(tag(kitchen.id), 0)
            return
        }
        if (!canNotify(context)) return
        val preferences = prefs(context)
        if (kitchen.id !in preferences.getStringSet("kitchens", emptySet()).orEmpty()) return
        val sentKey = "sent:$uid:${kitchen.id}"
        val sentAlertsKey = "sent-alerts:$uid:${kitchen.id}"
        val day = today().toString()
        val sentAlerts = if (preferences.getString(sentKey, null) == day) {
            preferences.getStringSet(sentAlertsKey, emptySet()).orEmpty()
        } else {
            emptySet()
        }
        val alertKeys = alerts.map { "${it.id}:${it.expiry}" }.toSet()
        val shouldAlert = !sentAlerts.containsAll(alertKeys)
        val notificationTag = tag(kitchen.id)
        // A dismissal applies to reminders already sent today in this kitchen.
        if (!shouldAlert && manager(context).activeNotifications.none { it.tag == notificationTag }) return
        val intent = Intent(context, MainActivity::class.java).apply {
            data = Uri.Builder().scheme("pantrymate").authority("expiry").appendPath(uid).appendPath(kitchen.id).build()
            putExtra(EXTRA_UID, uid)
            putExtra(EXTRA_KITCHEN, kitchen.id)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pending = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val expired = alerts.count { it.days < 0 }
        val body = context.getString(R.string.expiry_notification_summary, expired, alerts.size - expired)
        val style = NotificationCompat.InboxStyle().setSummaryText(body)
        alerts.take(5).forEach {
            val status = when {
                it.days < 0 -> context.getString(R.string.expired)
                it.days == 0 -> context.getString(R.string.expiry_today)
                else -> context.resources.getQuantityString(R.plurals.days_left, it.days, it.days)
            }
            style.addLine("${it.name} · $status")
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_expiry_notification)
            .setContentTitle(context.getString(R.string.expiry_notification_title, kitchen.name))
            .setContentText(body).setStyle(style).setContentIntent(pending)
            .setNumber(alerts.size).setAutoCancel(true).setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
        try {
            if (shouldAlert) manager(context).cancel(notificationTag, 0)
            manager(context).notify(notificationTag, 0, notification)
            if (shouldAlert) {
                preferences.edit().putString(sentKey, day)
                    .putStringSet(sentAlertsKey, sentAlerts + alertKeys).apply()
            }
        } catch (_: SecurityException) {
            // Notification permission may be revoked between the check and notify().
        }
    }
}
