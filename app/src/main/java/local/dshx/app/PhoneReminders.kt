package local.dshx.app

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime
import java.util.UUID

internal class PhoneReminders(private val context: Context) {
    private val settings = context.getSharedPreferences("phone-reminders", Context.MODE_PRIVATE)
    private val alarms get() = context.getSystemService(AlarmManager::class.java)
    private val notifications get() = context.getSystemService(NotificationManager::class.java)

    fun register(operations: MutableMap<String, PhoneApiOperation>) = with(operations) {
        operation("reminders", "列出由 DSHX 管理的闹钟、提醒与倒计时") {
            PhoneReply.success().put("items", JSONArray(items())).put("scope", "dshx")
        }
        operation("reminder_write", "创建、更新或取消 DSHX 自管的提醒",
            "action" to "create、update 或 cancel", "id" to "更新或取消必填，条目编号",
            "kind" to "alarm、reminder 或 timer", "label" to "提醒文字",
            "at" to "带时区的绝对时间，alarm 和 reminder 使用", "seconds" to "timer 使用，1 到 86400") {
            val action = choice("action", setOf("create", "update", "cancel"))
            val previous = if (action == "create") {
                if (has("id")) invalidApi()
                if (items().size >= 100) throw PhoneFailure("limit_reached", "DSHX 提醒已达到上限")
                null
            } else item(text("id"))
            val id = previous?.getString("id") ?: UUID.randomUUID().toString()
            if (action == "cancel") {
                if (listOf("kind", "label", "at", "seconds").any(::has)) invalidApi()
                dispatch()
                if (!settings.edit().remove(id).commit()) writeFailed()
                alarms.cancel(pending(id))
                notifications.cancel(id, 1)
                return@operation PhoneReply.success().put("id", id).put("result", "cancelled")
            }
            val kind = choice("kind", setOf("alarm", "reminder", "timer"))
            val label = text("label", "").takeIf { it.length <= 200 } ?: invalidApi()
            val now = System.currentTimeMillis()
            val trigger = if (kind == "timer") {
                if (has("at")) invalidApi()
                now + int("seconds", 1..86400) * 1000L
            } else {
                if (has("seconds")) invalidApi()
                runCatching { OffsetDateTime.parse(text("at")).toInstant().toEpochMilli() }.getOrElse { invalidApi() }
                    .takeIf { it > now && it - now <= 366L * 86400000 } ?: invalidApi()
            }
            if (Build.VERSION.SDK_INT >= 31 && !alarms.canScheduleExactAlarms())
                throw PhoneFailure("permission_required", "请在 Android 设置中允许 DSHX 使用闹钟和提醒")
            val channel = channel(kind)
            if (!notifications.areNotificationsEnabled() ||
                Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ||
                notifications.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE)
                throw PhoneFailure("permission_required", "请在 Android 设置中允许 DSHX 的提醒通知")
            val record = JSONObject().put("id", id).put("kind", kind).put("label", label).put("triggerAtMs", trigger)
            dispatch()
            if (!settings.edit().putString(id, record.toString()).commit()) writeFailed()
            try { schedule(record) }
            catch (error: RuntimeException) {
                val rollback = settings.edit()
                if (previous == null) rollback.remove(id) else rollback.putString(id, previous.toString())
                rollback.commit()
                throw error
            }
            PhoneReply.success().put("id", id).put("triggerAtMs", trigger).put("result", "scheduled").put("scope", "dshx")
        }
        operation("stopwatch", "管理 DSHX 秒表", "action" to "可选，status、start、pause 或 reset") {
            val action = choice("action", setOf("status", "start", "pause", "reset"), "status")
            val now = SystemClock.elapsedRealtime()
            val since = settings.getLong("stopwatch_start", -1)
            val running = since in 0..now && settings.getInt("stopwatch_boot", -1) == boot()
            val saved = settings.getLong("stopwatch_elapsed", 0)
            val elapsed = saved + if (running) now - since else 0
            if (action == "status") return@operation stopwatch(running, elapsed)
            if (action == "start" && running || action == "pause" && !running) return@operation stopwatch(running, elapsed)
            val start = action == "start"
            val duration = if (action == "reset") 0 else elapsed
            dispatch()
            if (!settings.edit().putLong("stopwatch_start", if (start) now else -1)
                    .putInt("stopwatch_boot", boot()).putLong("stopwatch_elapsed", duration).commit()) writeFailed()
            stopwatch(start, duration)
        }
    }

    private fun boot() = android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, 0)
    private fun stopwatch(running: Boolean, elapsed: Long) = PhoneReply.success().put("running", running).put("elapsedMs", elapsed)
    private fun writeFailed(): Nothing = throw PhoneFailure("write_failed", "无法保存 DSHX 提醒")
    private fun items(): List<JSONObject> = settings.all.values.filterIsInstance<String>().mapNotNull {
        runCatching { JSONObject(it) }.getOrNull()
    }.sortedBy { it.optLong("triggerAtMs") }

    private fun item(id: String): JSONObject {
        if (!PhoneFiles.validExportId(id)) invalidApi()
        return settings.getString(id, null)?.let(::JSONObject) ?: throw PhoneFailure("reminder_unavailable", "指定提醒不存在或已到期")
    }

    private fun pending(id: String) = PendingIntent.getBroadcast(context, 0,
        Intent(context, PhoneReminderReceiver::class.java).setData(Uri.fromParts("dshx-reminder", id, null)),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun schedule(row: JSONObject) {
        val id = row.getString("id")
        val trigger = row.getLong("triggerAtMs")
        if (row.getString("kind") == "alarm")
            alarms.setAlarmClock(AlarmManager.AlarmClockInfo(trigger, openApp()), pending(id))
        else alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pending(id))
    }

    private fun openApp() = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun channel(kind: String): String {
        val id = if (kind == "alarm" || kind == "timer") "phone-api-alarm" else "phone-api-reminder"
        if (notifications.getNotificationChannel(id) == null) {
            val alarm = id == "phone-api-alarm"
            val channel = NotificationChannel(id, if (alarm) "DSHX 闹钟与倒计时" else "DSHX 提醒", NotificationManager.IMPORTANCE_HIGH)
            if (alarm) {
                channel.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
                channel.enableVibration(true)
            }
            notifications.createNotificationChannel(channel)
        }
        return id
    }

    fun restore() {
        for (record in items()) {
            if (record.getLong("triggerAtMs") <= System.currentTimeMillis()) {
                settings.edit().remove(record.getString("id")).apply()
            } else runCatching { schedule(record) }
        }
    }

    fun fire(id: String) {
        val record = runCatching { item(id) }.getOrNull() ?: return
        if (record.getLong("triggerAtMs") > System.currentTimeMillis() + 1_000) return
        settings.edit().remove(id).apply()
        val kind = record.getString("kind")
        val title = when (kind) { "alarm" -> "DSHX 闹钟"; "timer" -> "DSHX 倒计时结束"; else -> "DSHX 提醒" }
        notifications.notify(id, 1, Notification.Builder(context, channel(kind))
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle(title)
            .setContentText(record.getString("label").ifEmpty { title }).setContentIntent(openApp()).setAutoCancel(true).build())
    }
}

class PhoneReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminders = PhoneReminders(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) reminders.restore()
        else intent.data?.takeIf { it.scheme == "dshx-reminder" }?.schemeSpecificPart?.let(reminders::fire)
    }
}
