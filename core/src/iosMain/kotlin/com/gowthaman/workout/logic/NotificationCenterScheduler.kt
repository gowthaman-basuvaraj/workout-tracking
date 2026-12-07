package com.gowthaman.workout.logic

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.isoDayNumber
import platform.Foundation.NSDateComponents
import platform.UserNotifications.UNCalendarNotificationTrigger
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter

/**
 * [ReminderScheduler] over `UNUserNotificationCenter`.
 *
 * iOS schedules this better than Android does, and the port is the right shape to let it.
 * A `UNCalendarNotificationTrigger` with `repeats: true` means "every Tuesday at 20:00"
 * once and for all: the system keeps it across reboots and across app updates, and nothing
 * has to re-arm it after it fires. Android's `RescheduleReceiver` and the whole
 * next-trigger calculation exist because `AlarmManager` offers no such thing.
 * [Reminders.nextTrigger] is therefore unused here, which is not a gap -- it is shared code
 * that one platform happens not to need.
 *
 * One request per reminder per chosen day, because a calendar trigger matches one set of
 * date components and "Tuesdays and Fridays" is two. The identifiers are derived from the
 * reminder's id and the weekday, so they can be recomputed rather than looked up: nothing
 * here has to ask the system what is pending, which keeps [applyAll] synchronous and makes
 * it the same full re-arm the port promises.
 *
 * **The ceiling.** iOS keeps at most 64 pending requests per app and silently drops the
 * rest. Seven days times nine reminders is 63; the tenth reminder would start losing days
 * without saying so. Nothing in the UI allows that many today, and if bulk reminders are
 * ever added this is the thing to check first.
 *
 * **Permission is not asked for here.** That is the `rememberNotificationPermission` seam
 * in :ui, and it has to happen before any of this means anything: requests added without
 * authorization are accepted and never delivered.
 */
class NotificationCenterScheduler(
    private val center: UNUserNotificationCenter =
        UNUserNotificationCenter.currentNotificationCenter(),
) : ReminderScheduler {

    /**
     * Re-arms every reminder, and removes the requests of every one that should not fire.
     *
     * Removing first and unconditionally is what makes this idempotent: an edited reminder
     * leaves no request behind under a day it is no longer set for, and a reminder that was
     * switched off leaves none at all.
     */
    override fun applyAll(settings: ReminderSettings) {
        val active = settings.active.associateBy { it.id }
        settings.reminders.forEach { reminder ->
            cancel(reminder.id)
            active[reminder.id]?.let { schedule(it) }
        }
    }

    override fun cancel(id: Int) {
        center.removePendingNotificationRequestsWithIdentifiers(identifiers(id))
    }

    /**
     * Clears what has already been delivered.
     *
     * Not part of the port, and called by the app when it becomes active. Android now
     * posts every nudge into one notification slot so the newest replaces the last one
     * nobody acted on; iOS has no equivalent, because nothing of ours runs when a local
     * notification fires. [THREAD] is half the answer -- the system stacks everything
     * sharing it into one entry rather than a column -- and this is the other half: opening
     * the app is the moment the question has been answered, so the questions go.
     */
    fun clearDelivered() {
        center.removeAllDeliveredNotifications()
    }

    private fun schedule(reminder: Reminder) {
        reminder.days.forEach { day ->
            val at = NSDateComponents().apply {
                weekday = appleWeekday(day)
                hour = reminder.hour.toLong()
                minute = reminder.minute.toLong()
            }
            center.addNotificationRequest(
                UNNotificationRequest.requestWithIdentifier(
                    identifier = identifier(reminder.id, day),
                    content = contentFor(reminder),
                    trigger = UNCalendarNotificationTrigger
                        .triggerWithDateMatchingComponents(at, repeats = true),
                ),
                withCompletionHandler = null,
            )
        }
    }

    /**
     * The same wording as Android, and for the same reason.
     *
     * A question with no claim in it. "You have not logged today" would be the app grading
     * someone from the lock screen, and it would often be wrong anyway -- the desktop CLI
     * writes into the same folder. A named reminder says which one it is on the first line
     * and stays neutral on the second; an unnamed one has already used the question as its
     * title and says nothing further.
     */
    private fun contentFor(reminder: Reminder): UNMutableNotificationContent =
        UNMutableNotificationContent().apply {
            setTitle(reminder.title)
            if (reminder.label.isNotBlank()) setBody("Anything to write down?")
            setSound(UNNotificationSound.defaultSound())
            setThreadIdentifier(THREAD)
        }

    /**
     * Apple counts weekdays from Sunday, ISO counts them from Monday.
     *
     * Monday is 1 in one scheme and 2 in the other, Sunday is 7 and 1. Getting this wrong
     * does not fail -- it fires the reminder on the wrong day, a day late, which is the
     * kind of bug that takes a week to notice.
     */
    private fun appleWeekday(day: DayOfWeek): Long = (day.isoDayNumber % 7 + 1).toLong()

    private fun identifiers(id: Int): List<String> =
        DayOfWeek.entries.map { identifier(id, it) }

    private fun identifier(id: Int, day: DayOfWeek): String =
        "$PREFIX$id-${day.isoDayNumber}"

    private companion object {

        /**
         * Namespaced, because the identifier space belongs to the whole app. Anything else
         * this app ever schedules must not be able to collide with a reminder, and
         * [cancel] must not be able to remove somebody else's request by accident.
         */
        const val PREFIX = "reminder-"

        /** Groups every nudge into one stack in Notification Center instead of a column. */
        const val THREAD = "reminders"
    }
}
