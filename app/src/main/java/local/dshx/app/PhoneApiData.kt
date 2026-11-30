package local.dshx.app

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.provider.CallLog
import android.provider.Telephony
import android.telephony.SmsManager
import org.json.JSONArray
import org.json.JSONObject
import java.time.OffsetDateTime

internal class PhoneApiData(private val context: Context, private val device: PhoneDevice) {
    private val resolver get() = context.contentResolver

    fun register(operations: MutableMap<String, PhoneApiOperation>) = with(operations) {
        operation("calendars", "列出可访问日历和写入权限", background = true) {
            permission(Manifest.permission.READ_CALENDAR, "允许读取日历")
            val c = CalendarContract.Calendars.CONTENT_URI
            rows(c, arrayOf("_id", "calendar_displayName", "calendar_access_level"), limit = 80) {
                JSONObject().put("id", it.getLong(0)).put("name", it.getString(1).orEmpty().take(200))
                    .put("writable", it.getInt(2) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR)
            }
        }
        operation("calendar_query", "按时间范围查询日程实例，包含重复日程", "start" to "带时区的开始时间",
            "end" to "带时区的结束时间", "query" to "可选，标题关键词", background = true) {
            permission(Manifest.permission.READ_CALENDAR, "允许读取日历")
            val (start, end) = timeRange()
            if (end - start > 366L * 86400000) invalidApi()
            val uri = ContentUris.appendId(CalendarContract.Instances.CONTENT_URI.buildUpon(), start)
                .let { ContentUris.appendId(it, end) }.build()
            val query = text("query", "")
            rows(uri, arrayOf("event_id", "calendar_id", "title", "begin", "end", "eventLocation"),
                sort = "begin ASC", limit = 100, accept = { it.getString(2).orEmpty().contains(query, true) }) {
                JSONObject().put("id", it.getLong(0)).put("calendarId", it.getLong(1)).put("title", it.getString(2).orEmpty().take(300))
                    .put("startMs", it.getLong(3)).put("endMs", it.getLong(4)).put("location", it.getString(5).orEmpty().take(300))
            }
        }
        operation("calendar_write", "创建、改期或删除一条日历事件",
            "action" to "create、update 或 delete", "id" to "现有事件编号，修改或删除必填",
            "calendarId" to "目标日历编号，创建必填", "title" to "事件标题",
            "start" to "带时区的开始时间", "end" to "带时区的结束时间",
            "location" to "可选地点", "description" to "可选说明", "repeat" to "none、daily、weekly 或 monthly",
            "remindMinutes" to "创建时可选，提前 0 到 10080 分钟提醒", background = true) {
            val action = choice("action", calendarWrites)
            permission(Manifest.permission.WRITE_CALENDAR, "允许写入日历")
            val events = CalendarContract.Events.CONTENT_URI
            val id = if (action == "create") null else number("id", 1L..Long.MAX_VALUE)
            val uri = id?.let { ContentUris.withAppendedId(events, it) }
            if (action == "delete") {
                if (listOf("calendarId", "title", "start", "end", "location", "description", "repeat", "remindMinutes").any(::has)) invalidApi()
                dispatch()
                val count = resolver.delete(requireNotNull(uri), null, null)
                return@operation changed(count, "deleted")
            }
            val values = ContentValues()
            val create = action == "create"
            if (!create && (has("calendarId") || has("remindMinutes")) || create && has("id")) invalidApi()
            if (create) values.put("calendar_id", number("calendarId", 1L..Long.MAX_VALUE))
            if (create || has("title")) values.put("title", text("title"))
            if (create || has("start") || has("end") || has("repeat")) {
                val (start, end) = timeRange()
                values.put("dtstart", start)
                values.put("eventTimezone", OffsetDateTime.parse(text("start")).offset.id.let { if (it == "Z") "UTC" else "GMT$it" })
                val repeat = if (create || has("repeat")) repeats.getValue(choice("repeat", repeats.keys, "none")) else {
                    permission(Manifest.permission.READ_CALENDAR, "允许读取日历")
                    resolver.query(requireNotNull(uri), arrayOf("rrule"), null, null, null)?.use {
                        if (!it.moveToFirst()) throw PhoneFailure("event_unavailable", "事件已变更或不可访问")
                        it.getString(0).orEmpty()
                    } ?: throw PhoneFailure("provider_unavailable", "Android 数据提供方不可用")
                }
                if (repeat.isEmpty()) {
                    values.put("dtend", end)
                    values.putNull("rrule")
                    values.putNull("duration")
                } else {
                    values.putNull("dtend")
                    values.put("rrule", repeat)
                    values.put("duration", "PT${(end - start + 999) / 1000}S")
                }
            }
            if (has("location")) values.put("eventLocation", text("location", ""))
            if (has("description")) values.put("description", text("description", ""))
            if (values.size() == 0) invalidApi()
            val reminder = if (has("remindMinutes")) int("remindMinutes", 0..10080) else null
            dispatch()
            if (!create) return@operation changed(resolver.update(requireNotNull(uri), values, null, null), "updated")
            val batch = arrayListOf(android.content.ContentProviderOperation.newInsert(events).withValues(values).build())
            if (reminder != null) batch.add(android.content.ContentProviderOperation.newInsert(CalendarContract.Reminders.CONTENT_URI)
                .withValueBackReference("event_id", 0).withValue("minutes", reminder)
                .withValue("method", CalendarContract.Reminders.METHOD_ALERT).build())
            val created = resolver.applyBatch(CalendarContract.AUTHORITY, batch).firstOrNull()?.uri
                ?: throw PhoneFailure("write_failed", "日历提供方未创建事件")
            PhoneReply.success().put("id", ContentUris.parseId(created)).put("result", "created")
        }
        operation("contacts_query", "按姓名或电话号码查找联系人", "query" to "姓名关键词或电话号码",
            "by" to "name 或 number，默认 name", background = true) {
            permission(Manifest.permission.READ_CONTACTS, "允许读取联系人")
            val byNumber = choice("by", setOf("name", "number"), "name") == "number"
            val base = if (byNumber) ContactsContract.PhoneLookup.CONTENT_FILTER_URI else ContactsContract.Contacts.CONTENT_FILTER_URI
            val query = text("query")
            val id = if (byNumber) ContactsContract.PhoneLookup.CONTACT_ID else ContactsContract.Contacts._ID
            rows(Uri.withAppendedPath(base, Uri.encode(query)), arrayOf(id, "display_name", "has_phone_number"), limit = 50) {
                JSONObject().put("id", it.getLong(0)).put("name", it.getString(1).orEmpty().take(300))
                    .put("hasPhone", it.getInt(2) != 0)
            }
        }
        operation("contact_export", "把一个联系人的电子名片导出到工作区", "id" to "联系人编号", background = true) {
            permission(Manifest.permission.READ_CONTACTS, "允许读取联系人")
            if (!device.allowed("files")) throw PhoneFailure("capability_disabled", "请允许手机文件操作")
            val contact = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, number("id", 1L..Long.MAX_VALUE))
            val lookup = resolver.query(contact, arrayOf(ContactsContract.Contacts.LOOKUP_KEY), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: throw PhoneFailure("contact_unavailable", "找不到联系人")
            val uri = Uri.withAppendedPath(ContactsContract.Contacts.CONTENT_VCARD_URI, Uri.encode(lookup))
            device.files.importSelection(uri, { check() }, "text/x-vcard")
        }
        operation("contact_numbers", "查询一个联系人的电话号码", "id" to "联系人编号", background = true) {
            permission(Manifest.permission.READ_CONTACTS, "允许读取联系人")
            rows(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf("data1", "data2"),
                "contact_id = ?", arrayOf(number("id", 1L..Long.MAX_VALUE).toString()), limit = 30) {
                JSONObject().put("number", it.getString(0).orEmpty().take(100)).put("type", it.getInt(1))
            }
        }
        operation("contact_delete", "删除一个明确指定的联系人", "id" to "联系人编号", background = true) {
            permission(Manifest.permission.WRITE_CONTACTS, "允许写入联系人")
            val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, number("id", 1L..Long.MAX_VALUE))
            dispatch()
            changed(resolver.delete(uri, null, null), "deleted")
        }
        operation("call_number", "直接拨出用户指定的普通电话号码", "number" to "电话号码") {
            val target = phoneNumber()
            permission(Manifest.permission.CALL_PHONE, "允许拨打电话")
            if (android.telephony.PhoneNumberUtils.isEmergencyNumber(target)) {
                throw PhoneFailure("dialer_required", "紧急号码请使用系统拨号盘")
            }
            launch(device, Intent(Intent.ACTION_CALL, Uri.fromParts("tel", target, null)), "submitted")
        }
        operation("send_sms", "向一个明确指定的号码提交短信", "number" to "电话号码", "body" to "正文") {
            val target = phoneNumber()
            val body = text("body")
            permission(Manifest.permission.SEND_SMS, "允许发送短信")
            val sms = if (android.os.Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java) else SmsManager.getDefault()
            val parts = sms.divideMessage(body)
            dispatch()
            if (parts.size == 1) sms.sendTextMessage(target, null, body, null, null)
            else sms.sendMultipartTextMessage(target, null, parts, null, null)
            PhoneReply.success().put("result", "submitted").put("parts", parts.size)
        }
        operation("sms_query", "读取最近的短信", "limit" to "1 到 50，默认 20", background = true) {
            permission(Manifest.permission.READ_SMS, "允许读取短信")
            rows(Telephony.Sms.CONTENT_URI, arrayOf("_id", "address", "body", "date", "type"),
                sort = "date DESC", limit = int("limit", 1..50, 20)) {
                JSONObject().put("id", it.getLong(0)).put("number", it.getString(1).orEmpty().take(100))
                    .put("text", it.getString(2).orEmpty().take(500)).put("timeMs", it.getLong(3)).put("type", it.getInt(4))
            }
        }
        operation("call_history", "读取最近的系统通话记录", "limit" to "1 到 50，默认 20", background = true) {
            permission(Manifest.permission.READ_CALL_LOG, "允许读取通话记录")
            rows(CallLog.Calls.CONTENT_URI, arrayOf("_id", "number", "date", "duration", "type"),
                sort = "date DESC", limit = int("limit", 1..50, 20)) {
                JSONObject().put("id", it.getLong(0)).put("number", it.getString(1).orEmpty().take(100))
                    .put("timeMs", it.getLong(2)).put("durationSeconds", it.getInt(3)).put("type", it.getInt(4))
            }
        }
        PhoneCallScreening.register(context, device, this)
        PhoneApiNotifications.register(context, this)
    }

    private fun permission(name: String, message: String) {
        if (!device.permission(name)) PhoneApiDevice.access(message)
    }

    private fun PhoneApiCall.phoneNumber(): String = text("number").takeIf {
        it.matches(Regex("\\+?[0-9][0-9 ()-]{0,39}"))
    }?.filter { it.isDigit() || it == '+' } ?: invalidApi()

    private fun PhoneApiCall.timeRange(): Pair<Long, Long> {
        fun parse(key: String) = runCatching { OffsetDateTime.parse(text(key)).toInstant().toEpochMilli() }
            .getOrElse { invalidApi() }.takeIf { it in 0L..253402300799999L } ?: invalidApi()
        val start = parse("start")
        val end = parse("end").takeIf { it > start } ?: invalidApi()
        return start to end
    }

    private fun changed(count: Int, result: String): JSONObject {
        if (count != 1) throw PhoneFailure("write_failed", "Android 未修改所指定的唯一条目")
        return PhoneReply.success().put("result", result)
    }

    private fun PhoneApiCall.rows(uri: Uri, fields: Array<String>, where: String? = null, args: Array<String>? = null,
                                  sort: String? = null, limit: Int, accept: (android.database.Cursor) -> Boolean = { true },
                                  row: (android.database.Cursor) -> JSONObject): JSONObject {
        val values = JSONArray()
        var visited = 0
        resolver.query(uri, fields, where, args, sort)?.use { cursor ->
            while (values.length() < limit && visited++ < 1500 && cursor.moveToNext()) {
                check()
                if (accept(cursor)) values.put(row(cursor))
            }
        } ?: throw PhoneFailure("provider_unavailable", "Android 数据提供方不可用")
        return PhoneReply.success().put("rows", values).put("bounded", values.length() == limit || visited >= 1500)
    }

    companion object {
        private val calendarWrites = setOf("create", "update", "delete")
        private val repeats = mapOf("none" to "", "daily" to "FREQ=DAILY", "weekly" to "FREQ=WEEKLY", "monthly" to "FREQ=MONTHLY")
    }
}
