package com.sandalia.stockanchor.work

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.sandalia.stockanchor.MainActivity
import com.sandalia.stockanchor.R
import com.sandalia.stockanchor.StockAnchorApp
import com.sandalia.stockanchor.ui.navigation.Routes
import com.sandalia.stockanchor.util.str
import java.util.concurrent.TimeUnit

/**
 * Someone paid for Premium in Google Play (or started the free trial) but didn't finish creating the account.
 * Google cancels and refunds such a purchase 3 days after it was made, so they're reminded: once after
 * [FIRST_AFTER_MS], and a last time [LAST_AFTER_MS] after the purchase, while there are still 12 hours left.
 * Each reminder is shown at most once per purchase, and not at all once the account exists.
 */
class PremiumSetupReminder(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val since = inputData.getLong(KEY_SINCE, 0L)
        val last = inputData.getBoolean(KEY_LAST, false)
        val session = (applicationContext as StockAnchorApp).container.session.current
        // Still unfinished, the same purchase, and Google hasn't cancelled it yet.
        if (!session.unfinishedPremium || session.pendingPurchaseSince != since) return Result.success()
        if (System.currentTimeMillis() >= since + DEADLINE_MS) return Result.success()
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val shownKey = "shown_${since}_${if (last) "last" else "first"}"
        if (prefs.getBoolean(shownKey, false)) return Result.success()
        if (notify(applicationContext, last)) prefs.edit { putBoolean(shownKey, true) }
        return Result.success()
    }

    companion object {
        const val FIRST_AFTER_MS = 12 * 60 * 60 * 1000L
        const val LAST_AFTER_MS = 60 * 60 * 60 * 1000L
        /** Google Play cancels and refunds an unacknowledged purchase this long after it was made. */
        const val DEADLINE_MS = 72 * 60 * 60 * 1000L
        private const val KEY_SINCE = "since"
        private const val KEY_LAST = "last"
        private const val PREFS = "premium_setup_reminder"
        private const val WORK_FIRST = "premium_setup_first"
        private const val WORK_LAST = "premium_setup_last"
        private const val CHANNEL = "account"
        private const val NOTIFICATION_ID = 4301

        /**
         * Plans both reminders for the purchase made at [since], or cancels them ([since] null: nothing unfinished).
         * Safe to call on every app start and session change: delays are counted from the purchase.
         */
        fun sync(context: Context, since: Long?) {
            val work = WorkManager.getInstance(context)
            if (since == null) {
                work.cancelUniqueWork(WORK_FIRST); work.cancelUniqueWork(WORK_LAST)
                return
            }
            for ((delay, last) in planned(since, System.currentTimeMillis())) {
                val request = OneTimeWorkRequestBuilder<PremiumSetupReminder>()
                    .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf(KEY_SINCE to since, KEY_LAST to last))
                    .build()
                work.enqueueUniqueWork(if (last) WORK_LAST else WORK_FIRST, ExistingWorkPolicy.REPLACE, request)
            }
        }

        /**
         * The reminders still to come for a purchase made at [since], as (delay from [now], is it the last one).
         * A reminder whose time has passed is due now; the last one replaces the first; none once Google cancelled.
         */
        fun planned(since: Long, now: Long): List<Pair<Long, Boolean>> {
            if (now >= since + DEADLINE_MS) return emptyList()
            val last = (since + LAST_AFTER_MS - now).coerceAtLeast(0) to true
            return if (now >= since + LAST_AFTER_MS) listOf(last)
            else listOf((since + FIRST_AFTER_MS - now).coerceAtLeast(0) to false, last)
        }

        /** True if the notification could be shown (not when notifications are off for the app). */
        @SuppressLint("MissingPermission")
        private fun notify(context: Context, last: Boolean): Boolean {
            if (Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return false
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, str(R.string.account_reminders), NotificationManager.IMPORTANCE_DEFAULT)
            )
            val open = PendingIntent.getActivity(
                context, NOTIFICATION_ID,
                Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_ROUTE, Routes.account("upgrade"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val title = str(if (last) R.string.premium_setup_last_title else R.string.premium_setup_title)
            val text = str(if (last) R.string.premium_setup_last_text else R.string.premium_setup_text)
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            return true
        }
    }
}
