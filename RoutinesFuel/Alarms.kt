package com.routinesfuel.app

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

object Alarms {
    private const val CH_ALARM = "alarm_v1"
    private const val CH_INFO = "info_v1"
    private const val CH_RIDE = "ride_v1"
    private const val CH_ASK = "ask_v1"
    const val ASK_ID = 700020
    const val FUEL_ID = 700030
    const val RIDE_ID = 700040
    private const val FLAGS = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    private const val SUMMARY_CODE = 900001
    private const val SUMMARY_HOUR = 20

    fun channels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val alarm = NotificationChannel(CH_ALARM, "Task alarms", NotificationManager.IMPORTANCE_HIGH)
        alarm.setSound(
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        alarm.enableVibration(true)
        nm.createNotificationChannel(alarm)
        nm.createNotificationChannel(
            NotificationChannel(CH_INFO, "Summaries and reminders", NotificationManager.IMPORTANCE_DEFAULT)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_RIDE, "Ride recording", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ASK, "Ride and fuel prompts", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    private fun manager(ctx: Context): AlarmManager = ctx.getSystemService(AlarmManager::class.java)

    private fun intent(ctx: Context, kind: String, id: String, title: String): Intent =
        Intent(ctx, AlarmReceiver::class.java)
            .setAction("com.routinesfuel.app.$kind.$id")
            .putExtra("kind", kind)
            .putExtra("id", id)
            .putExtra("title", title)

    private fun pending(ctx: Context, code: Int, i: Intent): PendingIntent =
        PendingIntent.getBroadcast(ctx, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    private fun setAt(ctx: Context, millis: Long, p: PendingIntent) {
        val am = manager(ctx)
        val exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        try {
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, p)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, p)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, p)
        }
    }

    private fun millis(at: LocalDateTime): Long = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Sets the next alarm for every routine and the next evening summary. Safe to call any number of times. */
    fun scheduleAll(ctx: Context) {
        val now = LocalDateTime.now()
        for (r in Store.routines) {
            val at = Schedule.nextAlarmMillis(r, now)
            val p = pending(ctx, r.id.hashCode(), intent(ctx, "alarm", r.id, r.title))
            if (at != null) setAt(ctx, at, p) else manager(ctx).cancel(p)
        }
        var summary = LocalDateTime.of(now.toLocalDate(), LocalTime.of(SUMMARY_HOUR, 0))
        if (!summary.isAfter(now)) summary = summary.plusDays(1)
        setAt(ctx, millis(summary), pending(ctx, SUMMARY_CODE, intent(ctx, "summary", "summary", "")))
    }

    fun cancel(ctx: Context, r: Routine) {
        manager(ctx).cancel(pending(ctx, r.id.hashCode(), intent(ctx, "alarm", r.id, r.title)))
    }

    /** A single alarm some minutes from now, used for snooze and for "no answer, remind me later". */
    fun oneOff(ctx: Context, title: String, minutes: Int) {
        val id = "once" + System.currentTimeMillis()
        setAt(
            ctx,
            System.currentTimeMillis() + minutes * 60_000L,
            pending(ctx, id.hashCode(), intent(ctx, "alarm", id, title))
        )
    }

    /** Shows the alarm: a full-screen page on a locked phone, and a sound that repeats until dismissed. */
    fun ring(ctx: Context, id: String, title: String) {
        val open = Intent(ctx, AlarmActivity::class.java)
            .setAction("com.routinesfuel.app.ring.$id")
            .putExtra("id", id)
            .putExtra("title", title)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val full = PendingIntent.getActivity(
            ctx, id.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(ctx, CH_ALARM)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText("Tap to open. It keeps ringing until you dismiss it.")
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setContentIntent(full)
            .setFullScreenIntent(full, true)
            .build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
        ctx.getSystemService(NotificationManager::class.java).notify(id.hashCode(), n)
    }

    private fun openApp(ctx: Context, action: String): Intent =
        Intent(ctx, MainActivity::class.java)
            .setAction("com.routinesfuel.app.$action")
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)

    /** The permanent notification shown while a ride is being recorded. */
    fun rideNote(ctx: Context, name: String): Notification {
        val open = PendingIntent.getActivity(ctx, 700010, openApp(ctx, "open.ride").putExtra("nav", "ride"), FLAGS)
        val stop = PendingIntent.getService(
            ctx, 700011, Intent(ctx, RideService::class.java).setAction(RideService.ACTION_STOP), FLAGS
        )
        val none: Icon? = null
        return Notification.Builder(ctx, CH_RIDE)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Recording ride · $name")
            .setContentText("Tap to see the live odometer.")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(none, "End ride", stop).build())
            .build()
    }

    /** Asked when the phone notices driving: one button per vehicle, so one tap starts the ride. */
    fun askVehicle(ctx: Context) {
        val pick = PendingIntent.getActivity(ctx, 700012, openApp(ctx, "open.pick").putExtra("nav", "pick"), FLAGS)
        val none: Icon? = null
        val b = Notification.Builder(ctx, CH_ASK)
            .setSmallIcon(android.R.drawable.ic_menu_directions)
            .setContentTitle("Which vehicle are you riding now?")
            .setContentText("Tap a vehicle to start recording.")
            .setContentIntent(pick)
            .setAutoCancel(true)
            .setTimeoutAfter(10 * 60_000L)
        Store.vehicles.take(3).forEachIndexed { i, v ->
            val start = PendingIntent.getActivity(
                ctx, 700100 + i, openApp(ctx, "ride.${v.id}").putExtra("rideVehicle", v.id), FLAGS
            )
            b.addAction(Notification.Action.Builder(none, v.name, start).build())
        }
        ctx.getSystemService(NotificationManager::class.java).notify(ASK_ID, b.build())
    }

    /** Asked when a ride stops at a fuel station found on the map. */
    fun askFuel(ctx: Context, vehicleId: String, station: String, lat: Double, lon: Double) {
        val open = PendingIntent.getActivity(
            ctx, 700013,
            openApp(ctx, "open.fuel")
                .putExtra("nav", "fuel").putExtra("vehicleId", vehicleId)
                .putExtra("station", station).putExtra("lat", lat).putExtra("lon", lon),
            FLAGS
        )
        val n = Notification.Builder(ctx, CH_ASK)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Filling fuel at $station?")
            .setContentText("Tap and enter the amount. The rest is filled in.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setTimeoutAfter(30 * 60_000L)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(FUEL_ID, n)
    }

    /** A break or water reminder during a ride. */
    fun remind(ctx: Context, title: String, text: String) {
        val open = PendingIntent.getActivity(ctx, 700014, openApp(ctx, "open.ride").putExtra("nav", "ride"), FLAGS)
        val n = Notification.Builder(ctx, CH_ASK)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(title.hashCode(), n)
    }

    fun dismiss(ctx: Context, id: String) {
        ctx.getSystemService(NotificationManager::class.java).cancel(id.hashCode())
    }

    /** The 8 pm notification: tomorrow's items, a week count on Sundays, and documents expiring soon. */
    fun summary(ctx: Context) {
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)
        val items = Schedule.itemsOn(tomorrow)
        val lines = ArrayList<String>()
        if (items.isEmpty()) {
            lines.add("Nothing planned for tomorrow.")
        } else {
            for (item in items) lines.add(Schedule.show(item.time) + ": " + item.title)
        }
        if (today.dayOfWeek == DayOfWeek.SUNDAY) {
            var count = 0
            for (i in 1..7) count += Schedule.itemsOn(today.plusDays(i.toLong())).size
            lines.add("This coming week: $count activities.")
        }
        for (d in Store.docs) {
            val left = d.expiry - today.toEpochDay()
            if (left in 0L..30L) lines.add("${docOwnerName(d)} ${d.type} expires in $left days.")
            if (left < 0) lines.add("${docOwnerName(d)} ${d.type} has expired.")
        }
        val open = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (items.isEmpty()) "Tomorrow is free" else "Tomorrow has ${items.size} things"
        val n = Notification.Builder(ctx, CH_INFO)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(title)
            .setContentText(lines.first())
            .setStyle(Notification.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(SUMMARY_CODE, n)
    }
}

fun docOwnerName(d: Doc): String =
    if (d.ownerId == "me") "Your" else (Store.vehicles.firstOrNull { it.id == d.ownerId }?.name ?: "Vehicle")

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.load(ctx)
        Alarms.channels(ctx)
        val id = intent.getStringExtra("id") ?: "alarm"
        val title = intent.getStringExtra("title") ?: "Reminder"
        if (intent.getStringExtra("kind") == "summary") Alarms.summary(ctx) else Alarms.ring(ctx, id, title)
        Alarms.scheduleAll(ctx)
    }
}

/** Alarms are lost when the phone restarts, so they are set again here. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Store.load(ctx)
        Alarms.channels(ctx)
        Alarms.scheduleAll(ctx)
        Detect.register(ctx)
    }
}
