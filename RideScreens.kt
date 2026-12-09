@file:OptIn(ExperimentalMaterial3Api::class)

package com.routinesfuel.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import kotlinx.coroutines.delay
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Polyline
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun dayOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

fun startOfDay(d: LocalDate): Long = d.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

fun clock(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))

fun duration(millis: Long): String {
    val minutes = millis / 60_000L
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} m" else "$minutes min"
}

fun litresText(v: Double): String = String.format(Locale.ENGLISH, "%.2f l", v)

fun vehicleName(id: String): String = Store.vehicles.firstOrNull { it.id == id }?.name ?: "Vehicle"

/** A map with one line per route, centred on the end of the last route. Uses OpenStreetMap. */
@Composable
fun RouteMap(paths: List<List<Pair<Double, Double>>>) {
    AndroidView(
        modifier = Modifier.fillMaxWidth().height(220.dp),
        factory = { c ->
            val map = MapView(c)
            map.setTileSource(TileSourceFactory.MAPNIK)
            map.setMultiTouchControls(true)
            map.controller.setZoom(15.0)
            map
        },
        update = { map ->
            map.overlays.clear()
            var centre: GeoPoint? = null
            for (p in paths) {
                if (p.isEmpty()) continue
                centre = GeoPoint(p[p.size - 1].first, p[p.size - 1].second)
                if (p.size >= 2) {
                    val line = Polyline()
                    line.setPoints(p.map { GeoPoint(it.first, it.second) })
                    map.overlays.add(line)
                }
            }
            if (centre != null) map.controller.setCenter(centre)
            map.invalidate()
        }
    )
}

@Composable
fun Stat(label: String, value: String, modifier: Modifier) {
    Column(modifier = modifier) {
        Text(label, fontSize = 12.sp, color = Muted)
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Ink)
    }
}

/** The one question asked when a ride begins: which vehicle. */
@Composable
fun PickVehicleScreen(routineId: String, back: () -> Unit) {
    val ctx = LocalContext.current
    val routine = Store.routines.firstOrNull { it.id == routineId }
    Page("Which vehicle are you riding now?", back) {
        if (routine != null) Caption("Journey for " + routine.title)
        if (Live.state.value != null) {
            Panel { Text("A ride is already being recorded. End it before starting another.", color = Muted) }
        } else if (Store.vehicles.isEmpty()) {
            Panel { Text("Add a vehicle first, in the Vehicles tab.", color = Muted) }
        } else {
            for (v in Store.vehicles) {
                Panel(onClick = { startRide(ctx, v.id, routineId) }) {
                    Text(v.type + " · " + v.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text("Odometer " + km(v.odo), fontSize = 14.sp, color = Muted)
                }
            }
            Text("One tap and the odometer starts counting.", fontSize = 13.sp, color = Muted)
        }
    }
}

@Composable
fun RideScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val s = Live.state.value
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000L)
            now = System.currentTimeMillis()
        }
    }
    if (s == null) {
        Page("No ride in progress", back) {
            Text("Finished rides are saved in the Travel tab.", color = Muted)
        }
        return
    }
    val v = Store.vehicles.firstOrNull { it.id == s.vehicleId }
    val kmpl = if (v != null) effectiveKmpl(v) else 0.0
    val litres = if (kmpl > 0.0) s.km / kmpl else 0.0
    val price = Store.petrolPrice.value
    val elapsed = if (now > s.start) now - s.start else 0L

    Page("Recording · " + (v?.name ?: "Ride"), back) {
        RouteMap(listOf(Live.path.toList()))

        Panel(dark = true) {
            Text("ODOMETER · LIVE", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Gold)
            Text(km(s.startOdo + s.km), fontSize = 38.sp, fontWeight = FontWeight.Bold)
            Text("Started this ride at " + km(s.startOdo), fontSize = 13.sp)
        }

        Panel {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Stat("This ride", km(s.km), Modifier.weight(1f))
                Stat("Time", duration(elapsed), Modifier.weight(1f))
                Stat("Fuel", if (kmpl > 0.0) litresText(litres) else "No mileage", Modifier.weight(1f))
            }
            if (kmpl > 0.0 && price > 0.0) {
                Text("About " + money(litres * price) + " of petrol so far.", fontSize = 13.sp, color = Muted)
            }
            Text("The ride ends by itself after you stop for 5 minutes.", fontSize = 13.sp, color = Muted)
        }

        Button(
            onClick = { RideService.stop(ctx) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) { Text("End ride now", fontWeight = FontWeight.Bold) }

        val others = Store.vehicles.filter { it.id != s.vehicleId }
        if (others.isNotEmpty()) {
            Caption("Wrong vehicle? Switch to")
            Choices(others.map { it.name }, emptyList()) { name ->
                val pick = others.firstOrNull { it.name == name }
                if (pick != null) Live.switchTo(ctx, pick)
            }
        }
    }
}

/** Opened from the fuel station notification. The amount is the only thing typed. */
@Composable
fun FuelPromptScreen(vehicleId: String, station: String, lat: Double, lon: Double, back: () -> Unit) {
    val ctx = LocalContext.current
    var chosen by remember { mutableStateOf(vehicleId) }
    var amount by remember { mutableStateOf("") }
    var price by remember {
        mutableStateOf(if (Store.petrolPrice.value > 0.0) Store.petrolPrice.value.toString() else "")
    }
    var error by remember { mutableStateOf("") }

    val amountValue = amount.trim().toDoubleOrNull() ?: 0.0
    val priceValue = price.trim().toDoubleOrNull() ?: 0.0
    val litres = if (priceValue > 0.0) amountValue / priceValue else 0.0
    val v = Store.vehicles.firstOrNull { it.id == chosen }
    val ride = Live.state.value
    val odo = if (ride != null && ride.vehicleId == chosen) ride.startOdo + ride.km else (v?.odo ?: 0.0)

    Page("Filling fuel?", back) {
        Caption("You are at a fuel station")
        Text(station, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)

        Caption("Vehicle")
        Choices(Store.vehicles.map { it.name }, listOf(v?.name ?: "")) { name ->
            val pick = Store.vehicles.firstOrNull { it.name == name }
            if (pick != null) chosen = pick.id
        }

        TextInput("Amount paid in ₹", amount, number = true) { amount = it }
        Choices(listOf("200", "300", "500", "1000"), emptyList()) { amount = it }
        TextInput("Petrol price per litre in ₹", price, number = true) { price = it }

        Panel {
            Text("Litres: " + (if (litres > 0.0) litresText(litres) else "enter amount and price"))
            Text("Odometer: " + km(odo))
            Text("Location and time are saved automatically.", fontSize = 13.sp, color = Muted)
        }

        if (error.isNotEmpty()) Text(error, color = Danger)
        Button(
            onClick = {
                if (v == null) {
                    error = "Pick a vehicle."
                } else if (amountValue <= 0.0) {
                    error = "Enter the amount."
                } else if (priceValue <= 0.0) {
                    error = "Enter the petrol price once. It is remembered after this."
                } else {
                    Store.fuels.add(
                        Fuel(
                            vehicleId = v.id,
                            amount = amountValue,
                            litres = litres,
                            price = priceValue,
                            odo = odo,
                            time = System.currentTimeMillis(),
                            station = station,
                            lat = lat,
                            lon = lon
                        )
                    )
                    Store.petrolPrice.value = priceValue
                    Store.save(ctx)
                    back()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) { Text("Save fill-up", fontWeight = FontWeight.Bold) }
        TextButton(onClick = back) { Text("Not filling fuel") }
    }
}

/** Read-only list of fill-ups. They are only ever added from the fuel station prompt. */
@Composable
fun FuelLogScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val monthStart = startOfDay(LocalDate.now().withDayOfMonth(1))
    Page("Fuel", back) {
        Text(
            "Fill-ups are added automatically: when a ride stops at a fuel station on the map, the app asks for the amount.",
            fontSize = 13.sp, color = Muted
        )
        if (Store.petrolPrice.value > 0.0) {
            Caption("Petrol price in use: " + money(Store.petrolPrice.value) + " a litre")
        }
        for (v in Store.vehicles) {
            val fills = Store.fuels.filter { it.vehicleId == v.id }.sortedByDescending { it.time }
            val month = fills.filter { it.time >= monthStart }.sumOf { it.amount }
            val kmpl = effectiveKmpl(v)
            Panel(dark = true) {
                Text(v.type + " · " + v.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text("This month " + money(month))
                Text(
                    if (kmpl > 0.0) String.format(Locale.ENGLISH, "Mileage %.1f km/l", kmpl) else "Mileage not known yet",
                    fontSize = 13.sp
                )
            }
            if (fills.isEmpty()) {
                Text("No fill-ups recorded yet.", fontSize = 13.sp, color = Muted)
            }
            for (f in fills.take(20)) {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(showDate(dayOf(f.time).toEpochDay()) + " · " + litresText(f.litres), fontWeight = FontWeight.SemiBold)
                            Text(f.station + " · " + km(f.odo), fontSize = 13.sp, color = Muted)
                        }
                        Text(money(f.amount), fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = {
                        Store.fuels.removeAll { it.id == f.id }
                        Store.save(ctx)
                    }) { Text("Remove", color = Danger) }
                }
            }
        }
    }
}

/** All travel in a day, week, month or year: totals, a map, a split by vehicle and a list. */
@Composable
fun HistoryScreen() {
    val ctx = LocalContext.current
    var period by remember { mutableStateOf("Day") }
    var anchor by remember { mutableStateOf(LocalDate.now()) }

    val from: LocalDate
    val until: LocalDate
    val label: String
    if (period == "Week") {
        from = anchor.minusDays((anchor.dayOfWeek.value - 1).toLong())
        until = from.plusDays(6)
        label = from.format(DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)) + " to " +
            until.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
    } else if (period == "Month") {
        from = anchor.withDayOfMonth(1)
        until = anchor.withDayOfMonth(anchor.lengthOfMonth())
        label = anchor.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
    } else if (period == "Year") {
        from = anchor.withDayOfYear(1)
        until = anchor.withDayOfYear(anchor.lengthOfYear())
        label = anchor.year.toString()
    } else {
        from = anchor
        until = anchor
        label = anchor.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.ENGLISH))
    }

    val startMs = startOfDay(from)
    val endMs = startOfDay(until.plusDays(1))
    val trips = Store.trips.filter { it.start >= startMs && it.start < endMs }.sortedBy { it.start }
    val fills = Store.fuels.filter { it.time >= startMs && it.time < endMs }
    val costs = Store.costs.filter { it.date >= from.toEpochDay() && it.date <= until.toEpochDay() }
    val totalKm = trips.sumOf { it.km }
    val totalMs = trips.sumOf { it.end - it.start }
    val fuelSpent = fills.sumOf { it.amount }
    val otherSpent = costs.sumOf { it.amount }
    val shownTrips = if (trips.size > 25) trips.subList(trips.size - 25, trips.size) else trips
    val paths = remember(shownTrips.joinToString(",") { it.id }) {
        shownTrips.map { Store.loadPath(ctx, it.id) }
    }

    Page("Travel", null) {
        Choices(listOf("Day", "Week", "Month", "Year"), listOf(period)) { period = it }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = {
                anchor = when (period) {
                    "Week" -> anchor.minusWeeks(1)
                    "Month" -> anchor.minusMonths(1)
                    "Year" -> anchor.minusYears(1)
                    else -> anchor.minusDays(1)
                }
            }) { Text("‹") }
            Text(
                label, fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp)
            )
            OutlinedButton(onClick = {
                anchor = when (period) {
                    "Week" -> anchor.plusWeeks(1)
                    "Month" -> anchor.plusMonths(1)
                    "Year" -> anchor.plusYears(1)
                    else -> anchor.plusDays(1)
                }
            }) { Text("›") }
        }

        if (trips.isNotEmpty()) RouteMap(paths)

        Panel(dark = true) {
            Text(km(totalKm) + " · " + duration(totalMs), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Spent " + money(fuelSpent + otherSpent), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Fuel " + money(fuelSpent) + " · service and other " + money(otherSpent), fontSize = 13.sp)
        }

        Caption("By vehicle")
        for (v in Store.vehicles) {
            val mine = trips.filter { it.vehicleId == v.id }
            val spent = fills.filter { it.vehicleId == v.id }.sumOf { it.amount } +
                costs.filter { it.vehicleId == v.id }.sumOf { it.amount }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(v.type + " · " + v.name, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (mine.isEmpty()) "Not used" else
                                km(mine.sumOf { it.km }) + " · " + duration(mine.sumOf { it.end - it.start }) +
                                    " · " + mine.size + " rides",
                            fontSize = 13.sp, color = Muted
                        )
                    }
                    Text(money(spent), fontWeight = FontWeight.Bold)
                }
            }
        }

        Caption(if (period == "Day") "Trips by time" else "Trips")
        if (trips.isEmpty()) {
            Panel { Text("No rides recorded in this period.", color = Muted) }
        }
        for (t in trips.reversed().take(60)) {
            val task = Store.routines.firstOrNull { it.id == t.routineId }?.title
            val whenText = if (period == "Day") clock(t.start) else
                showDate(dayOf(t.start).toEpochDay()) + ", " + clock(t.start)
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(whenText + " · " + vehicleName(t.vehicleId), fontWeight = FontWeight.SemiBold)
                        Text(
                            (if (task != null) "$task · " else "") + km(t.km) + " · " + duration(t.end - t.start),
                            fontSize = 13.sp, color = Muted
                        )
                    }
                    if (t.cost > 0.0) Text(money(t.cost), fontWeight = FontWeight.Bold)
                }
            }
        }
        Text("Trip amounts are fuel estimates from mileage. Totals at the top are what you actually paid.", fontSize = 13.sp, color = Muted)
    }
}
