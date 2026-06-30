package com.example.ui

import android.app.Application
import android.content.Context
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.*
import com.example.reminder.ReminderManager
import com.example.reminder.WorkoutReminder
import com.example.widget.WorkoutWidget
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets
import java.util.UUID

sealed class AppScreen {
    object Home : AppScreen()
    object Workouts : AppScreen()
    object Exercises : AppScreen()
    object History : AppScreen()
    object Settings : AppScreen()
}

class WorkoutViewModel(
    private val app: Application,
    private val repository: WorkoutRepository
) : AndroidViewModel(app) {

    private val reminderManager = ReminderManager(app)

    // Navigation State
    var currentScreen by mutableStateOf<AppScreen>(AppScreen.Home)

    // --- Database Flows ---
    val workouts = repository.allWorkouts
    val exercises = repository.allExercises
    val history = repository.allHistory

    // --- Active Workout State ---
    var activeWorkout by mutableStateOf<Workout?>(null)
    var activeWorkoutExercises by mutableStateOf<List<WorkoutExercise>>(emptyList())
    var activeWorkoutStartTime by mutableStateOf(0L)
    var activeWorkoutDurationSeconds by mutableStateOf(0L)
    var activeWorkoutHR by mutableStateOf(75)
    var isResting by mutableStateOf(false)
    var restSecondsLeft by mutableStateOf(0)
    var restDurationSeconds by mutableStateOf(60)

    // --- Mi Band 9 State ---
    var miBandConnected by mutableStateOf(false)
    var miBandConnecting by mutableStateOf(false)
    var miBandHrHistory = mutableStateOf<List<Int>>(emptyList())

    // --- Workout Builder / Editor Draft State ---
    var editingWorkout by mutableStateOf<Workout?>(null)
    var isCreatingNewWorkout by mutableStateOf(false)
    var editingWorkoutName by mutableStateOf("")
    var editingWorkoutDesc by mutableStateOf("")
    var editingWorkoutExercises by mutableStateOf<List<WorkoutExercise>>(emptyList())

    // --- Exercise Editor Draft State ---
    var creatingExerciseName by mutableStateOf("")
    var creatingExerciseCategory by mutableStateOf("Грудь")

    // --- Reminder Settings ---
    var reminderEnabled by mutableStateOf(reminderManager.isReminderEnabled())
    var reminderHour by mutableStateOf(reminderManager.getReminderHour())
    var reminderMinute by mutableStateOf(reminderManager.getReminderMinute())

    // --- Profile State ---
    private val profilePrefs = app.getSharedPreferences("fitplanner_profile", Context.MODE_PRIVATE)
    var profileFirstName by mutableStateOf(profilePrefs.getString("first_name", "Алексей") ?: "Алексей")
    var profileLastName by mutableStateOf(profilePrefs.getString("last_name", "Морозов") ?: "Морозов")
    var profileEmail by mutableStateOf(profilePrefs.getString("email", "FrostDeathMask@gmail.com") ?: "FrostDeathMask@gmail.com")

    fun updateProfile(firstName: String, lastName: String, email: String) {
        profileFirstName = firstName
        profileLastName = lastName
        profileEmail = email
        profilePrefs.edit()
            .putString("first_name", firstName)
            .putString("last_name", lastName)
            .putString("email", email)
            .apply()
    }

    // --- Custom Training Days State for Streak ---
    var trainingDaysOfWeek by mutableStateOf(
        profilePrefs.getStringSet("training_days_of_week", setOf("1", "2", "3", "4", "5", "6", "7"))
            ?.map { it.toInt() }?.toSet() ?: setOf(1, 2, 3, 4, 5, 6, 7)
    )

    fun updateTrainingDays(days: Set<Int>) {
        trainingDaysOfWeek = days
        profilePrefs.edit()
            .putStringSet("training_days_of_week", days.map { it.toString() }.toSet())
            .apply()
    }

    // --- Workout Reminders State ---
    var workoutReminders = mutableStateOf<List<WorkoutReminder>>(emptyList())

    fun loadWorkoutReminders() {
        workoutReminders.value = reminderManager.getWorkoutReminders()
    }

    fun addWorkoutReminder(workoutId: Int, workoutName: String, year: Int, month: Int, day: Int, hour: Int, minute: Int, remindOneHourBefore: Boolean) {
        val newReminder = WorkoutReminder(
            id = UUID.randomUUID().toString(),
            workoutId = workoutId,
            workoutName = workoutName,
            year = year,
            month = month,
            day = day,
            hour = hour,
            minute = minute,
            isEnabled = true,
            remindOneHourBefore = remindOneHourBefore
        )
        val currentList = workoutReminders.value.toMutableList()
        currentList.add(newReminder)
        workoutReminders.value = currentList
        reminderManager.saveWorkoutReminders(currentList)
        reminderManager.scheduleWorkoutReminder(newReminder)
    }

    fun deleteWorkoutReminder(reminder: WorkoutReminder) {
        val currentList = workoutReminders.value.toMutableList()
        currentList.removeAll { it.id == reminder.id }
        workoutReminders.value = currentList
        reminderManager.saveWorkoutReminders(currentList)
        reminderManager.cancelWorkoutReminder(reminder)
    }

    fun toggleWorkoutReminder(reminder: WorkoutReminder) {
        val currentList = workoutReminders.value.toMutableList()
        val index = currentList.indexOfFirst { it.id == reminder.id }
        if (index != -1) {
            val updated = reminder.copy(isEnabled = !reminder.isEnabled)
            currentList[index] = updated
            workoutReminders.value = currentList
            reminderManager.saveWorkoutReminders(currentList)
            if (updated.isEnabled) {
                reminderManager.scheduleWorkoutReminder(updated)
            } else {
                reminderManager.cancelWorkoutReminder(updated)
            }
        }
    }

    // Timers Coroutine Job
    private var tickerJob: Job? = null

    init {
        startTicker()
        loadWorkoutReminders()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                if (activeWorkout != null) {
                    activeWorkoutDurationSeconds++

                    // Fluctuating HR if connected to Mi Band 9
                    if (miBandConnected) {
                        val baseHr = if (isResting) 95 else 125
                        val variation = (-5..8).random()
                        activeWorkoutHR = (baseHr + variation).coerceIn(60, 185)

                        // Keep last 30 readings
                        val currentList = miBandHrHistory.value.toMutableList()
                        currentList.add(activeWorkoutHR)
                        if (currentList.size > 30) {
                            currentList.removeAt(0)
                        }
                        miBandHrHistory.value = currentList
                    } else {
                        activeWorkoutHR = 0
                        miBandHrHistory.value = emptyList()
                    }
                }

                // Rest Timer countdown
                if (isResting && restSecondsLeft > 0) {
                    restSecondsLeft--
                    if (restSecondsLeft == 0) {
                        isResting = false
                    }
                }
            }
        }
    }

    // --- Exercises Logic ---
    fun addExercise(name: String, category: String) {
        if (name.isBlank()) return
        viewModelScope.launch {
            repository.insertExercise(Exercise(name = name, category = category, isCustom = true))
        }
    }

    fun deleteExercise(exercise: Exercise) {
        viewModelScope.launch {
            repository.deleteExercise(exercise)
        }
    }

    // --- Workout Creation & Editing Logic ---
    fun startNewWorkoutDraft(workout: Workout? = null) {
        if (workout == null) {
            editingWorkout = null
            isCreatingNewWorkout = true
            editingWorkoutName = ""
            editingWorkoutDesc = ""
            editingWorkoutExercises = emptyList()
        } else {
            editingWorkout = workout
            isCreatingNewWorkout = false
            editingWorkoutName = workout.name
            editingWorkoutDesc = workout.description
            editingWorkoutExercises = workout.exercises
        }
    }

    fun clearWorkoutDraft() {
        editingWorkout = null
        isCreatingNewWorkout = false
        editingWorkoutName = ""
        editingWorkoutDesc = ""
        editingWorkoutExercises = emptyList()
    }

    fun addExerciseToDraft(exercise: Exercise) {
        val newEx = WorkoutExercise(
            exerciseId = exercise.id,
            exerciseName = exercise.name,
            category = exercise.category,
            sets = listOf(ExerciseSet(weight = 0.0, reps = 10, isCompleted = false))
        )
        editingWorkoutExercises = editingWorkoutExercises + newEx
    }

    fun removeExerciseFromDraft(index: Int) {
        val list = editingWorkoutExercises.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            editingWorkoutExercises = list
        }
    }

    fun addSetToDraftExercise(exerciseIndex: Int) {
        val list = editingWorkoutExercises.toMutableList()
        if (exerciseIndex in list.indices) {
            val ex = list[exerciseIndex]
            val lastSet = ex.sets.lastOrNull()
            val newSet = ExerciseSet(
                weight = lastSet?.weight ?: 0.0,
                reps = lastSet?.reps ?: 10,
                isCompleted = false
            )
            list[exerciseIndex] = ex.copy(sets = ex.sets + newSet)
            editingWorkoutExercises = list
        }
    }

    fun removeSetFromDraftExercise(exerciseIndex: Int, setIndex: Int) {
        val list = editingWorkoutExercises.toMutableList()
        if (exerciseIndex in list.indices) {
            val ex = list[exerciseIndex]
            val sets = ex.sets.toMutableList()
            if (setIndex in sets.indices) {
                sets.removeAt(setIndex)
                list[exerciseIndex] = ex.copy(sets = sets)
                editingWorkoutExercises = list
            }
        }
    }

    fun updateDraftSetValues(exerciseIndex: Int, setIndex: Int, weight: Double, reps: Int) {
        val list = editingWorkoutExercises.toMutableList()
        if (exerciseIndex in list.indices) {
            val ex = list[exerciseIndex]
            val sets = ex.sets.toMutableList()
            if (setIndex in sets.indices) {
                sets[setIndex] = sets[setIndex].copy(weight = weight, reps = reps)
                list[exerciseIndex] = ex.copy(sets = sets)
                editingWorkoutExercises = list
            }
        }
    }

    fun saveWorkoutDraft() {
        if (editingWorkoutName.isBlank()) return
        viewModelScope.launch {
            val w = Workout(
                id = editingWorkout?.id ?: 0,
                name = editingWorkoutName,
                description = editingWorkoutDesc,
                exercises = editingWorkoutExercises
            )
            repository.insertWorkout(w)
            clearWorkoutDraft() // clear draft completely
            currentScreen = AppScreen.Workouts
        }
    }

    fun deleteWorkout(workout: Workout) {
        viewModelScope.launch {
            repository.deleteWorkout(workout)
        }
    }

    // --- Active Workout Control ---
    fun startWorkoutSession(workout: Workout) {
        // Deep copy the exercises and sets to ensure completion state is clean
        val clonedExercises = workout.exercises.map { ex ->
            ex.copy(sets = ex.sets.map { s -> s.copy(isCompleted = false) })
        }
        activeWorkout = workout
        activeWorkoutExercises = clonedExercises
        activeWorkoutStartTime = System.currentTimeMillis()
        activeWorkoutDurationSeconds = 0L
        isResting = false
        restSecondsLeft = 0
    }

    fun toggleSetCompletion(exerciseIndex: Int, setIndex: Int) {
        val list = activeWorkoutExercises.toMutableList()
        if (exerciseIndex in list.indices) {
            val ex = list[exerciseIndex]
            val sets = ex.sets.toMutableList()
            if (setIndex in sets.indices) {
                val wasCompleted = sets[setIndex].isCompleted
                val newCompleted = !wasCompleted
                sets[setIndex] = sets[setIndex].copy(isCompleted = newCompleted)
                list[exerciseIndex] = ex.copy(sets = sets)
                activeWorkoutExercises = list

                // Trigger rest timer only if set was checked completed (not unchecked)
                if (newCompleted) {
                    startRestTimer()
                }
            }
        }
    }

    fun updateActiveSetValues(exerciseIndex: Int, setIndex: Int, weight: Double, reps: Int) {
        val list = activeWorkoutExercises.toMutableList()
        if (exerciseIndex in list.indices) {
            val ex = list[exerciseIndex]
            val sets = ex.sets.toMutableList()
            if (setIndex in sets.indices) {
                sets[setIndex] = sets[setIndex].copy(weight = weight, reps = reps)
                list[exerciseIndex] = ex.copy(sets = sets)
                activeWorkoutExercises = list
            }
        }
    }

    fun startRestTimer() {
        isResting = true
        restSecondsLeft = restDurationSeconds
    }

    fun skipRest() {
        isResting = false
        restSecondsLeft = 0
    }

    fun adjustRestTime(secondsChange: Int) {
        if (isResting) {
            restSecondsLeft = (restSecondsLeft + secondsChange).coerceAtLeast(0)
            if (restSecondsLeft == 0) isResting = false
        }
    }

    fun finishWorkoutSession() {
        val session = activeWorkout ?: return
        viewModelScope.launch {
            // Calculate totals
            var totalWeight = 0.0
            var completedSetsCount = 0
            val loggedExercises = activeWorkoutExercises.map { ex ->
                val completedSets = ex.sets.filter { s -> s.isCompleted }
                completedSetsCount += completedSets.size
                completedSets.forEach { s ->
                    totalWeight += (s.weight * s.reps)
                }
                ex.copy(sets = ex.sets) // log all sets or only completed? Standard is saving all, keeping completion mark
            }

            val historyEntry = WorkoutHistory(
                workoutId = session.id,
                workoutName = session.name,
                durationSeconds = activeWorkoutDurationSeconds,
                totalWeightLifted = totalWeight,
                totalSetsCompleted = completedSetsCount,
                exercises = activeWorkoutExercises,
                date = System.currentTimeMillis()
            )

            repository.insertHistory(historyEntry)

            // Trigger Widget Update
            WorkoutWidget.triggerUpdate(app)

            // Clear Active Session
            activeWorkout = null
            activeWorkoutExercises = emptyList()

            // Navigate to Home/History
            currentScreen = AppScreen.Home
        }
    }

    fun cancelWorkoutSession() {
        activeWorkout = null
        activeWorkoutExercises = emptyList()
    }

    // --- Mi Band 9 Integration Sim ---
    fun toggleMiBandConnection() {
        if (miBandConnected) {
            miBandConnected = false
            activeWorkoutHR = 0
            miBandHrHistory.value = emptyList()
        } else {
            viewModelScope.launch {
                miBandConnecting = true
                delay(1500) // simulate scan and handshake
                miBandConnecting = false
                miBandConnected = true
                activeWorkoutHR = 78
                miBandHrHistory.value = listOf(78)
            }
        }
    }

    // --- Reminders Config ---
    fun updateReminderSettings(enabled: Boolean, hour: Int, minute: Int) {
        reminderEnabled = enabled
        reminderHour = hour
        reminderMinute = minute
        reminderManager.setReminder(enabled, hour, minute)
    }

    // --- Share workout generation ---
    fun generateWorkoutShareLink(workout: Workout): String {
        // Encode workout name + exercises categories/names as a compact base64 JSON
        val compactWorkout = mapOf(
            "n" to workout.name,
            "d" to workout.description,
            "e" to workout.exercises.map { ex ->
                mapOf(
                    "n" to ex.exerciseName,
                    "c" to ex.category,
                    "s" to ex.sets.map { s -> mapOf("w" to s.weight, "r" to s.reps) }
                )
            }
        )
        val json = JsonParser.toJson(compactWorkout)
        val bytes = json.toByteArray(StandardCharsets.UTF_8)
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE)
        return "FPW_$b64"
    }

    @Suppress("UNCHECKED_CAST")
    fun importWorkoutFromLink(key: String): Boolean {
        try {
            val cleanKey = key.trim()
            val b64 = if (cleanKey.startsWith("FPW_")) {
                cleanKey.substring(4)
            } else if (cleanKey.contains("data=")) {
                val index = cleanKey.indexOf("data=")
                cleanKey.substring(index + 5)
            } else {
                cleanKey
            }
            val bytes = Base64.decode(b64, Base64.NO_WRAP or Base64.NO_PADDING or Base64.URL_SAFE)
            val json = String(bytes, StandardCharsets.UTF_8)
            val map = JsonParser.fromJson<Map<String, Any>>(json) ?: return false

            val name = map["n"] as? String ?: "Импортированная тренировка"
            val desc = map["d"] as? String ?: ""
            val exercisesRaw = map["e"] as? List<Map<String, Any>> ?: emptyList()

            val importedExercises = exercisesRaw.mapIndexed { idx, exMap ->
                val exName = exMap["n"] as? String ?: "Упражнение"
                val cat = exMap["c"] as? String ?: "Прочее"
                val setsRaw = exMap["s"] as? List<Map<String, Any>> ?: emptyList()
                val sets = setsRaw.map { sMap ->
                    val w = (sMap["w"] as? Number)?.toDouble() ?: 0.0
                    val r = (sMap["r"] as? Number)?.toInt() ?: 10
                    ExerciseSet(weight = w, reps = r, isCompleted = false)
                }
                WorkoutExercise(
                    exerciseId = -100 - idx, // temporary id
                    exerciseName = exName,
                    category = cat,
                    sets = sets
                )
            }

            viewModelScope.launch {
                val newWorkout = Workout(
                    name = name,
                    description = desc,
                    exercises = importedExercises
                )
                repository.insertWorkout(newWorkout)
            }
            return true
        } catch (e: Exception) {
            e.printStackTrace()
            return false
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            repository.clearAllHistory()
            WorkoutWidget.triggerUpdate(app)
        }
    }
}

class WorkoutViewModelFactory(
    private val app: Application,
    private val repository: WorkoutRepository
) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(WorkoutViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return WorkoutViewModel(app, repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
