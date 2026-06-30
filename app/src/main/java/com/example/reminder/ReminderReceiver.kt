package com.example.reminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "fit_planner_reminders"

        // Create channel for Android 8.0+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Напоминания о тренировках",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Канал для напоминания пользователю о запланированных тренировках"
                enableLights(true)
                enableVibration(true)
            }
            notificationManager.createNotificationChannel(channel)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            1,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val workoutName = intent.getStringExtra("workout_name")
        val title: String
        val message: String

        if (workoutName != null) {
            title = "Запланированная тренировка 🏋️‍♂️"
            message = "Сегодня по расписанию: \"$workoutName\". Самое время для продуктивного занятия!"
        } else {
            // Random motivational text
            val titles = listOf(
                "Время для тренировки! 💪",
                "Пора попотеть! 🔥",
                "Прогресс ждет тебя 📈",
                "Не пропускай день! 🎯"
            )
            val messages = listOf(
                "Твое тело способно на большее, заходи в FitPlanner!",
                "Сделай еще один шаг к своей идеальной форме прямо сейчас.",
                "Сегодня отличный день для достижения нового личного рекорда!",
                "Всего 30-40 минут тренировки подарят заряд энергии на весь день!"
            )

            val randomIndex = (titles.indices).random()
            title = titles[randomIndex]
            message = messages[randomIndex]
        }

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm) // System alarm icon as fallback
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        notificationManager.notify(101, builder.build())
    }
}
