package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.WorkoutDatabase
import com.example.data.WorkoutHistory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

class WorkoutWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        for (appWidgetId in appWidgetIds) {
            updateAppWidget(context, appWidgetManager, appWidgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // If we receive a custom update trigger or a workout was logged, we update all widgets
        if (intent.action == "com.example.ACTION_WORKOUT_LOGGED") {
            val appWidgetManager = AppWidgetManager.getInstance(context)
            val thisWidget = ComponentName(context, WorkoutWidget::class.java)
            val appWidgetIds = appWidgetManager.getAppWidgetIds(thisWidget)
            onUpdate(context, appWidgetManager, appWidgetIds)
        }
    }

    private fun updateAppWidget(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int) {
        val views = RemoteViews(context.packageName, R.layout.workout_widget)

        // Set pending intent to launch MainActivity
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            putExtra("LAUNCH_WORKOUT_NOW", true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_button_launch, pendingIntent)

        // Fetch stats asynchronously
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = WorkoutDatabase.getDatabase(context)
                val histories = db.workoutHistoryDao().getHistoryFlow().first()
                val streak = calculateStreak(histories, context)
                val workoutsToday = countWorkoutsToday(histories)

                // Update text views
                views.setTextViewText(R.id.widget_streak, "Стрик: $streak ${getDaysWord(streak)}")
                if (workoutsToday > 0) {
                    views.setTextViewText(R.id.widget_today_status, "Сегодня тренировка выполнена! ✅")
                } else {
                    views.setTextViewText(R.id.widget_today_status, "Сегодня тренировок еще не было")
                }

                appWidgetManager.updateAppWidget(appWidgetId, views)
            } catch (e: Exception) {
                // Fallback in case of errors
                views.setTextViewText(R.id.widget_streak, "Стрик: --")
                views.setTextViewText(R.id.widget_today_status, "Запустите приложение")
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }
    }

    companion object {
        fun triggerUpdate(context: Context) {
            val intent = Intent(context, WorkoutWidget::class.java).apply {
                action = "com.example.ACTION_WORKOUT_LOGGED"
            }
            context.sendBroadcast(intent)
        }

        fun calculateStreak(historyList: List<WorkoutHistory>, context: Context? = null): Int {
            if (historyList.isEmpty()) return 0

            // Extract unique dates as local date strings (yyyy-MM-dd) to handle same-day workouts
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val workedOutDates = historyList.map { sdf.format(Date(it.date)) }.toSet()

            // Load custom training days if context is provided
            val trainingDays: Set<Int> = if (context != null) {
                val profilePrefs = context.getSharedPreferences("fitplanner_profile", Context.MODE_PRIVATE)
                profilePrefs.getStringSet("training_days_of_week", setOf("1", "2", "3", "4", "5", "6", "7"))
                    ?.map { it.toInt() }?.toSet() ?: setOf(1, 2, 3, 4, 5, 6, 7)
            } else {
                setOf(1, 2, 3, 4, 5, 6, 7)
            }

            var currentStreak = 0
            val checkCalendar = Calendar.getInstance() // Start from today
            val todayStr = sdf.format(Date())

            while (true) {
                val dateStr = sdf.format(checkCalendar.time)
                val dayOfWeek = checkCalendar.get(Calendar.DAY_OF_WEEK)

                if (workedOutDates.contains(dateStr)) {
                    currentStreak++
                    checkCalendar.add(Calendar.DAY_OF_YEAR, -1) // go to previous day
                } else {
                    val isToday = todayStr == dateStr
                    if (isToday) {
                        // If they haven't worked out yet today, we don't break the streak, we just check yesterday
                        checkCalendar.add(Calendar.DAY_OF_YEAR, -1)
                    } else {
                        // For past days: did they miss a planned training day?
                        if (trainingDays.contains(dayOfWeek)) {
                            // Yes, they missed a training day, streak is broken!
                            break
                        } else {
                            // It's a rest day, keep checking previous days
                            checkCalendar.add(Calendar.DAY_OF_YEAR, -1)
                        }
                    }
                }

                // Safety brake to avoid infinite loop (e.g. going back more than 1000 days or past first workout)
                if (currentStreak > historyList.size + 365) {
                    break
                }
            }

            return currentStreak
        }

        private fun countWorkoutsToday(historyList: List<WorkoutHistory>): Int {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val todayStr = sdf.format(Date())
            return historyList.count { sdf.format(Date(it.date)) == todayStr }
        }

        private fun getDaysWord(count: Int): String {
            val remainder10 = count % 10
            val remainder100 = count % 100
            return when {
                remainder100 in 11..19 -> "дней"
                remainder10 == 1 -> "день"
                remainder10 in 2..4 -> "дня"
                else -> "дней"
            }
        }
    }
}
