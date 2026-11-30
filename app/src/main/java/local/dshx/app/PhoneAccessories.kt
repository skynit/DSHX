package local.dshx.app

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.os.Bundle
import android.util.Base64
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

class PhoneNfcActivity : Activity() {
    private var adapter: NfcAdapter? = null
    private val processing = AtomicBoolean()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        adapter = NfcAdapter.getDefaultAdapter(this)
        if (adapter?.isEnabled != true) { finishWith(PhoneReply.failure("nfc_off", "NFC 未开启")); return }
        val value = intent.getStringExtra("value")
        AlertDialog.Builder(this).setTitle(if (value == null) "读取 NFC 标签" else "写入 NFC 标签")
            .setMessage(if (value == null) "将手机靠近要读取的标签。" else "将手机靠近要写入的标签。\n\n$value")
            .setNegativeButton("取消") { _, _ -> finish() }.setOnCancelListener { finish() }.show()
    }

    override fun onResume() {
        super.onResume()
        adapter?.takeIf { it.isEnabled }?.enableReaderMode(this, ::scan, NfcAdapter.FLAG_READER_NFC_A or
            NfcAdapter.FLAG_READER_NFC_B or NfcAdapter.FLAG_READER_NFC_F or NfcAdapter.FLAG_READER_NFC_V, null)
    }

    override fun onPause() {
        runCatching { adapter?.disableReaderMode(this) }
        super.onPause()
    }

    private fun scan(tag: Tag) {
        if (!processing.compareAndSet(false, true)) return
        val result = try {
            requireApi()
            val ndef = Ndef.get(tag) ?: throw PhoneFailure("unsupported", "该标签未使用 Android 支持的 NDEF 格式")
            ndef.use {
                it.connect()
                val value = intent.getStringExtra("value")
                if (value != null) {
                    val message = NdefMessage(NdefRecord.createTextRecord("zh", value))
                    if (!it.isWritable || message.toByteArray().size > it.maxSize)
                        throw PhoneFailure("tag_unwritable", "标签只读或容量不足")
                    requireApi()
                    it.writeNdefMessage(message)
                    PhoneReply.success().put("result", "written")
                } else {
                    val records = JSONArray()
                    it.ndefMessage?.records.orEmpty().take(20).forEach { record ->
                        records.put(JSONObject().put("typeNameFormat", record.tnf.toInt())
                            .put("typeBase64", Base64.encodeToString(record.type, Base64.NO_WRAP))
                            .put("payloadBase64", Base64.encodeToString(record.payload.take(2048).toByteArray(), Base64.NO_WRAP))
                            .put("truncated", record.payload.size > 2048))
                    }
                    PhoneReply.success().put("result", "read").put("records", records)
                }
            }
        } catch (error: Exception) { PhoneReply.errorResult(error) }
        runOnUiThread { if (!isFinishing) finishWith(result) }
    }
}

class PhoneUsbActivity : Activity() {
    private lateinit var manager: UsbManager
    private var device: UsbDevice? = null
    private var receiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            requireApi()
            manager = getSystemService(UsbManager::class.java)
            val id = intent.getIntExtra("deviceId", -1)
            val target = manager.deviceList.values.firstOrNull { it.deviceId == id }
                ?: throw PhoneFailure("usb_unavailable", "指定 USB 设备未连接")
            device = target
            if (manager.hasPermission(target)) {
                open(target)
                return
            }
            val response = "$packageName.USB_PERMISSION.${UUID.randomUUID()}"
            val callback = object : BroadcastReceiver() {
                override fun onReceive(context: Context, intent: Intent) {
                    if (intent.action != response) return
                    val selected = device ?: return
                    if (manager.hasPermission(selected)) open(selected)
                    else finishWith(PhoneReply.failure("permission_required", "用户未授予 USB 连接权限"))
                }
            }
            ContextCompat.registerReceiver(this, callback, IntentFilter(response), ContextCompat.RECEIVER_NOT_EXPORTED)
            receiver = callback
            val pending = PendingIntent.getBroadcast(this, 0, Intent(response).setPackage(packageName),
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE)
            manager.requestPermission(target, pending)
        } catch (error: Exception) { finishWith(PhoneReply.errorResult(error)) }
    }

    private fun open(target: UsbDevice) {
        kotlin.concurrent.thread(name = "phone-usb", isDaemon = true) {
            val result = try {
                requireApi()
                val connection = manager.openDevice(target) ?: throw PhoneFailure("usb_unavailable", "无法打开指定 USB 设备")
                try {
                    val interfaces = JSONArray()
                    for (index in 0 until minOf(target.interfaceCount, 32)) {
                        val item = target.getInterface(index)
                        interfaces.put(JSONObject().put("id", item.id).put("class", item.interfaceClass)
                            .put("subclass", item.interfaceSubclass).put("protocol", item.interfaceProtocol)
                            .put("endpointCount", item.endpointCount))
                    }
                    PhoneReply.success().put("result", "probed").put("interfaces", interfaces)
                } finally { connection.close() }
            } catch (error: Exception) { PhoneReply.errorResult(error) }
            runOnUiThread { if (!isFinishing) finishWith(result) }
        }
    }

    override fun onDestroy() {
        receiver?.let(::unregisterReceiver)
        super.onDestroy()
    }
}

private fun Activity.finishWith(result: JSONObject) {
    setResult(Activity.RESULT_OK, Intent().putExtra("phoneResult", result.toString()))
    finish()
}

private fun Context.requireApi() {
    if (!PhoneControl(this).let { it.enabled() && it.modeEnabled("api") })
        throw PhoneFailure("mode_disabled", "Android API 模式已关闭")
}
