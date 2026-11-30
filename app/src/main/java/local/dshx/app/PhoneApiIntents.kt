package local.dshx.app

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings

internal class PhoneApiIntents(private val context: Context, private val device: PhoneDevice) {
    fun register(operations: MutableMap<String, PhoneApiOperation>) = with(operations) {
        operation("dismiss_alarm", "停止响铃，或跳过下一次响铃", "target" to "ringing 或 next") {
            val mode = choice("target", setOf("ringing", "next"), "ringing")
            val intent = Intent(AlarmClock.ACTION_DISMISS_ALARM)
            if (mode == "next") intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_NEXT)
            launch(device, intent, "submitted")
        }
        operation("snooze_alarm", "让正在响的闹钟稍后再响", "minutes" to "可选，1 到 60") {
            val request = Intent(AlarmClock.ACTION_SNOOZE_ALARM)
            if (has("minutes")) request.putExtra(AlarmClock.EXTRA_ALARM_SNOOZE_DURATION, int("minutes", 1..60))
            launch(device, request, "submitted")
        }
        operation("dismiss_timer", "请求清除到期倒计时", minSdk = 26) {
            launch(device, Intent(AlarmClock.ACTION_DISMISS_TIMER), "submitted")
        }
        operation("navigation", "在地图中打开路线", "destination" to "终点", "origin" to "可选起点",
            "travel" to "driving、walking、bicycling 或 transit") {
            val url = Uri.parse("https://www.google.com/maps/dir/").buildUpon().appendQueryParameter("api", "1")
                .appendQueryParameter("destination", text("destination"))
                .appendQueryParameter("travelmode", choice("travel", setOf("driving", "walking", "bicycling", "transit"), "driving"))
            if (has("origin")) url.appendQueryParameter("origin", text("origin"))
            launch(device, Intent(Intent.ACTION_VIEW, url.build()), "opened")
        }
        operation("view_contact", "打开指定联系人的详情或编辑器", "id" to "联系人编号", "edit" to "可选布尔值") {
            val uri = android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, number("id", 1L..Long.MAX_VALUE))
            launch(device, Intent(if (bool("edit", false)) Intent.ACTION_EDIT else Intent.ACTION_VIEW, uri))
        }
        operation("settings_page", "打开固定的 Android 设置入口", "page" to pages.keys.joinToString("、"),
            "package" to "应用详情或应用通知所需的包名，默认 DSHX") {
            val page = choice("page", pages.keys)
            val name = text("package", context.packageName)
            if (!packageName.matches(name)) invalidApi()
            if (has("package") && page !in setOf("app", "app_notifications")) invalidApi()
            val request = Intent(pages.getValue(page))
            when (page) {
                "app", "write_settings", "install_sources" -> request.data = Uri.fromParts("package", name, null)
                "app_notifications" -> request.putExtra(Settings.EXTRA_APP_PACKAGE, name)
            }
            launch(device, request, "opened")
        }
        operation("network_panel", "打开由系统提供的联网操作面板", "panel" to "internet、wifi、nfc 或 volume", minSdk = 29) {
            val panel = choice("panel", panels.keys)
            launch(device, Intent(panels.getValue(panel)))
        }
        operation("app_link", "打开已提供的应用网页链接或应用商店详情",
            "url" to "HTTPS 链接，可选", "package" to "可选，商店详情或指定网页处理应用") {
            val target = text("package", "")
            if (target.isNotEmpty() && !packageName.matches(target)) invalidApi()
            val url = if (has("url")) https(text("url")) else {
                if (target.isEmpty()) invalidApi()
                Uri.parse("market://details").buildUpon().appendQueryParameter("id", target).build()
            }
            val request = Intent(Intent.ACTION_VIEW, url)
            if (has("url") && target.isNotEmpty()) request.setPackage(target)
            launch(device, request, "opened")
        }
        operation("app_uninstall", "交给系统卸载器确认", "package" to "要卸载的应用包名") {
            val name = text("package").takeIf(packageName::matches) ?: invalidApi()
            if (name == context.packageName) invalidApi()
            launch(device, Intent(Intent.ACTION_DELETE, Uri.fromParts("package", name, null)))
        }
        operation("search_app", "请求应用打开其搜索功能", "package" to "应用包名", "query" to "搜索文字") {
            val name = text("package").takeIf(packageName::matches) ?: invalidApi()
            launch(device, Intent(Intent.ACTION_SEARCH).setPackage(name).putExtra(SearchManager.QUERY, text("query")), "opened")
        }
        operation("open_capture", "打开系统相机、录像或录音界面", "kind" to "photo、video 或 audio") {
            val kind = choice("kind", captures.keys)
            launch(device, Intent(captures.getValue(kind)), "opened")
        }
        operation("open_vendor_clock", "打开指定厂商时钟以便用无障碍处理日期或管理条目", "kind" to "alarm 或 timer") {
            val kind = choice("kind", setOf("alarm", "timer"), "alarm")
            launch(device, Intent(if (kind == "alarm") AlarmClock.ACTION_SHOW_ALARMS else AlarmClock.ACTION_SHOW_TIMERS), "opened")
        }
    }

    companion object {
        internal val packageName = Regex("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")
        internal fun https(value: String): Uri = Uri.parse(value).takeIf {
            it.scheme == "https" && !it.host.isNullOrBlank() && it.userInfo == null
        } ?: invalidApi()
        private val captures = mapOf("photo" to MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA,
            "video" to MediaStore.INTENT_ACTION_VIDEO_CAMERA, "audio" to "android.provider.MediaStore.RECORD_SOUND")
        private val panels = mapOf("internet" to Settings.Panel.ACTION_INTERNET_CONNECTIVITY,
            "wifi" to Settings.Panel.ACTION_WIFI, "nfc" to Settings.Panel.ACTION_NFC, "volume" to Settings.Panel.ACTION_VOLUME)
        private val pages = mapOf(
            "app" to Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "app_notifications" to Settings.ACTION_APP_NOTIFICATION_SETTINGS,
            "default_apps" to Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, "storage" to Settings.ACTION_INTERNAL_STORAGE_SETTINGS,
            "battery" to Settings.ACTION_BATTERY_SAVER_SETTINGS, "airplane" to Settings.ACTION_AIRPLANE_MODE_SETTINGS,
            "mobile_data" to Settings.ACTION_DATA_ROAMING_SETTINGS, "data_usage" to Settings.ACTION_DATA_USAGE_SETTINGS,
            "hotspot" to Settings.ACTION_WIRELESS_SETTINGS, "vpn" to Settings.ACTION_VPN_SETTINGS, "nfc" to Settings.ACTION_NFC_SETTINGS,
            "write_settings" to Settings.ACTION_MANAGE_WRITE_SETTINGS, "dnd_access" to Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS,
            "notification_access" to Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS, "usage_access" to Settings.ACTION_USAGE_ACCESS_SETTINGS,
            "install_sources" to Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "keyboard" to Settings.ACTION_INPUT_METHOD_SETTINGS,
            "privacy" to Settings.ACTION_PRIVACY_SETTINGS, "security" to Settings.ACTION_SECURITY_SETTINGS,
            "bluetooth" to Settings.ACTION_BLUETOOTH_SETTINGS, "wifi" to Settings.ACTION_WIFI_SETTINGS)
    }
}
