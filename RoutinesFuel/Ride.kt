package com.routinesfuel.app

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import com.google.android.gms.location.ActivityRecognition
import com.google.android.gms.location.ActivityTransition
import com.google.android.gms.location.ActivityTransitionRequest
import com.google.android.gms.location.ActivityTransitionResult
import com.google.android.gms.location.DetectedActivity
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** The ride being recorded right now, if any. km is the distance covered so far in this ride. */
data class RideState(
    val vehicleId: String,
    val routineId: String,
    val start: Long,
    val startOdo: Double,
    val km: Double
)

/** Live ride data that the screens watch. */
object Live {
    val state = mutableStateOf<RideState?>(null)
    val path = mutableStateListOf<Pair<Double, Double>>()

    /** Moves the current ride to another vehicle, and puts the first vehicle's odometer back. */
    fun switchTo(ctx: Context, v: Vehicle) {
        val s = state.value ?: return
        if (s.vehicleId == v.id) return
        val old = Store.vehicles.indexOfFirst { it.id == s.vehicleId }
        if (old >= 0) Store.vehicles[old] = Store.vehicles[old].copy(odo = s.startOdo)
        state.value = s.copy(vehicleId = v.id, startOdo = v.odo)
        val now = Store.vehicles.indexOfFirst { it.id == v.id }
        if (now >= 0) Store.vehicles[now] = Store.vehicles[now].copy(odo = v.odo + s.km)
        Store.save(ctx)
    }
}

/** Kilometres per litre: worked out from fill-ups when there are at least two, otherwise the typed value. */
fun effectiveKmpl(v: Vehicle): Double {
    val fills = Store.fuels.filter { it.vehicleId == v.id }.sortedBy { it.odo }
    if (fills.size >= 2) {
        val dist = fills[fills.size - 1].odo - fills[0].odo
        val litres = fills.drop(1).sumOf { it.litres }
        if (dist > 0.0 && litres > 0.0) return dist / litres
    }
    return v.kmpl
}

/** Looks up a fuel station close to a point using OpenStreetMap data. Must not run on the main thread. */
object Stations {
    fun near(lat: Double, lon: Double): String? {
        val query = "[out:json][timeout:10];nwr(around:90,$lat,$lon)[amenity=fuel];out tags 1;"
        val url = URL("https://overpass-api.de/api/interpreter?data=" + URLEncoder.encode(query, "UTF-8"))
        val c = url.openConnection() as HttpURLConnection
        c.connectTimeout = 10000
        c.readTimeout = 15000
        c.setRequestProperty("User-Agent", "RoutinesFuel/0.2")
        try {
            if (c.responseCode != 200) return null
            val body = c.inputStream.bufferedReader().use { it.readText() }
            val elements = JSONObject(body).optJSONArray("elements") ?: return null
            if (elements.length() == 0) return null
            val tags = elements.getJSONObject(0).optJSONObject("tags")
            val name = tags?.optString("name") ?: ""
            val brand = tags?.optString("brand") ?: ""
            return when {
                name.isNotBlank() -> name
                brand.isNotBlank() -> brand
                else -> "Fuel station"
            }
        } finally {
            c.disconnect()
        }
    }
}

/** Records a ride in the background: distance, route, stops, fuel station checks and break reminders. */
class RideService : Service(), LocationListener {
    companion object {
        const val ACTION_START = "com.routinesfuel.app.RIDE_START"
        const val ACTION_STOP = "com.routinesfuel.app.RIDE_STOP"
        private const val AUTO_END_MS = 5 * 60_000L
        private const val BREAK_RESET_MS = 3 * 60_000L
        private const val WATER_MS = 45 * 60_000L

        fun start(ctx: Context, vehicleId: String, routineId: String) {
            val i = Intent(ctx, RideService::class.java)
                .setAction(ACTION_START)
                .putExtra("vehicleId", vehicleId)
                .putExtra("routineId", routineId)
            ctx.startForegroundService(i)
        }

        fun stop(ctx: Context) {
            try {
                ctx.startService(Intent(ctx, RideService::class.java).setAction(ACTION_STOP))
            } catch (e: Exception) {
                // Nothing is running.
            }
        }
    }

    private val handler = Handler(Looper.getMainLooper())
    private var last: Location? = null
    private var lastStored: Location? = null
    private var lastMove = 0L
    private var savedKm = 0.0
    private var driveSince = 0L
    private var lastWater = 0L
    private var breakTold = false
    private var stopChecked = false
    private var fuelAskedAt = 0L
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    private val tick = object : Runnable {
        override fun run() {
            onTick()
            handler.postDelayed(this, 20_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_START) {
            begin(intent?.getStringExtra("vehicleId") ?: "", intent?.getStringExtra("routineId") ?: "")
        } else if (action == ACTION_STOP) {
            finish(false)
        } else if (Live.state.value == null) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun begin(vehicleId: String, routineId: String) {
        Store.load(this)
        Alarms.channels(this)
        val v = Store.vehicles.firstOrNull { it.id == vehicleId }
        try {
            val note = Alarms.rideNote(this, v?.name ?: "Ride")
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(Alarms.RIDE_ID, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(Alarms.RIDE_ID, note)
            }
        } catch (e: Exception) {
            stopSelf()
            return
        }
        if (Live.state.value != null) return
        if (v == null) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val now = System.currentTimeMillis()
        Live.path.clear()
        Live.state.value = RideState(vehicleId, routineId, now, v.odo, 0.0)
        last = null
        lastStored = null
        lastMove = now
        driveSince = now
        lastWater = now
        savedKm = 0.0
        breakTold = false
        stopChecked = false
        getSystemService(NotificationManager::class.java).cancel(Alarms.ASK_ID)
        try {
            getSystemService(LocationManager::class.java)
                .requestLocationUpdates(LocationManager.GPS_PROVIDER, 2000L, 0f, this, Looper.getMainLooper())
        } catch (e: Exception) {
            // No permission or no GPS: the ride still shows, with no distance.
        }
        handler.postDelayed(tick, 20_000L)
        tts = TextToSpeech(this) { status -> ttsReady = status == TextToSpeech.SUCCESS }
    }

    override fun onLocationChanged(loc: Location) {
        val s = Live.state.value ?: return
        if (loc.hasAccuracy() && loc.accuracy > 35f) return
        val prev = last
        if (prev == null) {
            last = loc
            addPoint(loc)
            return
        }
        val metres = prev.distanceTo(loc)
        if (metres < 10f) return
        val seconds = (loc.time - prev.time) / 1000.0
        last = loc
        if (seconds > 0.0 && metres / seconds > 70.0) return

        val now = System.currentTimeMillis()
        if (now - lastMove > BREAK_RESET_MS) {
            driveSince = now
            breakTold = false
        }
        lastMove = now
        stopChecked = false

        val km = s.km + metres / 1000.0
        Live.state.value = s.copy(km = km)
        val stored = lastStored
        if (stored == null || stored.distanceTo(loc) >= 30f) addPoint(loc)
        if (km - savedKm >= 0.5) {
            savedKm = km
            saveOdo(s.vehicleId, s.startOdo + km)
        }
    }

    override fun onProviderEnabled(provider: String) {}

    override fun onProviderDisabled(provider: String) {}

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {
    }

    private fun addPoint(loc: Location) {
        lastStored = loc
        Live.path.add(Pair(loc.latitude, loc.longitude))
    }

    private fun saveOdo(vehicleId: String, odo: Double) {
        val at = Store.vehicles.indexOfFirst { it.id == vehicleId }
        if (at >= 0) Store.vehicles[at] = Store.vehicles[at].copy(odo = odo)
        Store.save(this)
    }

    /** Runs every 20 seconds: ends the ride after a long stop, checks for a fuel station, and reminds about breaks. */
    private fun onTick() {
        val s = Live.state.value ?: return
        val now = System.currentTimeMillis()
        val still = now - lastMove
        if (still >= AUTO_END_MS) {
            finish(true)
            return
        }
        if (still >= 60_000L) {
            if (!stopChecked) {
                stopChecked = true
                val here = last
                if (here != null && now - fuelAskedAt > 20 * 60_000L) {
                    lookForStation(here.latitude, here.longitude, s.vehicleId)
                }
            }
            return
        }
        val driver = Store.drivers.firstOrNull()
        val limit = breakMinutes(driver?.age ?: 0, driver?.flags ?: emptyList()) * 60_000L
        if (!breakTold && now - driveSince >= limit) {
            breakTold = true
            lastWater = now
            val minutes = (now - driveSince) / 60_000L
            say("Time for a break", "You have been driving for $minutes minutes without a stop. Stretch and drink some water.")
        } else if (now - lastWater >= WATER_MS) {
            lastWater = now
            say("Drink some water", "A water reminder for this drive.")
        }
    }

    private fun lookForStation(lat: Double, lon: Double, vehicleId: String) {
        Thread {
            try {
                val name = Stations.near(lat, lon)
                if (name != null) {
                    handler.post {
                        fuelAskedAt = System.currentTimeMillis()
                        Alarms.askFuel(this, vehicleId, name, lat, lon)
                    }
                }
            } catch (e: Exception) {
                // No network or the map service is busy: no prompt this time.
            }
        }.start()
    }

    private fun say(title: String, text: String) {
        Alarms.remind(this, title, text)
        if (ttsReady) {
            try {
                tts?.speak("$title. $text", TextToSpeech.QUEUE_FLUSH, null, "reminder")
            } catch (e: Exception) {
                // The notification has already been shown.
            }
        }
    }

    private fun finish(auto: Boolean) {
        handler.removeCallbacks(tick)
        try {
            getSystemService(LocationManager::class.java).removeUpdates(this)
        } catch (e: Exception) {
            // Updates were never started.
        }
        val s = Live.state.value
        if (s != null) {
            Live.state.value = null
            if (s.km >= 0.05) {
                val v = Store.vehicles.firstOrNull { it.id == s.vehicleId }
                val kmpl = if (v != null) effectiveKmpl(v) else 0.0
                val litres = if (kmpl > 0.0) s.km / kmpl else 0.0
                val ended = if (auto) lastMove else System.currentTimeMillis()
                val trip = Trip(
                    vehicleId = s.vehicleId,
                    driverId = Store.drivers.firstOrNull()?.id ?: "",
                    routineId = s.routineId,
                    start = s.start,
                    end = if (ended > s.start) ended else s.start,
                    km = s.km,
                    startOdo = s.startOdo,
                    litres = litres,
                    cost = litres * Store.petrolPrice.value
                )
                Store.trips.add(trip)
                Store.savePath(this, trip.id, Live.path.toList())
                saveOdo(s.vehicleId, s.startOdo + s.km)
            } else {
                saveOdo(s.vehicleId, s.startOdo)
            }
        }
        tts?.shutdown()
        tts = null
        ttsReady = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        try {
            getSystemService(LocationManager::class.java).removeUpdates(this)
        } catch (e: Exception) {
            // Nothing to remove.
        }
        tts?.shutdown()
        super.onDestroy()
    }
}

/** Asks the phone to tell the app when driving or riding starts. */
object Detect {
    fun register(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 29 &&
            ctx.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED
        ) return
        val kinds = listOf(DetectedActivity.IN_VEHICLE, DetectedActivity.ON_BICYCLE)
        val transitions = kinds.map {
            ActivityTransition.Builder()
                .setActivityType(it)
                .setActivityTransition(ActivityTransition.ACTIVITY_TRANSITION_ENTER)
                .build()
        }
        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val pi = PendingIntent.getBroadcast(
            ctx, 700001, Intent(ctx, MoveReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or mutable
        )
        try {
            ActivityRecognition.getClient(ctx).requestActivityTransitionUpdates(ActivityTransitionRequest(transitions), pi)
        } catch (e: Exception) {
            // Google Play services is missing or the permission was refused.
        }
    }
}

class MoveReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!ActivityTransitionResult.hasResult(intent)) return
        val result = ActivityTransitionResult.extractResult(intent) ?: return
        val entered = result.transitionEvents.any {
            it.transitionType == ActivityTransition.ACTIVITY_TRANSITION_ENTER
        }
        if (!entered) return
        Store.load(ctx)
        Alarms.channels(ctx)
        if (Live.state.value == null && Store.vehicles.isNotEmpty()) Alarms.askVehicle(ctx)
    }
}
