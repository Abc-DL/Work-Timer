package com.lab.clock.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import android.widget.Toast
import com.lab.clock.MainActivity
import com.lab.clock.R
import com.lab.clock.data.AttendanceRecord
import com.lab.clock.data.AttendanceRepository
import com.lab.clock.data.ClockRules
import com.lab.clock.data.WidgetClickOutcome
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ClockWidgetProvider : AppWidgetProvider() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ClockRules.ACTION_WIDGET_PUNCH,
            ClockRules.ACTION_REFRESH_WIDGET,
            AppWidgetManager.ACTION_APPWIDGET_UPDATE,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED -> {
                val pendingResult = goAsync()
                val isPunch = intent.action == ClockRules.ACTION_WIDGET_PUNCH

                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                    try {
                        val appContext = context.applicationContext
                        val nowMillis = System.currentTimeMillis()
                        val repository = AttendanceRepository.getInstance(appContext)

                        val message = if (isPunch) {
                            val outcome = repository.handleWidgetPunch(nowMillis)
                            buildToastMessage(appContext, outcome)
                        } else {
                            null
                        }

                        updateAllWidgets(appContext, repository, nowMillis)

                        if (message != null) {
                            withContext(Dispatchers.Main) {
                                Toast.makeText(appContext, message, Toast.LENGTH_SHORT).show()
                            }
                        }
                    } catch (cancellation: CancellationException) {
                        throw cancellation
                    } catch (error: Exception) {
                        Log.w(TAG, "Failed to refresh clock widget", error)
                    } finally {
                        pendingResult.finish()
                    }
                }
            }

            else -> super.onReceive(context, intent)
        }
    }

    private suspend fun updateAllWidgets(
        context: Context,
        repository: AttendanceRepository,
        nowMillis: Long,
    ) {
        val appWidgetManager = AppWidgetManager.getInstance(context)
        val widgetIds = appWidgetManager.getAppWidgetIds(
            ComponentName(context, ClockWidgetProvider::class.java),
        )
        if (widgetIds.isEmpty()) return

        val (targetDate, record) = repository.getActiveWidgetRecord(nowMillis)
        val views = buildRemoteViews(context, targetDate, record)
        widgetIds.forEach { widgetId ->
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }

    private fun buildRemoteViews(
        context: Context,
        date: LocalDate,
        record: AttendanceRecord?,
    ): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_clock)
        val isTwelveHour = record?.isTwelveHour == true

        views.setTextViewText(R.id.tv_widget_date, ClockRules.formatDateWithWeekday(date))
        views.setTextViewText(
            R.id.tv_widget_badge,
            context.getString(
                if (isTwelveHour) R.string.widget_badge_twelve else R.string.widget_badge_standard,
            ),
        )
        views.setInt(
            R.id.tv_widget_badge,
            "setBackgroundResource",
            if (isTwelveHour) R.drawable.bg_badge_twelve else R.drawable.bg_badge_standard,
        )
        views.setTextColor(
            R.id.tv_widget_badge,
            context.getColor(
                if (isTwelveHour) R.color.widget_badge_twelve_text else R.color.widget_badge_standard_text,
            ),
        )
        views.setInt(R.id.btn_widget_punch, "setBackgroundResource", R.drawable.bg_btn_punch)

        val openAppPendingIntent = createOpenAppPendingIntent(context)
        views.setOnClickPendingIntent(R.id.btn_widget_open_app, openAppPendingIntent)

        val clockInMillis = record?.clockInMillis
        if (record == null || clockInMillis == null) {
            val requiredHours = ClockRules.requiredHours(record?.isTwelveHour == true)
            views.setTextViewText(
                R.id.tv_widget_primary,
                context.getString(R.string.widget_primary_clock_in),
            )
            views.setTextViewText(
                R.id.tv_widget_subtitle,
                context.getString(R.string.widget_subtitle_clock_in, requiredHours),
            )
            views.setTextViewText(
                R.id.btn_widget_punch,
                context.getString(R.string.widget_action_clock_in),
            )
            views.setTextColor(R.id.tv_widget_primary, context.getColor(R.color.widget_text_primary))
            bindPunchActions(views, context)
            return views
        }

        val actualClockOutMillis = record.actualClockOutMillis
        if (actualClockOutMillis == null) {
            val expectedOutMillis = ClockRules.expectedClockOutMillis(clockInMillis, record.isTwelveHour)
            val expectedOutText = ClockRules.formatClockOutWithDayOffset(record.date, expectedOutMillis)
            views.setTextViewText(
                R.id.tv_widget_primary,
                context.getString(R.string.widget_primary_clock_out, expectedOutText),
            )
            views.setTextViewText(
                R.id.tv_widget_subtitle,
                context.getString(
                    R.string.widget_subtitle_clocked_in,
                    ClockRules.formatTime(clockInMillis),
                ),
            )
            views.setTextViewText(
                R.id.btn_widget_punch,
                context.getString(R.string.widget_action_clock_out),
            )
            views.setTextColor(R.id.tv_widget_primary, context.getColor(R.color.widget_accent))
            bindPunchActions(views, context)
            return views
        }

        val actualOutText = ClockRules.formatClockOutWithDayOffset(record.date, actualClockOutMillis)
        views.setTextViewText(
            R.id.tv_widget_primary,
            context.getString(R.string.widget_primary_completed, actualOutText),
        )
        views.setTextViewText(
            R.id.tv_widget_subtitle,
            context.getString(
                R.string.widget_subtitle_completed,
                ClockRules.formatTime(clockInMillis),
                ClockRules.formatDuration(clockInMillis, actualClockOutMillis),
            ),
        )
        views.setTextViewText(
            R.id.btn_widget_punch,
            context.getString(R.string.widget_action_details),
        )
        views.setTextColor(R.id.tv_widget_primary, context.getColor(R.color.widget_text_completed))
        views.setOnClickPendingIntent(R.id.widget_root, openAppPendingIntent)
        views.setOnClickPendingIntent(R.id.btn_widget_punch, openAppPendingIntent)
        return views
    }

    private fun bindPunchActions(views: RemoteViews, context: Context) {
        val punchPendingIntent = createPunchPendingIntent(context)
        views.setOnClickPendingIntent(R.id.widget_root, punchPendingIntent)
        views.setOnClickPendingIntent(R.id.btn_widget_punch, punchPendingIntent)
    }

    private fun createOpenAppPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun createPunchPendingIntent(context: Context): PendingIntent {
        val intent = Intent(ClockRules.ACTION_WIDGET_PUNCH).apply {
            setClass(context, ClockWidgetProvider::class.java)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_WIDGET_PUNCH,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun buildToastMessage(context: Context, outcome: WidgetClickOutcome): String = when (outcome) {
        is WidgetClickOutcome.ClockedIn -> context.getString(
            R.string.toast_clocked_in,
            ClockRules.formatClockOutWithDayOffset(outcome.record.date, outcome.expectedOutMillis),
        )

        is WidgetClickOutcome.ClockedOut -> context.getString(R.string.toast_clocked_out)
        is WidgetClickOutcome.IgnoredMisclick -> context.getString(R.string.toast_ignored_misclick)
        is WidgetClickOutcome.AlreadyCompleted -> context.getString(R.string.toast_already_completed)
        else -> context.getString(R.string.toast_already_completed)
    }

    companion object {
        private const val TAG = "ClockWidgetProvider"
        private const val REQUEST_CODE_OPEN_APP = 1001
        private const val REQUEST_CODE_WIDGET_PUNCH = 1002
    }
}
