@file:OptIn(ExperimentalMaterial3Api::class)

package com.routinesfuel.app

import android.app.Activity
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

val Ink = Color(0xFF14201C)
val Ground = Color(0xFFF4F6F5)
val Deep = Color(0xFF0F3D35)
val Teal = Color(0xFF0F6B5C)
val Gold = Color(0xFFF2B01E)
val Muted = Color(0xFF51615C)
val Soft = Color(0xFFE3EBE8)
val Danger = Color(0xFF8C1D12)

@Composable
fun Caption(text: String) {
    Text(text.uppercase(), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Muted)
}

@Composable
fun TextInput(
    label: String,
    value: String,
    modifier: Modifier = Modifier.fillMaxWidth(),
    number: Boolean = false,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = modifier,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text)
    )
}

/** A row of chips. Works for single choice and multi choice; the caller decides what a tap does. */
@Composable
fun Choices(options: List<String>, selected: List<String>, onToggle: (String) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        for (o in options) {
            FilterChip(selected = o in selected, onClick = { onToggle(o) }, label = { Text(o) })
        }
    }
}

@Composable
fun Page(title: String, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Ground)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (onBack != null) {
            TextButton(onClick = onBack) { Text("‹ Back") }
        }
        Text(title, fontSize = 30.sp, fontWeight = FontWeight.Bold, color = Ink)
        content()
    }
}

@Composable
fun Panel(dark: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    var m: Modifier = Modifier.fillMaxWidth()
    if (onClick != null) m = m.clickable(onClick = onClick)
    Card(
        modifier = m,
        colors = CardDefaults.cardColors(
            containerColor = if (dark) Deep else Color.White,
            contentColor = if (dark) Color.White else Ink
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            content = content
        )
    }
}

/** A phone number box with a button that fills it from the phone's contacts. */
@Composable
fun PhoneField(value: String, onChange: (String) -> Unit) {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val uri = res.data?.data
        if (res.resultCode == Activity.RESULT_OK && uri != null) {
            try {
                ctx.contentResolver.query(
                    uri, arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, null
                )?.use { c ->
                    if (c.moveToFirst()) onChange(c.getString(0) ?: "")
                }
            } catch (e: Exception) {
                // The number can still be typed by hand.
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextInput("Phone number", value, modifier = Modifier.weight(1f), onChange = onChange)
        OutlinedButton(onClick = {
            try {
                launcher.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
            } catch (e: Exception) {
                // No contacts app available.
            }
        }) { Text("Contacts") }
    }
}

fun money(v: Double): String = "₹" + String.format(Locale("en", "IN"), "%,.0f", v)

fun money2(v: Double): String = "₹" + String.format(Locale("en", "IN"), "%,.2f", v)

fun km(v: Double): String = String.format(Locale("en", "IN"), "%,.1f km", v)

fun showDate(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))

fun pickDate(ctx: Context, initial: LocalDate, onPick: (LocalDate) -> Unit) {
    DatePickerDialog(
        ctx,
        { _, y, m, d -> onPick(LocalDate.of(y, m + 1, d)) },
        initial.year, initial.monthValue - 1, initial.dayOfMonth
    ).show()
}

fun pickTime(ctx: Context, initial: String, onPick: (String) -> Unit) {
    val t = Schedule.parseTime(initial) ?: LocalTime.of(9, 0)
    TimePickerDialog(
        ctx,
        { _, h, m -> onPick(String.format(Locale.US, "%02d:%02d", h, m)) },
        t.hour, t.minute, false
    ).show()
}

fun dial(ctx: Context, phone: String) {
    try {
        ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + phone.trim())))
    } catch (e: Exception) {
        // No dialer available.
    }
}

/** Turns "MM/YYYY" into an age such as "6 y 2 m". Returns an empty string when it cannot be read. */
fun ageText(monthYear: String): String {
    val parts = monthYear.trim().split("/")
    if (parts.size != 2) return ""
    val m = parts[0].trim().toIntOrNull() ?: return ""
    val y = parts[1].trim().toIntOrNull() ?: return ""
    if (m !in 1..12) return ""
    val now = LocalDate.now()
    val months = (now.year - y) * 12 + (now.monthValue - m)
    if (months < 0) return ""
    return "${months / 12} y ${months % 12} m"
}
