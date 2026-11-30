package local.dshx.app

import android.app.Activity
import android.app.WallpaperManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.media.RingtoneManager
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.ContactsContract
import android.provider.MediaStore
import android.provider.Settings
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.util.UUID

internal class PhoneApiPicker(private val context: Context, private val device: PhoneDevice) {
    fun register(operations: MutableMap<String, PhoneApiOperation>) = with(operations) {
        operation("pick_content", "让用户选择一个文件、媒体或联系人",
            "kind" to "file、image、video、audio 或 contact") {
            val kind = choice("kind", mediaTypes.keys + "contact")
            if (kind == "contact") {
                return@operation open(Intent(Intent.ACTION_PICK, ContactsContract.Contacts.CONTENT_URI), Kind.Contact)
            }
            files()
            open(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mediaTypes.getValue(kind)), Kind.Import)
        }
        operation("capture_content", "通过系统相机或录音应用采集文件，文档拍摄后保存为 PDF", "kind" to "photo、video、audio 或 document") {
            val kind = choice("kind", captures.keys)
            files()
            val intent = Intent(captures.getValue(kind))
            if (kind in setOf("video", "audio")) return@operation open(intent, Kind.Import)
            val uri = device.files.newCapture()
            intent.putExtra(MediaStore.EXTRA_OUTPUT, uri).setClipData(ClipData.newRawUri("DSHX", uri))
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            open(intent, if (kind == "document") Kind.Scan else Kind.Import, uri)
        }
        operation("save_as", "让用户选择位置，另存工作区文件", "path" to "workspace: 文件",
            "name" to "建议文件名，单个文件名") {
            files()
            val path = text("path")
            val name = text("name")
            if (!path.startsWith("workspace:") || PhoneFiles.parts(name).size != 1 || name.length > 120) invalidApi()
            val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
                ?: "application/octet-stream"
            open(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(mime)
                .putExtra(Intent.EXTRA_TITLE, name), Kind.Save, path = path)
        }
        operation("file_open", "通过 Android 打开工作区中的文件", "path" to "workspace: 文件",
            "purpose" to "view、install、wallpaper 或 vcard", "package" to "可选，用于指定打开文件的应用", background = true) {
            files()
            val path = text("path")
            val purpose = choice("purpose", setOf("view", "install", "wallpaper", "vcard"), "view")
            if (!path.startsWith("workspace:")) invalidApi()
            if (purpose == "install" && !path.endsWith(".apk", true)) invalidApi()
            if (purpose == "vcard" && !path.endsWith(".vcf", true)) invalidApi()
            if (has("package") && purpose !in setOf("view", "vcard")) invalidApi()
            if (purpose == "install" && !context.packageManager.canRequestPackageInstalls())
                PhoneApiDevice.access("允许 DSHX 安装未知应用")
            val prepared = device.files.prepareShare(path, check)
            val uri = Uri.parse(prepared.getString("uri"))
            val mime = when (purpose) {
                "install" -> "application/vnd.android.package-archive"
                "vcard" -> "text/x-vcard"
                else -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(path.substringAfterLast('.', "").lowercase())
                    ?: prepared.getString("mime")
            }
            val intent = if (purpose == "wallpaper") {
                if (!mime.startsWith("image/")) invalidApi()
                context.getSystemService(WallpaperManager::class.java).getCropAndSetWallpaperIntent(uri)
            } else Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
            if (has("package")) intent.setPackage(text("package"))
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.clipData = ClipData.newRawUri("DSHX", uri)
            // File I/O has already finished. Only the launch runs on the UI thread.
            device.launchFromWorker(intent, check, dispatch)
            PhoneReply.success().put("result", "awaiting_user").put("handoff", true)
        }
        operation("ringtone_picker", "让用户选择默认铃声、通知音或闹钟铃声", "type" to "phone、notification 或 alarm") {
            if (!Settings.System.canWrite(context)) PhoneApiDevice.access("开启修改系统设置权限")
            val type = ringtones.getValue(choice("type", ringtones.keys))
            open(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, type)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, RingtoneManager.getActualDefaultRingtoneUri(context, type)),
                Kind.Ringtone, ringtone = type)
        }
        operation("screen_record", "录制系统允许的画面，授权后保存为工作区 MP4", "action" to "start 或 stop",
            "scope" to "start 时可选，screen 为全屏，selection 由用户选择应用或全屏",
            "seconds" to "start 时可选，2 到 120 秒，默认 30", "id" to "stop 时必须填原请求编号", minSdk = 34) {
            files()
            if (choice("action", setOf("start", "stop")) == "stop") {
                if (has("scope") || has("seconds")) invalidApi()
                val id = text("id")
                if (PhoneRecording.active != id || PhoneApiPicker.get(id)?.session != session)
                    throw PhoneFailure("request_unavailable", "没有当前会话发起的进行中录像")
                dispatch()
                context.startService(Intent(context, PhoneRecording::class.java).setAction(PhoneRecording.stop).putExtra("requestId", id))
                return@operation PhoneReply.success().put("requestId", id).put("result", "stopping")
            }
            if (has("id")) invalidApi()
            val manager = context.getSystemService(MediaProjectionManager::class.java)
                ?: throw PhoneFailure("unsupported", "当前设备不支持录屏")
            val scope = choice("scope", setOf("screen", "selection"), "selection")
            val config = if (scope == "screen") MediaProjectionConfig.createConfigForDefaultDisplay()
                else MediaProjectionConfig.createConfigForUserChoice()
            open(manager.createScreenCaptureIntent(config), Kind.Recording, seconds = int("seconds", 2..120, 30))
        }
        operation("wifi_add", "让用户确认添加指定的 Wi-Fi 网络", "ssid" to "网络名",
            "password" to "WPA2 密码，开放网络省略", minSdk = 30) {
            val ssid = text("ssid").takeIf { it.toByteArray(Charsets.UTF_8).size <= 32 } ?: invalidApi()
            val builder = android.net.wifi.WifiNetworkSuggestion.Builder().setSsid(ssid)
            if (has("password")) {
                val password = text("password").takeIf { it.length in 8..63 && it.all { ch -> ch.code in 32..126 } } ?: invalidApi()
                builder.setWpa2Passphrase(password)
            }
            open(Intent(Settings.ACTION_WIFI_ADD_NETWORKS).putParcelableArrayListExtra(Settings.EXTRA_WIFI_NETWORK_LIST,
                arrayListOf(builder.build())), Kind.Wifi)
        }
        operation("share_files", "打开系统多文件分享或邮件草稿",
            "paths" to "1 到 5 个 workspace: 文件", "text" to "可选正文", "subject" to "可选邮件主题",
            "to" to "可选收件地址列表", "cc" to "可选抄送地址列表", "bcc" to "可选密送地址列表", background = true) {
            files()
            val paths = texts("paths", 5).also { if (it.any { path -> !path.startsWith("workspace:") }) invalidApi() }
            val mail = mapOf("to" to Intent.EXTRA_EMAIL, "cc" to Intent.EXTRA_CC, "bcc" to Intent.EXTRA_BCC)
                .filterKeys(::has).mapValues { (key, _) ->
                    texts(key, 10).onEach { if (!it.matches(Regex("[^@\\s,]+@[^@\\s,]+\\.[^@\\s,]+"))) invalidApi() }.toTypedArray()
                }
            val mimeTypes = MimeTypeMap.getSingleton()
            val types = paths.map { mimeTypes.getMimeTypeFromExtension(it.substringAfterLast('.', "").lowercase()) }.distinct()
            val uris = paths.map { Uri.parse(device.files.prepareShare(it, { files(); check() }).getString("uri")) }
            val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE)
                .setType(types.singleOrNull() ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (uris.size == 1) intent.putExtra(Intent.EXTRA_STREAM, uris.single())
            else intent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            intent.clipData = ClipData.newRawUri("DSHX", uris.first()).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
            if (has("text")) intent.putExtra(Intent.EXTRA_TEXT, text("text", ""))
            if (has("subject")) intent.putExtra(Intent.EXTRA_SUBJECT, text("subject", ""))
            for ((key, extra) in listOf("to" to Intent.EXTRA_EMAIL, "cc" to Intent.EXTRA_CC, "bcc" to Intent.EXTRA_BCC)) {
                mail[key]?.let { intent.putExtra(extra, it) }
            }
            device.launchFromWorker(Intent.createChooser(intent, "分享文件"), { files(); check() }, dispatch)
            PhoneReply.success().put("result", "awaiting_user").put("handoff", true)
        }
        operation("barcode_read", "识别图片中的二维码或条码", "path" to "workspace: 图片文件", background = true) {
            files()
            val path = text("path")
            if (!path.startsWith("workspace:")) invalidApi()
            device.files.readBarcode(path) { files(); check() }
        }
        operation("interaction_result", "读取当前会话的一次系统选择或采集结果", "id" to "由工具签发的请求编号") {
            val id = text("id")
            synchronized(requests) {
                purge()
                val request = requests[id]?.takeIf { it.session == session }
                    ?: throw PhoneFailure("request_unavailable", "请求已结束或属于其他会话")
                request.result ?: PhoneReply.success().put("result", "awaiting_user")
            }
        }
        operation("directory", "在用户授权的目录中搜索、创建文件夹、复制、移动、重命名或删除",
            "action" to "search、mkdir、copy、move、rename 或 delete",
            "path" to "shared: 下的文件或目录", "target" to "复制或移动的目标目录",
            "name" to "创建或重命名的文件名", "query" to "搜索关键词", background = true) {
            files()
            val action = choice("action", setOf("search", "mkdir", "copy", "move", "rename", "delete"))
            val path = text("path")
            if (!path.startsWith("shared:") || has("target") != (action in setOf("copy", "move")) ||
                has("name") != (action in setOf("mkdir", "rename")) || has("query") != (action == "search")) invalidApi()
            val target = text("target", "")
            val name = text("name", "")
            if (has("target") && !target.startsWith("shared:") || has("name") && (PhoneFiles.parts(name).size != 1 || name.length > 120))
                invalidApi()
            device.files.manage(action, path.removePrefix("shared:"), target.removePrefix("shared:"), name,
                text("query", ""), { files(); check() }, dispatch)
        }
        PhoneApiMedia(context, device).register(this) { sender -> open(null, Kind.MediaTrash, sender = sender) }
        operation("nfc_tag", "打开 NFC 读写界面，由用户靠近并选择要操作的标签",
            "action" to "read 或 write_text", "value" to "write_text 时填要写入的文字") {
            val adapter = android.nfc.NfcAdapter.getDefaultAdapter(context)
                ?: throw PhoneFailure("unsupported", "当前设备没有 NFC")
            if (!adapter.isEnabled) throw PhoneFailure("nfc_off", "请先从系统设置打开 NFC")
            val action = choice("action", setOf("read", "write_text"))
            if (has("value") != (action == "write_text")) invalidApi()
            val value = if (has("value")) text("value").takeIf { it.toByteArray(Charsets.UTF_8).size <= 1024 }
                ?: invalidApi() else null
            open(Intent(context, PhoneNfcActivity::class.java).putExtra("value", value), Kind.Result)
        }
        operation("usb_probe", "打开指定 USB 设备并读取其接口，未授权时由系统询问",
            "id" to "hardware_connections 返回的设备编号") {
            val id = int("id", 1..Int.MAX_VALUE)
            val usb = context.getSystemService(android.hardware.usb.UsbManager::class.java)
            if (usb?.deviceList?.values?.none { it.deviceId == id } != false)
                throw PhoneFailure("usb_unavailable", "指定 USB 设备未连接")
            open(Intent(context, PhoneUsbActivity::class.java).putExtra("deviceId", id), Kind.Result)
        }
    }

    private fun files() {
        if (!device.allowed("files")) throw PhoneFailure("capability_disabled", "请在 DSHX 设置中允许手机文件操作")
    }

    private fun PhoneApiCall.open(intent: Intent?, kind: Kind, output: Uri? = null, path: String? = null,
                                 ringtone: Int = 0, sender: IntentSender? = null, seconds: Int = 0): JSONObject {
        val id = UUID.randomUUID().toString()
        synchronized(requests) {
            purge()
            if (requests.values.any { it.result == null }) throw PhoneFailure("busy", "已有 Android 选择界面尚未结束")
            if (requests.size >= 24) requests.entries.firstOrNull { it.value.result != null }?.let { requests.remove(it.key) }
            requests[id] = Request(session, intent, kind, output, path, ringtone, sender, seconds)
        }
        try {
            return launch(device, Intent(context, PhoneApiActivity::class.java).putExtra("requestId", id))
                .put("requestId", id)
        } catch (error: Exception) {
            synchronized(requests) { requests.remove(id) }
            discard(context, output)
            throw error
        }
    }

    internal enum class Kind { Import, Save, Scan, Contact, Ringtone, Wifi, MediaTrash, Recording, Result }
    internal class Request(
        val session: String, val intent: Intent?, val kind: Kind, val output: Uri?, val path: String?, val ringtone: Int,
        val sender: IntentSender?, val seconds: Int,
    ) {
        val created = android.os.SystemClock.elapsedRealtime()
        var result: JSONObject? = null
    }

    companion object {
        private val mediaTypes = mapOf("file" to "*/*", "image" to "image/*", "video" to "video/*", "audio" to "audio/*")
        private val captures = mapOf("photo" to MediaStore.ACTION_IMAGE_CAPTURE, "document" to MediaStore.ACTION_IMAGE_CAPTURE, "video" to MediaStore.ACTION_VIDEO_CAPTURE,
            "audio" to "android.provider.MediaStore.RECORD_SOUND")
        private val ringtones = mapOf("phone" to RingtoneManager.TYPE_RINGTONE, "notification" to RingtoneManager.TYPE_NOTIFICATION,
            "alarm" to RingtoneManager.TYPE_ALARM)
        private val requests = linkedMapOf<String, Request>()
        private fun purge() { requests.entries.removeAll { android.os.SystemClock.elapsedRealtime() - it.value.created > 15 * 60_000 } }
        fun get(id: String) = synchronized(requests) { purge(); requests[id]?.takeIf { it.result == null } }
        fun finish(id: String, result: JSONObject) = synchronized(requests) { requests[id]?.result = result }
        fun discard(context: Context, uri: Uri?) {
            if (uri != null) runCatching { context.contentResolver.delete(uri, null, null) }
        }
    }
}

/** 系统选择器的回调只接受 DSHX 内部登记的请求。 */
class PhoneApiActivity : Activity() {
    private val requestId get() = intent.getStringExtra("requestId").orEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val request = PhoneApiPicker.get(requestId)
        if (request == null) { finish(); return }
        if (savedInstanceState != null) return
        try {
            val sender = request.sender
            if (sender != null) startIntentSenderForResult(sender, 1, null, 0, 0, 0)
            else startActivityForResult(requireNotNull(request.intent), 1)
        }
        catch (_: android.content.ActivityNotFoundException) {
            PhoneApiPicker.discard(this, request.output)
            PhoneApiPicker.finish(requestId, PhoneReply.failure("unsupported", "系统找不到可处理该请求的应用"))
            finish()
        } catch (error: Exception) {
            PhoneApiPicker.discard(this, request.output)
            PhoneApiPicker.finish(requestId, PhoneReply.errorResult(error))
            finish()
        }
    }

    @Deprecated("Android framework delivers the result here")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val id = requestId
        val request = PhoneApiPicker.get(id)
        if (requestCode != 1 || request == null) { finish(); return }
        val context = applicationContext
        if (request.kind == PhoneApiPicker.Kind.Recording && resultCode == RESULT_OK && data != null) {
            try {
                val phone = PhoneControl(context)
                if (!phone.enabled() || !phone.modeEnabled("api") || !phone.allowed("files"))
                    throw PhoneFailure("capability_disabled", "录屏所需的 Android API 和手机文件能力已关闭")
                startForegroundService(Intent(context, PhoneRecording::class.java)
                    .putExtra("requestId", id).putExtra("grant", data).putExtra("seconds", request.seconds))
            } catch (error: Exception) { PhoneApiPicker.finish(id, PhoneReply.errorResult(error)) }
            finish()
            return
        }
        kotlin.concurrent.thread(name = "phone-api-picker", isDaemon = true) {
            val result = try {
                if (resultCode != RESULT_OK) PhoneReply.success().put("result", "cancelled")
                else {
                    val phone = PhoneControl(context)
                    val check = {
                        if (!phone.enabled() || !phone.modeEnabled("api")) throw PhoneFailure("mode_disabled", "Android API 模式已关闭")
                        if (request.kind in fileKinds && !phone.allowed("files"))
                            throw PhoneFailure("capability_disabled", "文件能力已关闭")
                    }
                    check()
                    val uri = request.output ?: data?.data
                    when (request.kind) {
                        PhoneApiPicker.Kind.Import -> phone.device.files.importSelection(uri, check)
                        PhoneApiPicker.Kind.Save -> phone.device.files.saveSelection(requireNotNull(request.path), uri, check)
                        PhoneApiPicker.Kind.Scan -> PhoneApiMedia.scan(context, uri, check)
                        PhoneApiPicker.Kind.Contact -> {
                            if (uri?.scheme != "content" || uri.authority != ContactsContract.AUTHORITY) invalidApi()
                            context.contentResolver.query(uri, arrayOf("_id", "display_name"), null, null, null)?.use {
                                if (!it.moveToFirst()) throw PhoneFailure("contact_unavailable", "无法读取所选联系人")
                                PhoneReply.success().put("id", it.getLong(0)).put("name", it.getString(1).orEmpty().take(300))
                            } ?: throw PhoneFailure("contact_unavailable", "无法读取所选联系人")
                        }
                        PhoneApiPicker.Kind.Ringtone -> {
                            val chosen = data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                            RingtoneManager.setActualDefaultRingtoneUri(context, request.ringtone, chosen)
                            PhoneReply.success().put("result", "updated")
                        }
                        PhoneApiPicker.Kind.Wifi -> {
                            val result = data?.getIntegerArrayListExtra(Settings.EXTRA_WIFI_NETWORK_RESULT_LIST)?.firstOrNull()
                            PhoneReply.success().put("result", when (result) {
                                Settings.ADD_WIFI_RESULT_SUCCESS -> "added"
                                Settings.ADD_WIFI_RESULT_ALREADY_EXISTS -> "already_exists"
                                else -> "not_confirmed"
                            })
                        }
                        PhoneApiPicker.Kind.MediaTrash -> PhoneReply.success().put("result", "confirmed")
                        PhoneApiPicker.Kind.Recording -> throw PhoneFailure("recording_unavailable", "系统未返回录屏授权")
                        PhoneApiPicker.Kind.Result -> data?.getStringExtra("phoneResult")?.let(::JSONObject)
                            ?: throw PhoneFailure("result_unavailable", "无法读取硬件操作结果")
                    }
                }
            } catch (error: Exception) { PhoneReply.errorResult(error) }
            finally { PhoneApiPicker.discard(context, request.output) }
            PhoneApiPicker.finish(id, result)
            runOnUiThread { finish() }
        }
    }

    private val fileKinds = setOf(PhoneApiPicker.Kind.Import, PhoneApiPicker.Kind.Save, PhoneApiPicker.Kind.Scan, PhoneApiPicker.Kind.MediaTrash)
}
