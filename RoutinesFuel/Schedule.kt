package com.routinesfuel.app

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One thing to do on one date: either a routine itself or one of its prep steps. */
data class Item(
    val key: String,
    val routineId: String,
    val title: String,
    val sub: String,
    val phone: String,
    val time: String,
    val date: LocalDate,
    val isPrep: Boolean
)

object Schedule {
    val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

    fun parseTime(s: String): LocalTime? = try {
        LocalTime.parse(s)
    } catch (e: Exception) {
        null
    }

    fun show(time: String): String {
        val t = parseTime(time) ?: return "Any time"
        return t.format(DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH))
    }

    fun repeatText(r: Routine): String = when {
        r.days.isEmpty() -> "No days set"
        r.days.size == 7 -> "Every day"
        else -> "Every " + r.days.sorted().joinToString(", ") { dayNames[it - 1] }
    }

    private fun happensOn(r: Routine, d: LocalDate): Boolean =
        d.dayOfWeek.value in r.days && "${r.id}|$d" !in Store.skipped

    /** Everything due on a date. Prep steps appear on the day they should be done, not the visit day. */
    fun itemsOn(date: LocalDate): List<Item> {
        val out = ArrayList<Item>()
        for (r in Store.routines) {
            if (happensOn(r, date)) {
                out.add(Item("${r.id}|$date", r.id, r.title, repeatText(r), r.phone, r.time, date, false))
            }
            for (s in r.steps) {
                val target = date.plusDays(s.daysBefore.toLong())
                if (happensOn(r, target)) {
                    val day = dayNames[target.dayOfWeek.value - 1]
                    out.add(Item("${r.id}/${s.id}|$date", r.id, s.title, "Prep for ${r.title} on $day", s.phone, "", date, true))
                }
            }
        }
        return out.sortedWith(compareBy({ it.time.isNotEmpty() }, { it.time }))
    }

    fun nextOccurrence(r: Routine, from: LocalDate): LocalDate? {
        for (i in 0..13) {
            val d = from.plusDays(i.toLong())
            if (happensOn(r, d)) return d
        }
        return null
    }

    /** The next moment this routine's alarm should ring, or null if it has no alarm. */
    fun nextAlarmMillis(r: Routine, now: LocalDateTime): Long? {
        if (!r.alarm) return null
        val t = parseTime(r.time) ?: return null
        for (i in 0..13) {
            val d = now.toLocalDate().plusDays(i.toLong())
            if (happensOn(r, d)) {
                val at = LocalDateTime.of(d, t)
                if (at.isAfter(now)) return at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            }
        }
        return null
    }
}
