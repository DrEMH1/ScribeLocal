package com.scribelocal.worker

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class ScheduleResult { EXACT, INEXACT }

@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()

    fun schedule(taskId: Long, triggerAtMillis: Long): ScheduleResult {
        val intent = pendingIntent(taskId, PendingIntent.FLAG_UPDATE_CURRENT)
        return if (canScheduleExact()) {
            try {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, intent)
                ScheduleResult.EXACT
            } catch (_: SecurityException) {
                alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, intent)
                ScheduleResult.INEXACT
            }
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, intent)
            ScheduleResult.INEXACT
        }
    }

    fun cancel(taskId: Long) {
        val existing = PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            buildIntent(taskId),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        alarms.cancel(existing)
        existing.cancel()
    }

    private fun pendingIntent(taskId: Long, flags: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            buildIntent(taskId),
            flags or PendingIntent.FLAG_IMMUTABLE
        )

    private fun buildIntent(taskId: Long): Intent =
        Intent(context, ReminderReceiver::class.java)
            .setAction(ReminderReceiver.ACTION_REMINDER)
            .setData(Uri.parse("scribe://task/$taskId"))
            .putExtra(ReminderReceiver.EXTRA_TASK_ID, taskId)
}
