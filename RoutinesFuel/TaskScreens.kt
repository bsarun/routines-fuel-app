@file:OptIn(ExperimentalMaterial3Api::class)

package com.routinesfuel.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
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
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun ItemRow(item: Item, checkable: Boolean, onOpen: () -> Unit, onCall: (() -> Unit)?) {
    val ctx = LocalContext.current
    Panel(onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (checkable) {
                Checkbox(
                    checked = item.key in Store.done,
                    onCheckedChange = { on ->
                        if (on) Store.done.add(item.key) else Store.done.remove(item.key)
                        Store.save(ctx)
                    }
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(item.title, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(Schedule.show(item.time) + " · " + item.sub, fontSize = 13.sp, color = Muted)
            }
            if (onCall != null && item.phone.isNotBlank()) {
                Button(onClick = onCall) { Text("Call") }
            }
        }
    }
}

@Composable
fun TodayScreen(go: (Screen) -> Unit) {
    val ctx = LocalContext.current
    val today = LocalDate.now()
    val items = Schedule.itemsOn(today)
    val nowTime = LocalTime.now()
    val next = items.firstOrNull {
        it.key !in Store.done && (Schedule.parseTime(it.time)?.isAfter(nowTime) == true)
    }
    val tomorrowCount = Schedule.itemsOn(today.plusDays(1)).size
    val expiring = Store.docs.filter { it.expiry - today.toEpochDay() <= 30 }
    var asked by remember { mutableStateOf<Item?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Page("Today", null) {
            Caption(today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)))

            val ride = Live.state.value
            if (ride != null) {
                Panel(onClick = { go(Screen.Ride) }) {
                    Text("Recording a ride · " + vehicleName(ride.vehicleId), fontWeight = FontWeight.SemiBold)
                    Text(km(ride.km) + " so far. Tap to open.", fontSize = 13.sp, color = Teal)
                }
            }

            if (next != null) {
                Panel(dark = true) {
                    Text("NEXT UP", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Gold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(next.title, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(Schedule.show(next.time), fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Caption("Today's plan")
            if (items.isEmpty()) {
                Panel { Text("Nothing planned for today. Tap + to add a task.", color = Muted) }
            }
            for (item in items) {
                ItemRow(
                    item = item,
                    checkable = true,
                    onOpen = { go(Screen.RoutineDetail(item.routineId)) },
                    onCall = {
                        dial(ctx, item.phone)
                        asked = item
                    }
                )
            }

            Caption("Later")
            Panel {
                Text("8:00 PM · Summary of tomorrow", fontWeight = FontWeight.SemiBold)
                Text("Tomorrow has $tomorrowCount activities", fontSize = 13.sp, color = Muted)
            }
            if (expiring.isNotEmpty()) {
                Panel(onClick = { go(Screen.Documents) }) {
                    Text("Documents need attention", fontWeight = FontWeight.SemiBold)
                    Text("${expiring.size} expiring within 30 days or already expired", fontSize = 13.sp, color = Danger)
                }
            }
        }

        FloatingActionButton(
            onClick = { go(Screen.EditRoutine(null)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = Gold,
            contentColor = Ink
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Add a task")
        }
    }

    val call = asked
    if (call != null) {
        AlertDialog(
            onDismissRequest = { asked = null },
            title = { Text("Did you get through?") },
            text = { Text(call.title) },
            confirmButton = {
                TextButton(onClick = {
                    if (call.key !in Store.done) Store.done.add(call.key)
                    Store.save(ctx)
                    asked = null
                }) { Text("Done") }
            },
            dismissButton = {
                TextButton(onClick = {
                    Alarms.oneOff(ctx, call.title, 60)
                    asked = null
                }) { Text("No answer, remind me in 1 hour") }
            }
        )
    }
}

@Composable
fun UpcomingScreen(go: (Screen) -> Unit) {
    var range by remember { mutableStateOf("Next 7 days") }
    val days = when (range) {
        "Tomorrow" -> 1
        "Next 30 days" -> 30
        else -> 7
    }
    val today = LocalDate.now()
    Page("Upcoming", null) {
        Choices(listOf("Tomorrow", "Next 7 days", "Next 30 days"), listOf(range)) { range = it }
        var shown = 0
        for (i in 1..days) {
            val date = today.plusDays(i.toLong())
            val items = Schedule.itemsOn(date)
            if (items.isNotEmpty()) {
                shown += items.size
                Caption(date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)))
                for (item in items) {
                    ItemRow(item, false, { go(Screen.RoutineDetail(item.routineId)) }, null)
                }
            }
        }
        if (shown == 0) {
            Panel { Text("Nothing planned in this period.", color = Muted) }
        }
    }
}

@Composable
fun RoutineDetailScreen(id: String, go: (Screen) -> Unit, back: () -> Unit) {
    val ctx = LocalContext.current
    val r = Store.routines.firstOrNull { it.id == id }
    if (r == null) {
        Page("Task removed", back) { Text("This task no longer exists.", color = Muted) }
        return
    }
    val nextDate = Schedule.nextOccurrence(r, LocalDate.now())
    Page(r.title, back) {
        Caption(Schedule.repeatText(r) + " · " + Schedule.show(r.time))
        if (nextDate != null) {
            Text(
                "Next on " + nextDate.format(DateTimeFormatter.ofPattern("EEEE d MMM", Locale.ENGLISH)),
                color = Muted, fontSize = 14.sp
            )
        }
        if (r.phone.isNotBlank()) {
            Button(onClick = { dial(ctx, r.phone) }) { Text("Call " + r.phone) }
        }
        if (r.kind == "GO") {
            val lastTrip = Store.trips.filter { it.routineId == r.id }.maxByOrNull { it.start }
            if (lastTrip != null) {
                Panel {
                    Text("Last journey for this task", fontWeight = FontWeight.SemiBold)
                    Text(
                        vehicleName(lastTrip.vehicleId) + " · " + km(lastTrip.km) + " · " +
                            duration(lastTrip.end - lastTrip.start) +
                            (if (lastTrip.cost > 0.0) " · about " + money(lastTrip.cost) else ""),
                        fontSize = 13.sp, color = Muted
                    )
                }
            }
            Button(
                onClick = { go(Screen.PickVehicle(r.id)) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
            ) { Text("Start journey", fontWeight = FontWeight.Bold) }
        }
        if (r.steps.isNotEmpty()) {
            Caption("Prep steps")
            for (s in r.steps) {
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.title, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (s.daysBefore == 0) "Same day" else "${s.daysBefore} day(s) before",
                                fontSize = 13.sp, color = Muted
                            )
                        }
                        if (s.phone.isNotBlank()) {
                            Button(onClick = { dial(ctx, s.phone) }) { Text("Call") }
                        }
                    }
                }
            }
        }
        Button(onClick = { go(Screen.EditRoutine(r.id)) }, modifier = Modifier.fillMaxWidth()) { Text("Edit") }
        if (nextDate != null) {
            OutlinedButton(
                onClick = {
                    Store.skipped.add("${r.id}|$nextDate")
                    Store.save(ctx)
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Skip the next one") }
        }
        TextButton(onClick = {
            Alarms.cancel(ctx, r)
            Store.routines.remove(r)
            Store.save(ctx)
            back()
        }) { Text("Delete this task", color = Danger) }
    }
}

@Composable
fun EditRoutineScreen(id: String?, back: () -> Unit) {
    val ctx = LocalContext.current
    val existing = remember { Store.routines.firstOrNull { it.id == id } }
    var title by remember { mutableStateOf(existing?.title ?: "") }
    var kind by remember { mutableStateOf(existing?.kind ?: "CALL") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var time by remember { mutableStateOf(existing?.time ?: "") }
    var alarm by remember { mutableStateOf(existing?.alarm ?: false) }
    var error by remember { mutableStateOf("") }
    val days = remember { mutableStateListOf<Int>().apply { addAll(existing?.days ?: emptyList()) } }
    val steps = remember { mutableStateListOf<Step>().apply { addAll(existing?.steps ?: emptyList()) } }

    val kindLabels = listOf("Call", "Go somewhere", "Other")
    val kindCodes = listOf("CALL", "GO", "OTHER")
    val kindLabel = kindLabels[kindCodes.indexOf(kind).coerceAtLeast(0)]

    Page(if (existing == null) "New task" else "Edit task", back) {
        Caption("What kind?")
        Choices(kindLabels, listOf(kindLabel)) { kind = kindCodes[kindLabels.indexOf(it)] }

        TextInput("Title", title) { title = it }
        if (kind == "CALL") {
            PhoneField(phone) { phone = it }
        }

        Caption("Repeats every")
        Choices(Schedule.dayNames, days.map { Schedule.dayNames[it - 1] }) { name ->
            val d = Schedule.dayNames.indexOf(name) + 1
            if (d in days) days.remove(d) else days.add(d)
        }

        Caption("Time")
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { pickTime(ctx, time) { time = it } }) {
                Text(if (time.isEmpty()) "Any time. Tap to set" else Schedule.show(time))
            }
            if (time.isNotEmpty()) {
                TextButton(onClick = {
                    time = ""
                    alarm = false
                }) { Text("Clear") }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Alarm that rings until dismissed", modifier = Modifier.weight(1f))
            Switch(checked = alarm, onCheckedChange = { alarm = it }, enabled = time.isNotEmpty())
        }

        Caption("Prep steps (optional)")
        steps.forEachIndexed { i, s ->
            Panel {
                TextInput("Step, for example Call the temple", s.title) { steps[i] = steps[i].copy(title = it) }
                PhoneField(s.phone) { steps[i] = steps[i].copy(phone = it) }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Days before: ${s.daysBefore}", modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = {
                        if (steps[i].daysBefore > 0) steps[i] = steps[i].copy(daysBefore = steps[i].daysBefore - 1)
                    }) { Text("-") }
                    OutlinedButton(onClick = {
                        if (steps[i].daysBefore < 6) steps[i] = steps[i].copy(daysBefore = steps[i].daysBefore + 1)
                    }) { Text("+") }
                }
                TextButton(onClick = { steps.removeAt(i) }) { Text("Remove step", color = Danger) }
            }
        }
        OutlinedButton(onClick = { steps.add(Step()) }, modifier = Modifier.fillMaxWidth()) { Text("Add a prep step") }

        if (error.isNotEmpty()) Text(error, color = Danger)
        Button(
            onClick = {
                if (title.isBlank()) {
                    error = "Give the task a title."
                } else if (days.isEmpty()) {
                    error = "Pick at least one day."
                } else {
                    val saved = Routine(
                        id = existing?.id ?: newId(),
                        title = title.trim(),
                        kind = kind,
                        phone = if (kind == "CALL") phone.trim() else "",
                        days = days.sorted(),
                        time = time,
                        alarm = alarm && time.isNotEmpty(),
                        steps = steps.filter { it.title.isNotBlank() }
                    )
                    val at = Store.routines.indexOfFirst { it.id == saved.id }
                    if (at >= 0) Store.routines[at] = saved else Store.routines.add(saved)
                    Store.save(ctx)
                    back()
                }
            },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
        ) { Text("Save task", fontWeight = FontWeight.Bold) }
    }
}
