package local.dshx.app

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.Settings
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.util.ArrayList

/** 只构造预先定义的公开 Android 请求，参数不能指定任意 Intent 或组件。 */
internal class AndroidActions(private val context: Context, private val device: PhoneDevice) {
    private data class Fields(val required: Set<String>, val optional: Set<String> = emptySet())
    fun names() = methods.toList()

    fun validate(method: String, args: JSONObject) {
        val fields = actions.getValue(method)
        if (fields.required.any { !args.has(it) } || args.keys().asSequence().any { it !in fields.required + fields.optional }) invalid()
        request(method, args)
    }

    fun execute(method: String, args: JSONObject, check: () -> Unit, dispatch: () -> Unit): JSONObject {
        check()
        if (method == "next_alarm") {
            val next = context.getSystemService(AlarmManager::class.java).nextAlarmClock
            return PhoneReply.success().put("triggerAtMs", next?.triggerTime ?: JSONObject.NULL)
                .put("zone", java.time.ZoneId.systemDefault().id)
        }
        val request = requireNotNull(request(method, args))
        device.launch(request, check, dispatch)
        val state = when (method) {
            "set_alarm", "set_timer" -> "submitted"
            "calendar_event", "dial", "sms_draft", "email_draft", "add_contact" -> "awaiting_user"
            else -> "opened"
        }
        return PhoneReply.success().put("accepted", true).put("result", state)
    }

    private fun request(method: String, args: JSONObject): Intent? {
        fun string(key: String, optional: Boolean = false): String {
            if (optional && !args.has(key)) return ""
            val value = args.opt(key) as? String ?: invalid()
            PhoneService.requireInput(value)
            if (!optional && value.isBlank()) invalid()
            return value
        }
        fun integer(key: String, range: IntRange): Int {
            val value = args.opt(key) as? Number ?: invalid()
            return value.toInt().takeIf { it in range && value.toDouble() == it.toDouble() } ?: invalid()
        }
        fun number(optional: Boolean = false): String {
            val value = string("number", optional)
            if (value.isEmpty() && optional) return value
            if (!value.matches(Regex("\\+?[0-9][0-9 ()-]{0,39}"))) invalid()
            return value.filter { it.isDigit() || it == '+' }
        }
        fun instant(key: String): Long = runCatching { OffsetDateTime.parse(string(key)).toInstant().toEpochMilli() }.getOrElse { invalid() }
        return when (method) {
            "set_alarm" -> {
                val hour = integer("hour", 0..23)
                val minute = integer("minute", 0..59)
                val label = string("label", optional = true)
                if (args.has("date") == args.has("days")) invalid()
                val intent = Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, hour)
                    .putExtra(AlarmClock.EXTRA_MINUTES, minute).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                    .putExtra(AlarmClock.EXTRA_MESSAGE, label)
                if (args.has("ringtone")) {
                    if (string("ringtone") != "silent") invalid()
                    intent.putExtra(AlarmClock.EXTRA_RINGTONE, AlarmClock.VALUE_RINGTONE_SILENT)
                }
                if (args.has("vibrate")) intent.putExtra(AlarmClock.EXTRA_VIBRATE, args.opt("vibrate") as? Boolean ?: invalid())
                if (args.has("date")) {
                    val date = runCatching { LocalDate.parse(string("date")) }.getOrElse { invalid() }
                    val now = ZonedDateTime.now()
                    val at = LocalTime.of(hour, minute)
                    val today = now.toLocalDate()
                    val next = if (now.toLocalTime() < at) today else today.plusDays(1)
                    if (date != next || now.zone.rules.getValidOffsets(date.atTime(at)).size != 1) {
                        throw PhoneFailure("date_requires_clock_ui", "标准闹钟接口无法准确表达这个日期或当地时间，请在时钟中使用指定日期")
                    }
                } else {
                    val days = args.optJSONArray("days") ?: invalid()
                    val isoDays = (0 until days.length()).map { index ->
                        val value = days.opt(index) as? Number ?: invalid()
                        val day = value.toInt()
                        if (day !in 1..7 || value.toDouble() != day.toDouble()) invalid()
                        DayOfWeek.of(day).value % 7 + 1
                    }
                    if (isoDays.isEmpty() || isoDays.size > 7 || isoDays.size != isoDays.distinct().size) invalid()
                    intent.putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, ArrayList(isoDays))
                }
                intent
            }
            "set_timer" -> Intent(AlarmClock.ACTION_SET_TIMER).putExtra(AlarmClock.EXTRA_LENGTH, integer("seconds", 1..86400))
                .putExtra(AlarmClock.EXTRA_MESSAGE, string("label", optional = true)).putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            "show_alarms" -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
            "show_timers" -> Intent(AlarmClock.ACTION_SHOW_TIMERS)
            "next_alarm" -> null
            "calendar_event" -> {
                val start = instant("start")
                val end = instant("end")
                if (end <= start) invalid()
                Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                    .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end).putExtra(CalendarContract.Events.TITLE, string("title"))
                    .putExtra(CalendarContract.Events.EVENT_LOCATION, string("location", optional = true))
                    .putExtra(CalendarContract.Events.DESCRIPTION, string("description", optional = true))
            }
            "dial" -> Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number(), null))
            "sms_draft" -> Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number(), null))
                .putExtra("sms_body", string("body", optional = true))
            "email_draft" -> {
                val address = string("address")
                if (!address.matches(Regex("[A-Za-z0-9._+%-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}"))) invalid()
                Intent(Intent.ACTION_SENDTO, Uri.fromParts("mailto", address, null))
                    .putExtra(Intent.EXTRA_SUBJECT, string("subject", optional = true))
                    .putExtra(Intent.EXTRA_TEXT, string("body", optional = true))
            }
            "add_contact" -> Intent(Intent.ACTION_INSERT).setType(ContactsContract.Contacts.CONTENT_TYPE)
                .putExtra(ContactsContract.Intents.Insert.NAME, string("name"))
                .putExtra(ContactsContract.Intents.Insert.PHONE, number(optional = true))
            "map" -> Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=${Uri.encode(string("query"))}"))
            "settings" -> Intent(settings.getValue(string("page").takeIf { it in settings } ?: invalid()))
            else -> error("Unknown Android action")
        }
    }

    companion object {
        private val settings = mapOf("general" to Settings.ACTION_SETTINGS, "wifi" to Settings.ACTION_WIFI_SETTINGS,
            "bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS, "date" to Settings.ACTION_DATE_SETTINGS,
            "sound" to Settings.ACTION_SOUND_SETTINGS, "display" to Settings.ACTION_DISPLAY_SETTINGS,
            "accessibility" to Settings.ACTION_ACCESSIBILITY_SETTINGS, "location" to Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        private val actions = mapOf(
            "set_alarm" to Fields(setOf("hour", "minute"), setOf("date", "days", "label", "ringtone", "vibrate")),
            "set_timer" to Fields(setOf("seconds"), setOf("label")),
            "show_alarms" to Fields(emptySet()), "show_timers" to Fields(emptySet()), "next_alarm" to Fields(emptySet()),
            "calendar_event" to Fields(setOf("title", "start", "end"), setOf("location", "description")),
            "dial" to Fields(setOf("number")), "sms_draft" to Fields(setOf("number"), setOf("body")),
            "email_draft" to Fields(setOf("address"), setOf("subject", "body")),
            "add_contact" to Fields(setOf("name"), setOf("number")), "map" to Fields(setOf("query")),
            "settings" to Fields(setOf("page")),
        )
        val methods = actions.keys
        private fun invalid(): Nothing = throw PhoneFailure("invalid_args", "Android 操作参数缺失、类型错误或超出范围")
    }
}
