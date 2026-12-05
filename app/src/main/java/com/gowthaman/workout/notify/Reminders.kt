package com.gowthaman.workout.notify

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
import androidx.core.content.getSystemService
import com.gowthaman.workout.MainActivity
import com.gowthaman.workout.R
import com.gowthaman.workout.data.Prefs
import com.gowthaman.workout.data.SharedPrefsStore
import com.gowthaman.workout.logic.Reminder
import com.gowthaman.workout.logic.ReminderSettings
import com.gowthaman.workout.logic.Reminders
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/**
 * Daily nudges, scheduled on the device and nowhere else.
 *
 * No Firebase, no push, no server and no new dependency: AlarmManager is in the platform
 * and the app has no network permission to send anything with. Each reminder owns one
 * pending alarm, addressed by its id, so editing a reminder replaces its alarm rather than
 * adding a second.
 *
 * Exact when the system allows it. An inexact alarm is not "a few minutes late": the
 * system batches it against the app's standby bucket, and a reminder set for 20:00 can
 * arrive at 21:30 or not until the phone is next picked up, which makes a reminder to log
 * dinner useless. So [AlarmManager.setExactAndAllowWhileIdle] when
 * `SCHEDULE_EXACT_ALARM` is granted, [AlarmManager.setAndAllowWhileIdle] when it is not --
 * late is still better than never, and nothing here crashes or nags over it.
 *
 * All of them share one notification slot. A nudge nobody acted on is not worth keeping
 * once the next one is due: five stale questions in the shade are harder to act on than
 * one, so the latest replaces whatever is there.
 */
object ReminderAlarm {

    private const val CHANNEL_ID = "reminders"

    /**
     * Ids address pending alarms, so they are offset away from zero rather than used raw.
     * A request code of 0 is the kind of value other code reaches for by accident.
     */
    private const val ID_BASE = 2000

    /**
     * The one notification slot every reminder posts into.
     *
     * Deliberately not per-reminder. Breakfast's unanswered question is noise by dinner
     * time, and a column of four identical nudges is the thing people turn reminders off
     * over.
     */
    private const val NOTIFICATION_ID = 1

    /** Re-arms every reminder, and cancels the alarm of every one that should not fire. */
    fun applyAll(context: Context, settings: ReminderSettings) {
        val active = settings.active.map { it.id }.toSet()
        settings.reminders.forEach { reminder ->
            if (reminder.id in active) schedule(context, reminder) else cancel(context, reminder.id)
        }
    }

    fun cancel(context: Context, id: Int) {
        val alarms = context.getSystemService<AlarmManager>() ?: return
        alarms.cancel(pendingAlarm(context, id))
    }

    private fun schedule(context: Context, reminder: Reminder) {
        val alarms = context.getSystemService<AlarmManager>() ?: return
        val next = Reminders.nextTrigger(
            reminder,
            Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()),
        )
        val pending = pendingAlarm(context, reminder.id)
        if (next == null) {
            alarms.cancel(pending)
            return
        }
        val at = next.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()

        // The permission can be taken away between the check and the call, and that throws.
        // A dropped reminder is bad; a crash in a broadcast receiver is worse.
        runCatching {
            if (canBeExact(alarms)) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        }.onFailure { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending) }
    }

    /**
     * Whether the system will honour the time that was asked for.
     *
     * Granted without asking on Android 12 and 13; from 14 it has to be turned on in the
     * system settings, which is what the line in Settings is for. Below 12 there was no
     * such permission and an exact alarm needed none.
     */
    private fun canBeExact(alarms: AlarmManager?): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms?.canScheduleExactAlarms() == true

    /**
     * Posts one nudge.
     *
     * The wording is a question with no claim in it. "You have not logged today" would be
     * the app grading someone from the notification shade, which it has promised
     * everywhere else not to do -- and it would often be wrong anyway, since the desktop
     * CLI writes into the same folder.
     */
    fun notifyFor(context: Context, reminder: Reminder) {
        if (!canPost(context)) return
        ensureChannel(context)

        val open = PendingIntent.getActivity(
            context,
            reminder.id,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(reminder.title)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        // A named reminder says which one it is on the first line and stays neutral on the
        // second. An unnamed one has already used the question as its title.
        if (reminder.label.isNotBlank()) builder.setContentText("Anything to write down?")

        // Permission is checked above; the platform can still refuse, and a reminder is
        // not worth crashing over.
        runCatching {
            clearOlder(context)
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, builder.build())
        }
    }

    /**
     * Drops anything this app already has in the shade apart from the slot being posted to.
     *
     * Posting to one id replaces one notification. It does nothing about the pile a version
     * that posted per reminder left behind, or about a nudge that is still showing under an
     * id whose reminder has since been deleted -- so the shade is read rather than guessed
     * at, and only this app's own reminder channel is touched.
     */
    private fun clearOlder(context: Context) {
        val manager = context.getSystemService<NotificationManager>() ?: return
        runCatching {
            manager.activeNotifications
                .filter { it.id != NOTIFICATION_ID && it.notification.channelId == CHANNEL_ID }
                .forEach { manager.cancel(it.id) }
        }
    }

    /** Android 13 added a runtime permission for this; before that, posting is allowed. */
    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService<NotificationManager>() ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_DEFAULT)
                .apply {
                    description = "The nudges you asked for in Settings."
                    setShowBadge(false)
                }
        )
    }

    private fun pendingAlarm(context: Context, id: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        ID_BASE + id,
        Intent(context, ReminderReceiver::class.java).putExtra(EXTRA_ID, id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    const val EXTRA_ID = "reminder_id"
}

/**
 * Fires at one reminder's time: posts its nudge, then arms its next one.
 *
 * Looking the reminder up by id rather than trusting the intent is what makes a deleted
 * reminder safe. Its alarm may still be pending; it arrives, finds nothing, and stops --
 * no notification, and nothing re-armed.
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val settings = Prefs(SharedPrefsStore(context)).reminders.value
        if (!settings.enabled) return
        val id = intent.getIntExtra(ReminderAlarm.EXTRA_ID, -1)
        val reminder = settings.reminders.firstOrNull { it.id == id } ?: return
        if (!reminder.isActive) return

        ReminderAlarm.notifyFor(context, reminder)
        ReminderAlarm.applyAll(context, settings)
    }
}

/**
 * Re-arms after a reboot or an app update, both of which drop pending alarms.
 *
 * Without this a reminder set once would work until the next restart and then silently
 * stop, which is worse than never having worked.
 *
 * The exact-alarm permission changing is the third case, and it drops alarms the same way:
 * granting it should move today's reminders onto the time that was asked for instead of
 * waiting for tomorrow, and revoking it cancels every exact alarm the app had pending, so
 * they have to be re-armed inexactly or they never arrive at all.
 */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.intent.action.QUICKBOOT_POWERON",
            // AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED, spelled
            // out because the constant is API 31 and this receiver is not.
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> ReminderAlarm.applyAll(context, Prefs(SharedPrefsStore(context)).reminders.value)
        }
    }
}
