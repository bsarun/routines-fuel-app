package com.routinesfuel.app

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

fun newId(): String = UUID.randomUUID().toString().take(8)

/** A prep step that belongs to a routine, done some days before it (for example a call the day before). */
data class Step(
    val id: String = newId(),
    val title: String = "",
    val phone: String = "",
    val daysBefore: Int = 1
)

/** A repeating task. kind is CALL, GO or OTHER. days holds 1 (Monday) to 7 (Sunday). time is "HH:mm" or empty. */
data class Routine(
    val id: String = newId(),
    val title: String = "",
    val kind: String = "OTHER",
    val phone: String = "",
    val days: List<Int> = emptyList(),
    val time: String = "",
    val alarm: Boolean = false,
    val steps: List<Step> = emptyList()
)

/** bought and tyres are typed as MM/YYYY. kmpl is 0 when not known. */
data class Vehicle(
    val id: String = newId(),
    val name: String = "",
    val type: String = "Car",
    val odo: Double = 0.0,
    val kmpl: Double = 0.0,
    val bought: String = "",
    val tyres: String = ""
)

/** A non-fuel cost. date is an epoch day. */
data class Cost(
    val id: String = newId(),
    val vehicleId: String = "",
    val type: String = "Service",
    val amount: Double = 0.0,
    val date: Long = 0,
    val odo: Double = 0.0,
    val note: String = ""
)

/** ownerId is "me" for the driving licence, otherwise a vehicle id. expiry is an epoch day. */
data class Doc(
    val id: String = newId(),
    val ownerId: String = "me",
    val type: String = "Insurance",
    val expiry: Long = 0
)

data class Driver(
    val id: String = newId(),
    val name: String = "",
    val age: Int = 0,
    val flags: List<String> = emptyList(),
    val vehicleIds: List<String> = emptyList()
)

/** One recorded ride. start and end are clock times in milliseconds. litres and cost are estimates from mileage. */
data class Trip(
    val id: String = newId(),
    val vehicleId: String = "",
    val driverId: String = "",
    val routineId: String = "",
    val start: Long = 0,
    val end: Long = 0,
    val km: Double = 0.0,
    val startOdo: Double = 0.0,
    val litres: Double = 0.0,
    val cost: Double = 0.0
)

/** One fill-up, recorded from the fuel station prompt. */
data class Fuel(
    val id: String = newId(),
    val vehicleId: String = "",
    val amount: Double = 0.0,
    val litres: Double = 0.0,
    val price: Double = 0.0,
    val odo: Double = 0.0,
    val time: Long = 0,
    val station: String = "",
    val lat: Double = 0.0,
    val lon: Double = 0.0
)

fun Trip.toJson(): JSONObject = JSONObject()
    .put("id", id).put("vehicleId", vehicleId).put("driverId", driverId).put("routineId", routineId)
    .put("start", start).put("end", end).put("km", km).put("startOdo", startOdo)
    .put("litres", litres).put("cost", cost)

fun tripFrom(o: JSONObject) = Trip(
    o.optString("id", newId()), o.optString("vehicleId"), o.optString("driverId"), o.optString("routineId"),
    o.optLong("start"), o.optLong("end"), o.optDouble("km", 0.0), o.optDouble("startOdo", 0.0),
    o.optDouble("litres", 0.0), o.optDouble("cost", 0.0)
)

fun Fuel.toJson(): JSONObject = JSONObject()
    .put("id", id).put("vehicleId", vehicleId).put("amount", amount).put("litres", litres)
    .put("price", price).put("odo", odo).put("time", time).put("station", station)
    .put("lat", lat).put("lon", lon)

fun fuelFrom(o: JSONObject) = Fuel(
    o.optString("id", newId()), o.optString("vehicleId"), o.optDouble("amount", 0.0), o.optDouble("litres", 0.0),
    o.optDouble("price", 0.0), o.optDouble("odo", 0.0), o.optLong("time"), o.optString("station"),
    o.optDouble("lat", 0.0), o.optDouble("lon", 0.0)
)

fun <T> JSONArray.mapObj(f: (JSONObject) -> T): List<T> = (0 until length()).map { f(getJSONObject(it)) }
fun JSONArray.ints(): List<Int> = (0 until length()).map { getInt(it) }
fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }

fun Step.toJson(): JSONObject =
    JSONObject().put("id", id).put("title", title).put("phone", phone).put("daysBefore", daysBefore)

fun stepFrom(o: JSONObject) =
    Step(o.optString("id", newId()), o.optString("title"), o.optString("phone"), o.optInt("daysBefore", 1))

fun Routine.toJson(): JSONObject = JSONObject()
    .put("id", id).put("title", title).put("kind", kind).put("phone", phone)
    .put("days", JSONArray(days)).put("time", time).put("alarm", alarm)
    .put("steps", JSONArray(steps.map { it.toJson() }))

fun routineFrom(o: JSONObject) = Routine(
    o.optString("id", newId()), o.optString("title"), o.optString("kind", "OTHER"), o.optString("phone"),
    o.optJSONArray("days")?.ints() ?: emptyList(), o.optString("time"), o.optBoolean("alarm"),
    o.optJSONArray("steps")?.mapObj(::stepFrom) ?: emptyList()
)

fun Vehicle.toJson(): JSONObject = JSONObject()
    .put("id", id).put("name", name).put("type", type).put("odo", odo)
    .put("kmpl", kmpl).put("bought", bought).put("tyres", tyres)

fun vehicleFrom(o: JSONObject) = Vehicle(
    o.optString("id", newId()), o.optString("name"), o.optString("type", "Car"), o.optDouble("odo", 0.0),
    o.optDouble("kmpl", 0.0), o.optString("bought"), o.optString("tyres")
)

fun Cost.toJson(): JSONObject = JSONObject()
    .put("id", id).put("vehicleId", vehicleId).put("type", type).put("amount", amount)
    .put("date", date).put("odo", odo).put("note", note)

fun costFrom(o: JSONObject) = Cost(
    o.optString("id", newId()), o.optString("vehicleId"), o.optString("type", "Service"),
    o.optDouble("amount", 0.0), o.optLong("date"), o.optDouble("odo", 0.0), o.optString("note")
)

fun Doc.toJson(): JSONObject =
    JSONObject().put("id", id).put("ownerId", ownerId).put("type", type).put("expiry", expiry)

fun docFrom(o: JSONObject) =
    Doc(o.optString("id", newId()), o.optString("ownerId", "me"), o.optString("type", "Insurance"), o.optLong("expiry"))

fun Driver.toJson(): JSONObject = JSONObject()
    .put("id", id).put("name", name).put("age", age)
    .put("flags", JSONArray(flags)).put("vehicleIds", JSONArray(vehicleIds))

fun driverFrom(o: JSONObject) = Driver(
    o.optString("id", newId()), o.optString("name"), o.optInt("age"),
    o.optJSONArray("flags")?.strings() ?: emptyList(), o.optJSONArray("vehicleIds")?.strings() ?: emptyList()
)

/** All app data, kept in memory as observable lists and saved to one JSON file on the phone. */
object Store {
    val routines = mutableStateListOf<Routine>()
    val vehicles = mutableStateListOf<Vehicle>()
    val costs = mutableStateListOf<Cost>()
    val docs = mutableStateListOf<Doc>()
    val drivers = mutableStateListOf<Driver>()
    val trips = mutableStateListOf<Trip>()
    val fuels = mutableStateListOf<Fuel>()

    /** Petrol price per litre, remembered from the last fuel prompt. 0 means not set yet. */
    val petrolPrice = mutableStateOf(0.0)

    /** Keys of items ticked as done, in the form "routineId|date" or "routineId/stepId|date". */
    val done = mutableStateListOf<String>()

    /** Keys of skipped occurrences, in the form "routineId|date". */
    val skipped = mutableStateListOf<String>()

    private var loaded = false

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        val f = File(ctx.filesDir, "data.json")
        if (!f.exists()) return
        try {
            val o = JSONObject(f.readText())
            routines.addAll(o.optJSONArray("routines")?.mapObj(::routineFrom) ?: emptyList())
            vehicles.addAll(o.optJSONArray("vehicles")?.mapObj(::vehicleFrom) ?: emptyList())
            costs.addAll(o.optJSONArray("costs")?.mapObj(::costFrom) ?: emptyList())
            docs.addAll(o.optJSONArray("docs")?.mapObj(::docFrom) ?: emptyList())
            drivers.addAll(o.optJSONArray("drivers")?.mapObj(::driverFrom) ?: emptyList())
            trips.addAll(o.optJSONArray("trips")?.mapObj(::tripFrom) ?: emptyList())
            fuels.addAll(o.optJSONArray("fuels")?.mapObj(::fuelFrom) ?: emptyList())
            petrolPrice.value = o.optDouble("petrolPrice", 0.0)
            done.addAll(o.optJSONArray("done")?.strings() ?: emptyList())
            skipped.addAll(o.optJSONArray("skipped")?.strings() ?: emptyList())
        } catch (e: Exception) {
            // A damaged file should not stop the app from opening.
        }
    }

    fun save(ctx: Context) {
        val o = JSONObject()
            .put("routines", JSONArray(routines.map { it.toJson() }))
            .put("vehicles", JSONArray(vehicles.map { it.toJson() }))
            .put("costs", JSONArray(costs.map { it.toJson() }))
            .put("docs", JSONArray(docs.map { it.toJson() }))
            .put("drivers", JSONArray(drivers.map { it.toJson() }))
            .put("trips", JSONArray(trips.map { it.toJson() }))
            .put("fuels", JSONArray(fuels.map { it.toJson() }))
            .put("petrolPrice", petrolPrice.value)
            .put("done", JSONArray(done.toList()))
            .put("skipped", JSONArray(skipped.toList()))
        File(ctx.filesDir, "data.json").writeText(o.toString())
        Alarms.scheduleAll(ctx)
    }

    /** A ride's route is kept in its own small file so the main data file stays light. */
    fun savePath(ctx: Context, tripId: String, points: List<Pair<Double, Double>>) {
        val arr = JSONArray()
        for (p in points) arr.put(JSONArray().put(p.first).put(p.second))
        try {
            File(ctx.filesDir, "path_$tripId.json").writeText(arr.toString())
        } catch (e: Exception) {
            // The ride itself is still saved without its route.
        }
    }

    fun loadPath(ctx: Context, tripId: String): List<Pair<Double, Double>> {
        val f = File(ctx.filesDir, "path_$tripId.json")
        if (!f.exists()) return emptyList()
        return try {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).map {
                val p = arr.getJSONArray(it)
                Pair(p.getDouble(0), p.getDouble(1))
            }
        } catch (e: Exception) {
            emptyList()
        }
    }
}
