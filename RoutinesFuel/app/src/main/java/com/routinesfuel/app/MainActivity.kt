package com.routinesfuel.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.load(this)
        Alarms.channels(this)
        Alarms.scheduleAll(this)
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 1)
        }
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Teal,
                    secondary = Gold,
                    background = Ground,
                    surface = Color.White
                )
            ) {
                App()
            }
        }
    }
}

sealed class Screen {
    object Today : Screen()
    object Upcoming : Screen()
    object Vehicles : Screen()
    object Documents : Screen()
    object DriverProfile : Screen()
    data class EditRoutine(val id: String?) : Screen()
    data class RoutineDetail(val id: String) : Screen()
    data class EditVehicle(val id: String?) : Screen()
    data class Report(val id: String) : Screen()
    data class AddCost(val vehicleId: String) : Screen()
}

@Composable
fun App() {
    val stack = remember { mutableStateListOf<Screen>(Screen.Today) }
    val go: (Screen) -> Unit = { stack.add(it) }
    val back: () -> Unit = { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    val tab: (Screen) -> Unit = {
        stack.clear()
        stack.add(it)
    }
    BackHandler(enabled = stack.size > 1) { back() }
    val cur: Screen = if (stack.isEmpty()) Screen.Today else stack[stack.lastIndex]
    val root: Screen = if (stack.isEmpty()) Screen.Today else stack[0]

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = root == Screen.Today,
                    onClick = { tab(Screen.Today) },
                    icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                    label = { Text("Today") }
                )
                NavigationBarItem(
                    selected = root == Screen.Upcoming,
                    onClick = { tab(Screen.Upcoming) },
                    icon = { Icon(Icons.Filled.DateRange, contentDescription = null) },
                    label = { Text("Upcoming") }
                )
                NavigationBarItem(
                    selected = root == Screen.Vehicles,
                    onClick = { tab(Screen.Vehicles) },
                    icon = { Icon(Icons.Filled.Build, contentDescription = null) },
                    label = { Text("Vehicles") }
                )
            }
        }
    ) { pad ->
        Box(modifier = Modifier.padding(pad)) {
            when (cur) {
                is Screen.Today -> TodayScreen(go)
                is Screen.Upcoming -> UpcomingScreen(go)
                is Screen.Vehicles -> VehiclesScreen(go)
                is Screen.Documents -> DocumentsScreen(back)
                is Screen.DriverProfile -> DriverScreen(back)
                is Screen.EditRoutine -> EditRoutineScreen(cur.id, back)
                is Screen.RoutineDetail -> RoutineDetailScreen(cur.id, go, back)
                is Screen.EditVehicle -> EditVehicleScreen(cur.id, back)
                is Screen.Report -> ReportScreen(cur.id, go, back)
                is Screen.AddCost -> AddCostScreen(cur.vehicleId, back)
            }
        }
    }
}
