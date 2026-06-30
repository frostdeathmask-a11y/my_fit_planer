package com.example

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModelProvider
import com.example.data.WorkoutDatabase
import com.example.data.WorkoutRepository
import com.example.ui.AppScreen
import com.example.ui.WorkoutViewModel
import com.example.ui.WorkoutViewModelFactory
import com.example.ui.screens.*
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    private lateinit var viewModel: WorkoutViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Initialize Data Layer
        val database = WorkoutDatabase.getDatabase(this)
        val repository = WorkoutRepository(
            database.exerciseDao(),
            database.workoutDao(),
            database.workoutHistoryDao()
        )

        // Initialize ViewModel via factory
        viewModel = ViewModelProvider(
            this,
            WorkoutViewModelFactory(application, repository)
        )[WorkoutViewModel::class.java]

        // Handle intent triggers (Deep link sharing and Widget quick starts)
        handleIncomingIntent(intent)

        // Request notification permission for Android 13+
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 101)
        }

        setContent {
            MyApplicationTheme {
                MainContent(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return

        // 1. Widget Launch trigger
        val launchWorkoutNow = intent.getBooleanExtra("LAUNCH_WORKOUT_NOW", false)
        if (launchWorkoutNow) {
            viewModel.currentScreen = AppScreen.Workouts
            Toast.makeText(this, "Выберите тренировку для запуска!", Toast.LENGTH_SHORT).show()
        }

        // 2. Share Import Deep Link trigger
        val dataString = intent.dataString
        if (dataString != null && dataString.contains("fitplanner.app/import")) {
            val success = viewModel.importWorkoutFromLink(dataString)
            if (success) {
                viewModel.currentScreen = AppScreen.Workouts
                Toast.makeText(this, "💪 Тренировка успешно импортирована!", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(this, "❌ Ошибка при импорте тренировки", Toast.LENGTH_SHORT).show()
            }
        }
    }
}

@Composable
fun MainContent(viewModel: WorkoutViewModel) {
    if (viewModel.activeWorkout != null) {
        // Active workout fullscreen mode
        Scaffold(
            modifier = Modifier.fillMaxSize()
        ) { innerPadding ->
            ActiveWorkoutScreen(
                viewModel = viewModel,
                modifier = Modifier.padding(innerPadding)
            )
        }
    } else {
        // Standard Tab navigation mode
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            bottomBar = {
                BottomNavigationBar(
                    currentScreen = viewModel.currentScreen,
                    onNavigate = { screen -> viewModel.currentScreen = screen }
                )
            }
        ) { innerPadding ->
            val contentModifier = Modifier.padding(innerPadding)
            when (viewModel.currentScreen) {
                is AppScreen.Home -> HomeScreen(viewModel = viewModel, modifier = contentModifier)
                is AppScreen.Workouts -> WorkoutsScreen(viewModel = viewModel, modifier = contentModifier)
                is AppScreen.Exercises -> ExercisesScreen(viewModel = viewModel, modifier = contentModifier)
                is AppScreen.History -> HistoryScreen(viewModel = viewModel, modifier = contentModifier)
                is AppScreen.Settings -> SettingsScreen(viewModel = viewModel, modifier = contentModifier)
            }
        }
    }
}

@Composable
fun BottomNavigationBar(
    currentScreen: AppScreen,
    onNavigate: (AppScreen) -> Unit
) {
    NavigationBar(
        containerColor = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 2.dp,
        modifier = Modifier.testTag("bottom_nav_bar")
    ) {
        val selectedColor = MaterialTheme.colorScheme.primary
        val unselectedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
        val indicatorColor = MaterialTheme.colorScheme.secondary
        val onIndicatorColor = MaterialTheme.colorScheme.onSecondary

        // 1. Home
        NavigationBarItem(
            selected = currentScreen is AppScreen.Home,
            onClick = { onNavigate(AppScreen.Home) },
            icon = { Icon(imageVector = Icons.Default.Home, contentDescription = "Home", modifier = Modifier.size(24.dp)) },
            label = { Text("Главная", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = onIndicatorColor,
                selectedTextColor = selectedColor,
                indicatorColor = indicatorColor,
                unselectedIconColor = unselectedColor,
                unselectedTextColor = unselectedColor
            ),
            modifier = Modifier.testTag("nav_home")
        )

        // 2. Workouts
        NavigationBarItem(
            selected = currentScreen is AppScreen.Workouts,
            onClick = { onNavigate(AppScreen.Workouts) },
            icon = { Icon(imageVector = Icons.Default.FitnessCenter, contentDescription = "Workouts", modifier = Modifier.size(24.dp)) },
            label = { Text("Тренировки", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = onIndicatorColor,
                selectedTextColor = selectedColor,
                indicatorColor = indicatorColor,
                unselectedIconColor = unselectedColor,
                unselectedTextColor = unselectedColor
            ),
            modifier = Modifier.testTag("nav_workouts")
        )

        // 3. Exercises
        NavigationBarItem(
            selected = currentScreen is AppScreen.Exercises,
            onClick = { onNavigate(AppScreen.Exercises) },
            icon = { Icon(imageVector = Icons.Default.Search, contentDescription = "Exercises", modifier = Modifier.size(24.dp)) },
            label = { Text("База упр.", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = onIndicatorColor,
                selectedTextColor = selectedColor,
                indicatorColor = indicatorColor,
                unselectedIconColor = unselectedColor,
                unselectedTextColor = unselectedColor
            ),
            modifier = Modifier.testTag("nav_exercises")
        )

        // 4. History
        NavigationBarItem(
            selected = currentScreen is AppScreen.History,
            onClick = { onNavigate(AppScreen.History) },
            icon = { Icon(imageVector = Icons.Default.History, contentDescription = "History", modifier = Modifier.size(24.dp)) },
            label = { Text("Журнал", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = onIndicatorColor,
                selectedTextColor = selectedColor,
                indicatorColor = indicatorColor,
                unselectedIconColor = unselectedColor,
                unselectedTextColor = unselectedColor
            ),
            modifier = Modifier.testTag("nav_history")
        )

        // 5. Settings
        NavigationBarItem(
            selected = currentScreen is AppScreen.Settings,
            onClick = { onNavigate(AppScreen.Settings) },
            icon = { Icon(imageVector = Icons.Default.Settings, contentDescription = "Settings", modifier = Modifier.size(24.dp)) },
            label = { Text("Настройки", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = onIndicatorColor,
                selectedTextColor = selectedColor,
                indicatorColor = indicatorColor,
                unselectedIconColor = unselectedColor,
                unselectedTextColor = unselectedColor
            ),
            modifier = Modifier.testTag("nav_settings")
        )
    }
}
