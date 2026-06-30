package com.example.data

import kotlinx.coroutines.flow.Flow

class WorkoutRepository(
    private val exerciseDao: ExerciseDao,
    private val workoutDao: WorkoutDao,
    private val workoutHistoryDao: WorkoutHistoryDao
) {
    val allExercises: Flow<List<Exercise>> = exerciseDao.getAllExercisesFlow()
    val allWorkouts: Flow<List<Workout>> = workoutDao.getAllWorkoutsFlow()
    val allHistory: Flow<List<WorkoutHistory>> = workoutHistoryDao.getHistoryFlow()

    suspend fun getAllExercisesList(): List<Exercise> {
        return exerciseDao.getAllExercises()
    }

    suspend fun insertExercise(exercise: Exercise): Long {
        return exerciseDao.insertExercise(exercise)
    }

    suspend fun deleteExercise(exercise: Exercise) {
        exerciseDao.deleteExercise(exercise)
    }

    suspend fun getWorkoutById(id: Int): Workout? {
        return workoutDao.getWorkoutById(id)
    }

    suspend fun insertWorkout(workout: Workout): Long {
        return workoutDao.insertWorkout(workout)
    }

    suspend fun deleteWorkout(workout: Workout) {
        workoutDao.deleteWorkout(workout)
    }

    suspend fun insertHistory(history: WorkoutHistory): Long {
        return workoutHistoryDao.insertHistory(history)
    }

    suspend fun deleteHistory(history: WorkoutHistory) {
        workoutHistoryDao.deleteHistory(history)
    }

    suspend fun clearAllHistory() {
        workoutHistoryDao.clearAllHistory()
    }
}
