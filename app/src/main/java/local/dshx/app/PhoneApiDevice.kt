package local.dshx.app

import android.Manifest
import android.app.NotificationManager
import android.app.admin.DevicePolicyManager
import android.app.usage.UsageStatsManager
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.hardware.usb.UsbManager
import android.media.AudioManager
import android.net.Uri
import android.net.VpnService
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
import android.provider.Settings
import org.json.JSONArray
import org.json.JSONObject

internal class PhoneApiDevice(private val context: Context, private val device: PhoneDevice) {
    fun register(operations: MutableMap<String, PhoneApiOperation>) = with(operations) {
        operation("audio_state", "读取媒体、铃声、闹钟等音量和响铃模式") {
            val manager = context.getSystemService(AudioManager::class.java)
            val levels = JSONObject()
            for ((name, stream) in streams) levels.put(name, JSONObject().put("value", manager.getStreamVolume(stream))
                .put("max", manager.getStreamMaxVolume(stream)))
            PhoneReply.success().put("volumes", levels).put("ringer", ringers.entries.firstOrNull { it.value == manager.ringerMode }?.key)
        }
        operation("set_volume", "设置音量并读取生效值", "stream" to streams.keys.joinToString("、"), "value" to "目标音量整数") {
            val stream = streams.getValue(choice("stream", streams.keys))
            val manager = context.getSystemService(AudioManager::class.java)
            val min = if (Build.VERSION.SDK_INT >= 28) manager.getStreamMinVolume(stream) else 0
            val target = int("value", min..manager.getStreamMaxVolume(stream))
            if (manager.isVolumeFixed) throw PhoneFailure("unsupported", "此设备固定系统音量")
            dispatch()
            manager.setStreamVolume(stream, target, 0)
            PhoneReply.success().put("value", manager.getStreamVolume(stream))
        }
        operation("set_ringer", "切换响铃模式", "mode" to ringers.keys.joinToString("、")) {
            val manager = context.getSystemService(AudioManager::class.java)
            val target = ringers.getValue(choice("mode", ringers.keys))
            dispatch()
            manager.ringerMode = target
            PhoneReply.success().put("mode", ringers.entries.firstOrNull { it.value == manager.ringerMode }?.key)
        }
        operation("do_not_disturb", "读取勿扰状态，或在用户授权后更改", "mode" to "可选，off、priority、alarms 或 silent") {
            val manager = context.getSystemService(NotificationManager::class.java)
            if (has("mode")) {
                val target = filters.getValue(choice("mode", filters.keys))
                if (!manager.isNotificationPolicyAccessGranted) access("开启勿扰访问权限")
                dispatch()
                manager.setInterruptionFilter(target)
            }
            PhoneReply.success().put("filter", filters.entries.firstOrNull { it.value == manager.currentInterruptionFilter }?.key
                ?: "unknown").put("accessGranted", manager.isNotificationPolicyAccessGranted)
        }
        operation("dnd_rule", "管理 DSHX 自己的勿扰规则", "action" to "status、set、activate、deactivate 或 delete",
            "mode" to "set 时必填，priority、alarms 或 silent", minSdk = 29) {
            val action = choice("action", setOf("status", "set", "activate", "deactivate", "delete"))
            if (has("mode") != (action == "set")) invalidApi()
            val manager = context.getSystemService(NotificationManager::class.java)
            if (!manager.isNotificationPolicyAccessGranted) access("开启勿扰访问权限")
            val activity = android.content.ComponentName(context, MainActivity::class.java)
            val conditionId = Uri.parse("condition://${context.packageName}/phone/dnd")
            var id = manager.automaticZenRules.entries.firstOrNull {
                it.value.conditionId == conditionId && it.value.configurationActivity == activity
            }?.key
            when (action) {
                "set" -> {
                    val filter = filters.getValue(choice("mode", filters.keys - "off"))
                    val rule = android.app.AutomaticZenRule("DSHX 勿扰", null, activity, conditionId, null, filter, true)
                    dispatch()
                    if (id == null) id = manager.addAutomaticZenRule(rule)
                    else if (!manager.updateAutomaticZenRule(id, rule)) throw PhoneFailure("write_failed", "系统未更新勿扰规则")
                }
                "delete" -> if (id != null) {
                    dispatch()
                    if (!manager.removeAutomaticZenRule(id)) throw PhoneFailure("write_failed", "系统未移除勿扰规则")
                    id = null
                }
                "activate", "deactivate" -> {
                    val target = id ?: throw PhoneFailure("rule_unavailable", "请先用 set 配置 DSHX 勿扰规则")
                    val state = if (action == "activate") android.service.notification.Condition.STATE_TRUE
                        else android.service.notification.Condition.STATE_FALSE
                    dispatch()
                    manager.setAutomaticZenRuleState(target, android.service.notification.Condition(conditionId, "DSHX 勿扰", state))
                    return@operation PhoneReply.success().put("result", "submitted")
                }
            }
            val rule = id?.let(manager::getAutomaticZenRule)
            PhoneReply.success().put("configured", rule != null).put("enabled", rule?.isEnabled ?: false)
                .put("mode", filters.entries.firstOrNull { it.value == rule?.interruptionFilter }?.key ?: JSONObject.NULL)
        }
        operation("display_setting", "读取或更改全局显示设置", "name" to displaySettings.keys.joinToString("、"),
            "value" to "可选整数。亮度 0–255，息屏时间 5000–1800000 毫秒，自动模式 0 或 1") {
            val (setting, range) = displaySettings.getValue(choice("name", displaySettings.keys))
            val resolver = context.contentResolver
            if (has("value")) {
                val value = int("value", range)
                if (!Settings.System.canWrite(context)) access("开启修改系统设置权限")
                dispatch()
                if (!Settings.System.putInt(resolver, setting, value)) throw PhoneFailure("write_failed", "Android 未写入显示设置")
            }
            val value = Settings.System.getInt(resolver, setting, -1)
            PhoneReply.success().put("value", if (value < 0) JSONObject.NULL else value)
        }
        operation("wifi_connection", "读取当前 Wi-Fi 连接") {
            val manager = context.getSystemService(WifiManager::class.java)
                ?: throw PhoneFailure("unsupported", "此设备没有 Wi-Fi")
            val info = manager.connectionInfo
            PhoneReply.success().put("enabled", manager.isWifiEnabled)
                .put("name", info?.ssid?.takeUnless { it == WifiManager.UNKNOWN_SSID }?.trim('"') ?: JSONObject.NULL)
                .put("rssiDbm", info?.takeIf { it.networkId >= 0 }?.rssi ?: JSONObject.NULL)
                .put("linkSpeedMbps", info?.takeIf { it.linkSpeed >= 0 }?.linkSpeed ?: JSONObject.NULL)
        }
        operation("bluetooth_devices", "读取已配对的蓝牙设备") {
            bluetoothPermission()
            val adapter = adapter()
            val rows = adapter.bondedDevices.take(100).map { JSONObject().put("name", it.name.orEmpty().take(200))
                .put("address", it.address).put("type", it.type) }
            PhoneReply.success().put("enabled", adapter.isEnabled).put("devices", JSONArray(rows))
        }
        operation("bluetooth_pair", "发起指定设备的蓝牙配对", "address" to "设备蓝牙地址") {
            val address = text("address")
            if (!android.bluetooth.BluetoothAdapter.checkBluetoothAddress(address)) invalidApi()
            bluetoothPermission()
            val adapter = adapter()
            if (!adapter.isEnabled) throw PhoneFailure("bluetooth_off", "请先通过系统设置打开蓝牙")
            val remote = adapter.getRemoteDevice(address)
            if (remote.bondState == android.bluetooth.BluetoothDevice.BOND_BONDED) {
                return@operation PhoneReply.success().put("result", "already_paired")
            }
            dispatch()
            PhoneReply.actionResult(remote.createBond()).put("result", "submitted")
        }
        operation("bluetooth_scan", "限时发现附近的低功耗蓝牙配件", "seconds" to "扫描 2 到 5 秒，默认 4",
            background = true) {
            bluetoothPermission()
            if (Build.VERSION.SDK_INT >= 31 && !device.permission(Manifest.permission.BLUETOOTH_SCAN))
                access("允许附近设备权限")
            if (Build.VERSION.SDK_INT < 31 && !device.permission(Manifest.permission.ACCESS_FINE_LOCATION))
                access("允许获取精确位置以发现蓝牙设备")
            val scanner = adapter().bluetoothLeScanner ?: throw PhoneFailure("bluetooth_off", "请先开启蓝牙")
            val seconds = int("seconds", 2..5, 4)
            val found = linkedMapOf<String, JSONObject>()
            val failure = java.util.concurrent.atomic.AtomicInteger()
            val callback = object : ScanCallback() {
                override fun onScanFailed(errorCode: Int) { failure.set(errorCode) }
                override fun onScanResult(callbackType: Int, result: ScanResult) {
                    val address = result.device.address
                    synchronized(found) {
                        if (found.size < 50 || address in found)
                            found[address] = JSONObject().put("address", address)
                                .put("name", result.scanRecord?.deviceName.orEmpty().take(200)).put("rssiDbm", result.rssi)
                    }
                }
            }
            dispatch()
            scanner.startScan(callback)
            try {
                repeat(seconds * 10) {
                    check()
                    if (failure.get() != 0) throw PhoneFailure("scan_failed", "Android 蓝牙扫描失败（${failure.get()}）")
                    Thread.sleep(100)
                }
                PhoneReply.success().put("devices", synchronized(found) { JSONArray(found.values.toList()) })
            } finally { runCatching { scanner.stopScan(callback) } }
        }
        operation("hardware_connections", "检查 NFC、USB 和可见配件") {
            val nfc = NfcAdapter.getDefaultAdapter(context)
            val usb = context.getSystemService(UsbManager::class.java)
            val devices = usb?.deviceList?.values.orEmpty().take(50).map {
                JSONObject().put("id", it.deviceId).put("vendor", it.vendorId).put("product", it.productId)
                    .put("permission", usb?.hasPermission(it) == true)
            }
            PhoneReply.success().put("nfcSupported", nfc != null).put("nfcEnabled", nfc?.isEnabled == true)
                .put("usbDevices", JSONArray(devices))
        }
        operation("usage_stats", "读取系统记录的最近应用使用时长", "hours" to "向前查看的小时数，默认 24", background = true) {
            val hours = int("hours", 1..168, 24)
            val now = System.currentTimeMillis()
            val manager = context.getSystemService(UsageStatsManager::class.java)
            val appOps = context.getSystemService(android.app.AppOpsManager::class.java)
            if (appOps.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(),
                    context.packageName) != android.app.AppOpsManager.MODE_ALLOWED) access("开启使用情况访问权限")
            val rows = manager.queryAndAggregateUsageStats(now - hours * 3600000L, now).values.sortedByDescending { it.lastTimeUsed }
                .take(100).map { check(); JSONObject().put("package", it.packageName)
                    .put("lastUsedMs", it.lastTimeUsed).put("foregroundMs", it.totalTimeInForeground) }
            PhoneReply.success().put("applications", JSONArray(rows))
        }
        operation("pin_shortcut", "请求把 DSHX 快捷方式添加到桌面", "label" to "快捷方式名称") {
            val label = text("label").takeIf { it.length <= 40 } ?: invalidApi()
            val manager = context.getSystemService(ShortcutManager::class.java)
            if (!manager.isRequestPinShortcutSupported) throw PhoneFailure("unsupported", "当前桌面不支持固定快捷方式")
            val shortcut = ShortcutInfo.Builder(context, "phone-${java.util.UUID.randomUUID()}")
                .setShortLabel(label).setIntent(Intent(Intent.ACTION_VIEW, null, context, MainActivity::class.java)).build()
            dispatch()
            if (!manager.requestPinShortcut(shortcut, null)) throw PhoneFailure("request_failed", "桌面未接受固定快捷方式请求")
            PhoneReply.success().put("result", "awaiting_user")
        }
        operation("vpn_access", "检查 DSHX 的系统 VPN 授权，或打开授权弹窗", "request" to "可选布尔值") {
            val request = VpnService.prepare(context)
            if (request != null && bool("request", false)) return@operation launch(device, request)
            PhoneReply.success().put("prepared", request == null).put("result", "configuration_required")
        }
        operation("vpn_profile", "配置、连接、查看或断开 DSHX 的 IKEv2 VPN",
            "action" to "configure、start、status、stop 或 delete",
            "path" to "configure 时填 workspace: JSON 文件，包含 server、identity、pskBase64", minSdk = 30, background = true) {
            val action = choice("action", setOf("configure", "start", "status", "stop", "delete"))
            if (has("path") != (action == "configure")) invalidApi()
            val manager = context.getSystemService(android.net.VpnManager::class.java)
                ?: throw PhoneFailure("unsupported", "设备不支持 Android VPN 配置")
            when (action) {
                "configure" -> {
                    if (!device.allowed("files")) throw PhoneFailure("capability_disabled", "请允许手机文件操作")
                    val data = device.files.readVpnProfile(text("path"), check)
                    if (data.keys().asSequence().toSet() != setOf("server", "identity", "pskBase64")) invalidApi()
                    val server = (data.opt("server") as? String)?.takeIf { it.matches(Regex("[A-Za-z0-9.:-]{1,253}")) } ?: invalidApi()
                    val identity = (data.opt("identity") as? String)?.takeIf { it.length in 1..200 && it.none(Char::isISOControl) }
                        ?: invalidApi()
                    val psk = runCatching { android.util.Base64.decode(data.opt("pskBase64") as String, android.util.Base64.DEFAULT) }
                        .getOrElse { invalidApi() }
                    val intent = try {
                        if (psk.size !in 16..256) invalidApi()
                        val profile = android.net.Ikev2VpnProfile.Builder(server, identity).setAuthPsk(psk).build()
                        dispatch()
                        manager.provisionVpnProfile(profile)
                    } finally { psk.fill(0) }
                    if (intent != null) {
                        device.launchFromWorker(intent, check, dispatch)
                        return@operation PhoneReply.success().put("result", "awaiting_user").put("handoff", true)
                    }
                }
                "start" -> {
                    dispatch()
                    if (Build.VERSION.SDK_INT >= 33) manager.startProvisionedVpnProfileSession()
                    else manager.startProvisionedVpnProfile()
                    return@operation PhoneReply.success().put("result", "submitted")
                }
                "stop" -> { dispatch(); manager.stopProvisionedVpnProfile() }
                "delete" -> { dispatch(); manager.deleteProvisionedVpnProfile() }
            }
            val state = if (Build.VERSION.SDK_INT >= 33) manager.provisionedVpnProfileState else null
            PhoneReply.success().put("result", action).put("state", when (state?.state) {
                android.net.VpnProfileState.STATE_CONNECTED -> "connected"
                android.net.VpnProfileState.STATE_CONNECTING -> "connecting"
                android.net.VpnProfileState.STATE_DISCONNECTED -> "disconnected"
                android.net.VpnProfileState.STATE_FAILED -> "failed"
                else -> "unknown"
            })
        }
        operation("device_management", "检查当前安装是否由企业设备管理配置授权") {
            val manager = context.getSystemService(DevicePolicyManager::class.java)
            PhoneReply.success().put("deviceOwner", manager.isDeviceOwnerApp(context.packageName))
                .put("profileOwner", manager.isProfileOwnerApp(context.packageName))
        }
        operation("managed_device_action", "在已受管设备上执行企业管理动作",
            "action" to "lock、reboot、suspend 或 unsuspend", "package" to "停用或恢复的目标应用") {
            val action = choice("action", setOf("lock", "reboot", "suspend", "unsuspend"))
            val manager = context.getSystemService(DevicePolicyManager::class.java)
            val admin = android.content.ComponentName(context, PhoneAdminReceiver::class.java)
            val owner = manager.isDeviceOwnerApp(context.packageName)
            val profile = manager.isProfileOwnerApp(context.packageName)
            if (!manager.isAdminActive(admin) || !owner && !profile || action == "reboot" && !owner)
                throw PhoneFailure("managed_device_required", "需要企业管理员完成 DSHX 设备或资料配置")
            val changesPackage = action == "suspend" || action == "unsuspend"
            if (has("package") != changesPackage) invalidApi()
            val target = if (changesPackage) text("package").takeIf {
                PhoneApiIntents.packageName.matches(it) && it != context.packageName
            } ?: invalidApi() else ""
            dispatch()
            when (action) {
                "lock" -> manager.lockNow()
                "reboot" -> manager.reboot(admin)
                else -> if (manager.setPackagesSuspended(admin, arrayOf(target), action == "suspend").isNotEmpty()) {
                    throw PhoneFailure("operation_failed", "受管设备未修改指定应用")
                }
            }
            PhoneReply.success().put("result", if (changesPackage) "applied" else "submitted")
        }
    }

    private fun bluetoothPermission() {
        if (Build.VERSION.SDK_INT >= 31 && !device.permission(Manifest.permission.BLUETOOTH_CONNECT)) access("允许附近设备权限")
    }

    private fun adapter() = context.getSystemService(BluetoothManager::class.java)?.adapter
        ?: throw PhoneFailure("unsupported", "此设备没有蓝牙")

    companion object {
        internal fun access(instruction: String): Nothing = throw PhoneFailure("permission_required", "请在系统设置中$instruction")
        private val streams = mapOf("media" to AudioManager.STREAM_MUSIC, "ring" to AudioManager.STREAM_RING,
            "alarm" to AudioManager.STREAM_ALARM, "notification" to AudioManager.STREAM_NOTIFICATION,
            "call" to AudioManager.STREAM_VOICE_CALL, "system" to AudioManager.STREAM_SYSTEM)
        private val ringers = mapOf("normal" to AudioManager.RINGER_MODE_NORMAL, "vibrate" to AudioManager.RINGER_MODE_VIBRATE,
            "silent" to AudioManager.RINGER_MODE_SILENT)
        private val filters = mapOf("off" to NotificationManager.INTERRUPTION_FILTER_ALL, "priority" to NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            "alarms" to NotificationManager.INTERRUPTION_FILTER_ALARMS, "silent" to NotificationManager.INTERRUPTION_FILTER_NONE)
        private val displaySettings = mapOf("brightness" to (Settings.System.SCREEN_BRIGHTNESS to 0..255),
            "auto_brightness" to (Settings.System.SCREEN_BRIGHTNESS_MODE to 0..1),
            "timeout_ms" to (Settings.System.SCREEN_OFF_TIMEOUT to 5000..1800000),
            "auto_rotate" to (Settings.System.ACCELEROMETER_ROTATION to 0..1))
    }
}

class PhoneAdminReceiver : android.app.admin.DeviceAdminReceiver()
