@file:OptIn(ExperimentalMaterial3Api::class)

package com.routinesfuel.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate

val vehicleTypes = listOf("Car", "Bike", "Moped")
val costTypes = listOf("Service", "Spare part", "Tyres", "Insurance", "PUC", "Other")
val healthFlags = listOf("Back or neck pain", "Diabetes", "Blood pressure", "Gets sleepy easily")

@Composable
fun VehiclesScreen(go: (Screen) -> Unit) {
    val monthStart = LocalDate.now().withDayOfMonth(1).toEpochDay()
    Page("My vehicles", null) {
        if (Store.vehicles.isEmpty()) {
            Panel { Text("No vehicles yet. Add your car, bike or moped to start.", color = Muted) }
        }
        for (v in Store.vehicles) {
            val spent = Store.costs.filter { it.vehicleId == v.id && it.date >= monthStart }.sumOf { it.amount }
            Panel(onClick = { go(Screen.Report(v.id)) }) {
                Text(v.type + " · " + v.name, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text("Odometer " + km(v.odo), fontSize = 16.sp)
                Text("Costs this month " + money(spent), fontSize = 13.sp, color = Muted)
            }
        }
        Button(
            onClick = { go(Screen.EditVehicle(null)) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) { Text("Add a vehicle", fontWeight = FontWeight.Bold) }
        OutlinedButton(onClick = { go(Screen.PickVehicle("")) }, modifier = Modifier.fillMaxWidth()) {
            Text("Start a ride now")
        }
        OutlinedButton(onClick = { go(Screen.FuelLog) }, modifier = Modifier.fillMaxWidth()) {
            Text("Fuel log")
        }
        OutlinedButton(onClick = { go(Screen.Documents) }, modifier = Modifier.fillMaxWidth()) {
            Text("Documents and renewals")
        }
        OutlinedButton(onClick = { go(Screen.DriverProfile) }, modifier = Modifier.fillMaxWidth()) {
            Text("Driver profile")
        }
    }
}

@Composable
fun EditVehicleScreen(id: String?, back: () -> Unit) {
    val ctx = LocalContext.current
    val existing = remember { Store.vehicles.firstOrNull { it.id == id } }
    var type by remember { mutableStateOf(existing?.type ?: "Car") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var odo by remember { mutableStateOf(existing?.odo?.let { if (it == 0.0) "" else it.toString() } ?: "") }
    var kmpl by remember { mutableStateOf(existing?.kmpl?.let { if (it == 0.0) "" else it.toString() } ?: "") }
    var bought by remember { mutableStateOf(existing?.bought ?: "") }
    var tyres by remember { mutableStateOf(existing?.tyres ?: "") }
    var error by remember { mutableStateOf("") }

    Page(if (existing == null) "Add a vehicle" else "Edit vehicle", back) {
        Caption("Type")
        Choices(vehicleTypes, listOf(type)) { type = it }
        TextInput("Name, for example Ignis", name) { name = it }
        TextInput("Kilometres run so far (odometer)", odo, number = true) { odo = it }
        TextInput("Mileage in km per litre (optional)", kmpl, number = true) { kmpl = it }
        TextInput("Bought in, as MM/YYYY", bought) { bought = it }
        TextInput("Tyres fitted in, as MM/YYYY (optional)", tyres) { tyres = it }

        if (error.isNotEmpty()) Text(error, color = Danger)
        Button(
            onClick = {
                val odoValue = odo.trim().toDoubleOrNull()
                if (name.isBlank()) {
                    error = "Give the vehicle a name."
                } else if (odoValue == null) {
                    error = "Enter the odometer reading as a number."
                } else {
                    val saved = Vehicle(
                        id = existing?.id ?: newId(),
                        name = name.trim(),
                        type = type,
                        odo = odoValue,
                        kmpl = kmpl.trim().toDoubleOrNull() ?: 0.0,
                        bought = bought.trim(),
                        tyres = tyres.trim()
                    )
                    val at = Store.vehicles.indexOfFirst { it.id == saved.id }
                    if (at >= 0) Store.vehicles[at] = saved else Store.vehicles.add(saved)
                    Store.save(ctx)
                    back()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) { Text("Save vehicle", fontWeight = FontWeight.Bold) }

        if (existing != null) {
            TextButton(onClick = {
                Store.costs.removeAll { it.vehicleId == existing.id }
                Store.docs.removeAll { it.ownerId == existing.id }
                Store.vehicles.removeAll { it.id == existing.id }
                Store.save(ctx)
                back()
            }) { Text("Delete this vehicle and its records", color = Danger) }
        }
    }
}

@Composable
fun ReportScreen(id: String, go: (Screen) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val v = Store.vehicles.firstOrNull { it.id == id }
    if (v == null) {
        Page("Vehicle removed", back) { Text("This vehicle no longer exists.", color = Muted) }
        return
    }
    var from by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var until by remember { mutableStateOf(LocalDate.now()) }
    var newOdo by remember { mutableStateOf("") }

    val inRange = Store.costs
        .filter { it.vehicleId == v.id && it.date >= from.toEpochDay() && it.date <= until.toEpochDay() }
        .sortedByDescending { it.date }
    val total = inRange.sumOf { it.amount }
    val startMs = startOfDay(from)
    val endMs = startOfDay(until.plusDays(1))
    val rides = Store.trips.filter { it.vehicleId == v.id && it.start >= startMs && it.start < endMs }.sortedBy { it.start }
    val fuelSpent = Store.fuels.filter { it.vehicleId == v.id && it.time >= startMs && it.time < endMs }.sumOf { it.amount }
    val rideKm = rides.sumOf { it.km }
    val rideMs = rides.sumOf { it.end - it.start }
    val age = ageText(v.bought)
    val tyreAge = ageText(v.tyres)

    Page(v.type + " · " + v.name, back) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickDate(ctx, from) { from = it } }) { Text("From " + showDate(from.toEpochDay())) }
            OutlinedButton(onClick = { pickDate(ctx, until) { until = it } }) { Text("To " + showDate(until.toEpochDay())) }
        }

        Panel(dark = true) {
            Text("TOTAL COST IN THIS PERIOD", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Gold)
            Text(money(total + fuelSpent), fontSize = 30.sp, fontWeight = FontWeight.Bold)
            Text("Fuel " + money(fuelSpent) + " · service and other " + money(total), fontSize = 13.sp)
        }

        Panel {
            Text("Driving time " + duration(rideMs), fontWeight = FontWeight.SemiBold)
            Text("Distance " + km(rideKm) + " in " + rides.size + " rides", fontWeight = FontWeight.SemiBold)
            if (rides.isNotEmpty()) {
                val first = rides[0]
                val last = rides[rides.size - 1]
                Text(
                    "Odometer " + km(first.startOdo) + " to " + km(last.startOdo + last.km),
                    fontSize = 14.sp, color = Muted
                )
            }
            if (rideKm > 0.0) {
                Text("Cost per km " + money2((total + fuelSpent) / rideKm), fontSize = 14.sp, color = Muted)
            }
        }

        Panel {
            Text("Odometer " + km(v.odo), fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (age.isNotEmpty()) Text("Vehicle age $age", fontSize = 14.sp, color = Muted)
            if (tyreAge.isNotEmpty()) Text("Tyre age $tyreAge", fontSize = 14.sp, color = Muted)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextInput("Correct odometer", newOdo, modifier = Modifier.weight(1f), number = true) { newOdo = it }
                Button(onClick = {
                    val value = newOdo.trim().toDoubleOrNull()
                    val at = Store.vehicles.indexOfFirst { it.id == v.id }
                    if (value != null && at >= 0) {
                        Store.vehicles[at] = v.copy(odo = value)
                        Store.save(ctx)
                        newOdo = ""
                    }
                }) { Text("Update") }
            }
        }

        Caption("Costs")
        if (inRange.isEmpty()) {
            Panel { Text("No costs recorded in this period.", color = Muted) }
        }
        for (c in inRange) {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(if (c.note.isBlank()) c.type else c.type + " · " + c.note, fontWeight = FontWeight.SemiBold)
                        Text(showDate(c.date) + " · at " + km(c.odo), fontSize = 13.sp, color = Muted)
                    }
                    Text(money(c.amount), fontWeight = FontWeight.Bold)
                }
                TextButton(onClick = {
                    Store.costs.removeAll { it.id == c.id }
                    Store.save(ctx)
                }) { Text("Remove", color = Danger) }
            }
        }

        Button(
            onClick = { go(Screen.AddCost(v.id)) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) { Text("Add a cost", fontWeight = FontWeight.Bold) }
        OutlinedButton(onClick = { go(Screen.EditVehicle(v.id)) }, modifier = Modifier.fillMaxWidth()) {
            Text("Edit vehicle details")
        }
    }
}

@Composable
fun AddCostScreen(vehicleId: String, back: () -> Unit) {
    val ctx = LocalContext.current
    val v = Store.vehicles.firstOrNull { it.id == vehicleId }
    var type by remember { mutableStateOf("Service") }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now()) }
    var error by remember { mutableStateOf("") }

    Page("Add a cost", back) {
        Caption(if (v == null) "Vehicle" else v.type + " · " + v.name)
        Choices(costTypes, listOf(type)) { type = it }
        TextInput("Amount in ₹", amount, number = true) { amount = it }
        OutlinedButton(onClick = { pickDate(ctx, date) { date = it } }) { Text("Date " + showDate(date.toEpochDay())) }
        TextInput("Note (optional)", note) { note = it }
        Text("Saved with the odometer reading at this moment and added to this vehicle's totals.", fontSize = 13.sp, color = Muted)

        if (error.isNotEmpty()) Text(error, color = Danger)
        Button(
            onClick = {
                val value = amount.trim().toDoubleOrNull()
                if (value == null || value <= 0.0) {
                    error = "Enter the amount as a number."
                } else {
                    Store.costs.add(
                        Cost(
                            vehicleId = vehicleId,
                            type = type,
                            amount = value,
                            date = date.toEpochDay(),
                            odo = v?.odo ?: 0.0,
                            note = note.trim()
                        )
                    )
                    Store.save(ctx)
                    back()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) { Text("Save cost", fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun DocRow(ownerId: String, type: String) {
    val ctx = LocalContext.current
    val doc = Store.docs.firstOrNull { it.ownerId == ownerId && it.type == type }
    val today = LocalDate.now()
    val choose = {
        val start = if (doc == null) today.plusYears(1) else LocalDate.ofEpochDay(doc.expiry)
        pickDate(ctx, start) { picked ->
            val at = Store.docs.indexOfFirst { it.ownerId == ownerId && it.type == type }
            if (at >= 0) {
                Store.docs[at] = Store.docs[at].copy(expiry = picked.toEpochDay())
            } else {
                Store.docs.add(Doc(ownerId = ownerId, type = type, expiry = picked.toEpochDay()))
            }
            Store.save(ctx)
        }
    }
    Panel(onClick = choose) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(type, fontWeight = FontWeight.SemiBold)
                Text(
                    if (doc == null) "Not added. Tap to set the expiry date" else "Expires " + showDate(doc.expiry),
                    fontSize = 13.sp, color = Muted
                )
            }
            if (doc != null) {
                val left = doc.expiry - today.toEpochDay()
                when {
                    left < 0 -> Text("Expired", color = Danger, fontWeight = FontWeight.Bold)
                    left <= 30 -> Text("$left days left", color = Ink, fontWeight = FontWeight.Bold)
                    else -> Text("Valid", color = Teal, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun DocumentsScreen(back: () -> Unit) {
    Page("Documents", back) {
        Caption("You")
        DocRow("me", "Driving licence")
        for (v in Store.vehicles) {
            Caption(v.type + " · " + v.name)
            DocRow(v.id, "Insurance")
            DocRow(v.id, "PUC certificate")
        }
        Text(
            "Tap a document to set or change its expiry date. Anything expiring within 30 days appears on Today and in the 8 pm summary.",
            fontSize = 13.sp, color = Muted
        )
    }
}

/** Minutes of continuous driving before a break is suggested. A reminder rule, not medical advice. */
fun breakMinutes(age: Int, flags: List<String>): Int {
    var m = 120
    if (flags.isNotEmpty()) m -= 30
    if (age >= 60) m -= 15
    return m
}

@Composable
fun DriverScreen(back: () -> Unit) {
    val ctx = LocalContext.current
    val existing = remember { Store.drivers.firstOrNull() }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var age by remember { mutableStateOf(existing?.age?.let { if (it == 0) "" else it.toString() } ?: "") }
    val flags = remember { mutableStateListOf<String>().apply { addAll(existing?.flags ?: emptyList()) } }
    val drives = remember { mutableStateListOf<String>().apply { addAll(existing?.vehicleIds ?: emptyList()) } }
    var saved by remember { mutableStateOf(false) }

    val plan = breakMinutes(age.trim().toIntOrNull() ?: 0, flags)

    Page("Driver", back) {
        TextInput("Name", name) { name = it }
        TextInput("Age in years", age, number = true) { age = it }

        Caption("Anything that affects long drives? (optional)")
        Choices(healthFlags, flags) { f -> if (f in flags) flags.remove(f) else flags.add(f) }
        Text("Stays on this phone. Used only to time break reminders.", fontSize = 13.sp, color = Muted)

        if (Store.vehicles.isNotEmpty()) {
            Caption("Drives")
            Choices(Store.vehicles.map { it.name }, Store.vehicles.filter { it.id in drives }.map { it.name }) { picked ->
                val vid = Store.vehicles.firstOrNull { it.name == picked }?.id
                if (vid != null) {
                    if (vid in drives) drives.remove(vid) else drives.add(vid)
                }
            }
        }

        Panel(dark = true) {
            Text("BREAK PLAN FOR THIS DRIVER", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Gold)
            Text("Stop and stretch every ${plan / 60} h ${plan % 60} m", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("Drink water every 45 min", fontSize = 18.sp, fontWeight = FontWeight.Bold)
Text("Spoken and shown during recorded rides. A reminder, not medical advice.", fontSize = 13.sp)
        }

        if (saved) Text("Saved.", color = Teal)
        Button(
            onClick = {
                val d = Driver(
                    id = existing?.id ?: newId(),
                    name = name.trim(),
                    age = age.trim().toIntOrNull() ?: 0,
                    flags = flags.toList(),
                    vehicleIds = drives.toList()
                )
                if (Store.drivers.isEmpty()) Store.drivers.add(d) else Store.drivers[0] = d
                Store.save(ctx)
                saved = true
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) { Text("Save driver", fontWeight = FontWeight.Bold) }
    }
}
