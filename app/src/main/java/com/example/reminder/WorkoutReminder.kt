package com.example.reminder

import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class WorkoutReminder(
    val id: String,
    val workoutId: Int,
    val workoutName: String,
    val year: Int,
    val month: Int,
    val day: Int,
    val hour: Int,
    val minute: Int,
    val isEnabled: Boolean = true,
    val remindOneHourBefore: Boolean = true
)
