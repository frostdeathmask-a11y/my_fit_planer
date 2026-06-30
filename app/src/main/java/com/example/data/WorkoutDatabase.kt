package com.example.data

import android.content.Context
import androidx.room.*
import androidx.sqlite.db.SupportSQLiteDatabase
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.flow.Flow

// --- Core Models ---

data class ExerciseSet(
    val id: String = java.util.UUID.randomUUID().toString(),
    var weight: Double = 0.0,
    var reps: Int = 0,
    var isCompleted: Boolean = false
)

data class WorkoutExercise(
    val exerciseId: Int,
    val exerciseName: String,
    val category: String,
    val sets: List<ExerciseSet> = emptyList()
)

@Entity(tableName = "exercises")
data class Exercise(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val category: String, // e.g. "Грудь", "Спина", "Ноги", "Плечи", "Руки", "Пресс"
    val isCustom: Boolean = false
)

@Entity(tableName = "workouts")
data class Workout(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val description: String = "",
    val exercises: List<WorkoutExercise> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "workout_history")
data class WorkoutHistory(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val workoutId: Int,
    val workoutName: String,
    val date: Long = System.currentTimeMillis(),
    val durationSeconds: Long,
    val totalWeightLifted: Double,
    val totalSetsCompleted: Int,
    val exercises: List<WorkoutExercise> = emptyList()
)

// --- Moshi JSON Type Parser ---

object JsonParser {
    val moshi: Moshi = Moshi.Builder()
        .add(KotlinJsonAdapterFactory())
        .build()

    inline fun <reified T> toJson(value: T): String {
        return moshi.adapter(T::class.java).toJson(value)
    }

    inline fun <reified T> fromJson(json: String): T? {
        return try {
            moshi.adapter(T::class.java).fromJson(json)
        } catch (e: Exception) {
            null
        }
    }

    fun <T> listToJson(list: List<T>, type: Class<T>): String {
        val listType = Types.newParameterizedType(List::class.java, type)
        return moshi.adapter<List<T>>(listType).toJson(list)
    }

    fun <T> listFromJson(json: String, type: Class<T>): List<T>? {
        return try {
            val listType = Types.newParameterizedType(List::class.java, type)
            moshi.adapter<List<T>>(listType).fromJson(json)
        } catch (e: Exception) {
            emptyList()
        }
    }
}

// --- Room Type Converters ---

class Converters {
    @TypeConverter
    fun fromWorkoutExerciseList(value: List<WorkoutExercise>?): String {
        return if (value == null) "[]" else JsonParser.listToJson(value, WorkoutExercise::class.java)
    }

    @TypeConverter
    fun toWorkoutExerciseList(value: String?): List<WorkoutExercise> {
        if (value.isNullOrEmpty()) return emptyList()
        return JsonParser.listFromJson(value, WorkoutExercise::class.java) ?: emptyList()
    }
}

// --- DAOs ---

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises ORDER BY name ASC")
    fun getAllExercisesFlow(): Flow<List<Exercise>>

    @Query("SELECT * FROM exercises ORDER BY name ASC")
    suspend fun getAllExercises(): List<Exercise>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExercise(exercise: Exercise): Long

    @Delete
    suspend fun deleteExercise(exercise: Exercise)
}

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workouts ORDER BY createdAt DESC")
    fun getAllWorkoutsFlow(): Flow<List<Workout>>

    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun getWorkoutById(id: Int): Workout?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWorkout(workout: Workout): Long

    @Delete
    suspend fun deleteWorkout(workout: Workout)
}

@Dao
interface WorkoutHistoryDao {
    @Query("SELECT * FROM workout_history ORDER BY date DESC")
    fun getHistoryFlow(): Flow<List<WorkoutHistory>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: WorkoutHistory): Long

    @Delete
    suspend fun deleteHistory(history: WorkoutHistory)

    @Query("DELETE FROM workout_history")
    suspend fun clearAllHistory()
}

// --- Database Holder ---

@Database(
    entities = [Exercise::class, Workout::class, WorkoutHistory::class],
    version = 1,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class WorkoutDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun workoutHistoryDao(): WorkoutHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: WorkoutDatabase? = null

        fun getDatabase(context: Context): WorkoutDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    WorkoutDatabase::class.java,
                    "workout_database"
                )
                .addCallback(object : RoomDatabase.Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        // Pre-populate standard exercise database in Russian as requested
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Жим штанги лежа', 'Грудь', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Приседания со штангой', 'Ноги', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Становая тяга', 'Спина', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Подтягивания', 'Спина', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Армейский жим', 'Плечи', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Подъем штанги на бицепс', 'Руки', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Отжимания на брусьях', 'Руки', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Скручивания на пресс', 'Пресс', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Разведение гантелей в стороны', 'Плечи', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Выпады с гантелями', 'Ноги', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Тяга верхнего блока', 'Спина', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Жим гантелей лежа', 'Грудь', 0)")
                        db.execSQL("INSERT INTO exercises (name, category, isCustom) VALUES ('Планка классическая', 'Пресс', 0)")
                    }
                })
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
