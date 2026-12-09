package com.routinesfuel.app

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color

/** A screen that something outside the interface (a notification) has asked the app to open. */
object Nav {
    val pending = mutableStateOf<Screen?>(null)
}

class MainActivity : ComponentActivity() {
    private var pendingRide: Pair<String, String>? = null

    private val askPermissions =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { _ ->
            Detect.register(this)
            val ride = pendingRide
            pendingRide = null
            if (ride != null && hasLocation()) {
                RideService.start(this, ride.first, ride.second)
                Nav.pending.value = Screen.Ride
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.load(this)
        Alarms.channels(this)
        Alarms.scheduleAll(this)

        val osm = org.osmdroid.config.Configuration.getInstance()
        osm.load(this, getSharedPreferences("osm", Context.MODE_PRIVATE))
        osm.userAgentValue = packageName

        val wanted = ArrayList<String>()
        wanted.add(Manifest.permission.ACCESS_FINE_LOCATION)
        wanted.add(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (android.os.Build.VERSION.SDK_INT >= 29) wanted.add(Manifest.permission.ACTIVITY_RECOGNITION)
        if (android.os.Build.VERSION.SDK_INT >= 33) wanted.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = wanted.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) askPermissions.launch(missing.toTypedArray()) else Detect.register(this)

        handle(intent)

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

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handle(intent)
    }

    private fun hasLocation(): Boolean =
        checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Starts recording a ride, asking for the location permission first if it is missing. */
    fun rideWith(vehicleId: String, routineId: String) {
        if (hasLocation()) {
            RideService.start(this, vehicleId, routineId)
            Nav.pending.value = Screen.Ride
        } else {
            pendingRide = Pair(vehicleId, routineId)
            askPermissions.launch(
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            )
        }
    }

    /** Acts on a tap on one of the app's notifications. */
    private fun handle(intent: Intent?) {
        if (intent == null) return
        val rideVehicle = intent.getStringExtra("rideVehicle")
        if (rideVehicle != null) {
            intent.removeExtra("rideVehicle")
            getSystemService(NotificationManager::class.java).cancel(Alarms.ASK_ID)
            rideWith(rideVehicle, "")
            return
        }
        val nav = intent.getStringExtra("nav") ?: return
        intent.removeExtra("nav")
        if (nav == "pick") {
            Nav.pending.value = Screen.PickVehicle("")
        } else if (nav == "ride") {
            Nav.pending.value = Screen.Ride
        } else if (nav == "fuel") {
            Nav.pending.value = Screen.FuelPrompt(
                intent.getStringExtra("vehicleId") ?: "",
                intent.getStringExtra("station") ?: "Fuel station",
                intent.getDoubleExtra("lat", 0.0),
                intent.getDoubleExtra("lon", 0.0)
            )
        }
    }
}

/** Called from screens to start a ride with the chosen vehicle. */
fun startRide(ctx: Context, vehicleId: String, routineId: String) {
    (ctx as? MainActivity)?.rideWith(vehicleId, routineId)
}

sealed class Screen {
    object Today : Screen()
    object Upcoming : Screen()
    object Vehicles : Screen()
    object History : Screen()
    object Documents : Screen()
    object DriverProfile : Screen()
    object Ride : Screen()
    object FuelLog : Screen()
    data class EditRoutine(val id: String?) : Screen()
    data class RoutineDetail(val id: String) : Screen()
    data class EditVehicle(val id: String?) : Screen()
    data class Report(val id: String) : Screen()
    data class AddCost(val vehicleId: String) : Screen()
    data class PickVehicle(val routineId: String) : Screen()
    data class FuelPrompt(val vehicleId: String, val station: String, val lat: Double, val lon: Double) : Screen()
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

    val pending = Nav.pending.value
    LaunchedEffect(pending) {
        if (pending != null) {
            if (stack.isNotEmpty() && stack[stack.lastIndex] is Screen.PickVehicle) stack.removeAt(stack.lastIndex)
            if (stack.isEmpty() || stack[stack.lastIndex] != pending) stack.add(pending)
            Nav.pending.value = null
        }
    }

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
                NavigationBarItem(
                    selected = root == Screen.History,
                    onClick = { tab(Screen.History) },
                    icon = { Icon(Icons.Filled.Place, contentDescription = null) },
                    label = { Text("Travel") }
                )
            }
        }
    ) { pad ->
        Box(modifier = Modifier.padding(pad)) {
            when (cur) {
                is Screen.Today -> TodayScreen(go)
                is Screen.Upcoming -> UpcomingScreen(go)
                is Screen.Vehicles -> VehiclesScreen(go)
                is Screen.History -> HistoryScreen()
                is Screen.Documents -> DocumentsScreen(back)
                is Screen.DriverProfile -> DriverScreen(back)
                is Screen.Ride -> RideScreen(back)
                is Screen.FuelLog -> FuelLogScreen(back)
                is Screen.EditRoutine -> EditRoutineScreen(cur.id, back)
                is Screen.RoutineDetail -> RoutineDetailScreen(cur.id, go, back)
                is Screen.EditVehicle -> EditVehicleScreen(cur.id, back)
                is Screen.Report -> ReportScreen(cur.id, go, back)
                is Screen.AddCost -> AddCostScreen(cur.vehicleId, back)
                is Screen.PickVehicle -> PickVehicleScreen(cur.routineId, back)
                is Screen.FuelPrompt -> FuelPromptScreen(cur.vehicleId, cur.station, cur.lat, cur.lon, back)
            }
        }
    }
}
