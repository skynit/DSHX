package local.dshx.app

import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.MediaStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.FileInputStream

internal class PhoneApiMedia(private val context: Context, private val device: PhoneDevice) {
    private val resolver = context.contentResolver

    fun register(operations: MutableMap<String, PhoneApiOperation>, confirmTrash: PhoneApiCall.(IntentSender) -> JSONObject) =
        with(operations) {
            operation("media_query", "查询相册和媒体库可见条目", "kind" to "image、video 或 audio",
                "limit" to "1 到 100，默认 30", minSdk = 29, background = true) {
                files()
                val collection = collection(choice("kind", kinds))
                val max = int("limit", 1..100, 30)
                val projection = arrayOf("_id", "_display_name", "mime_type", "_size", "date_added")
                val rows = JSONArray()
                val query = Bundle().apply {
                    putStringArray(android.content.ContentResolver.QUERY_ARG_SORT_COLUMNS, arrayOf("date_added", "_id"))
                    putInt(android.content.ContentResolver.QUERY_ARG_SORT_DIRECTION, android.content.ContentResolver.QUERY_SORT_DIRECTION_DESCENDING)
                    putInt(android.content.ContentResolver.QUERY_ARG_LIMIT, max)
                }
                resolver.query(collection, projection, query, null)?.use {
                    while (rows.length() < max && it.moveToNext()) {
                        check()
                        rows.put(JSONObject().put("id", it.getLong(0)).put("name", it.getString(1).orEmpty().take(300))
                            .put("mime", it.getString(2)).put("bytes", it.getLong(3)).put("addedAtMs", it.getLong(4) * 1000))
                    }
                } ?: throw PhoneFailure("media_unavailable", "无法访问系统媒体库")
                PhoneReply.success().put("items", rows).put("scope", "visible_media")
            }
            operation("media_import", "把一条可见媒体导入工作区", "kind" to "image、video 或 audio",
                "id" to "媒体编号", minSdk = 29, background = true) {
                files()
                device.files.importSelection(item(), { files(); check() })
            }
            operation("media_publish", "保存工作区中的照片、视频或音频到系统媒体库", "path" to "workspace: 文件",
                minSdk = 29, background = true) {
                files()
                val path = text("path")
                if (!path.startsWith("workspace:")) invalidApi()
                val name = path.substringAfterLast('/').substringAfterLast(':')
                val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substringAfterLast('.', "").lowercase())
                    ?: invalidApi()
                val kind = mime.substringBefore('/')
                val folder = when (kind) {
                    "image" -> Environment.DIRECTORY_PICTURES
                    "video" -> Environment.DIRECTORY_MOVIES
                    "audio" -> Environment.DIRECTORY_MUSIC
                    else -> invalidApi()
                }
                val prepared = Uri.parse(device.files.prepareShare(path, { files(); check() }).getString("uri"))
                var target: Uri? = null
                var published = false
                try {
                    resolver.openInputStream(prepared)?.use { source ->
                        val values = ContentValues().apply {
                            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                            put(MediaStore.MediaColumns.MIME_TYPE, mime)
                            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/DSHX")
                            put(MediaStore.MediaColumns.IS_PENDING, 1)
                        }
                        dispatch()
                        val uri = resolver.insert(collection(kind), values)
                            ?: throw PhoneFailure("write_failed", "无法创建媒体库条目")
                        target = uri
                        resolver.openOutputStream(uri)?.use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                files(); check()
                                val size = source.read(buffer)
                                if (size < 0) break
                                output.write(buffer, 0, size)
                            }
                        } ?: throw PhoneFailure("write_failed", "无法写入媒体库文件")
                        check()
                        if (resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null) != 1)
                            throw PhoneFailure("write_failed", "无法发布媒体库文件")
                        published = true
                        PhoneReply.success().put("result", "published").put("id", ContentUris.parseId(uri)).put("kind", kind)
                    } ?: throw PhoneFailure("file_unavailable", "无法读取工作区文件")
                } finally {
                    if (!published) target?.let { runCatching { resolver.delete(it, null, null) } }
                    PhoneApiPicker.discard(context, prepared)
                }
            }
            operation("media_trash", "请求用户确认把一条媒体移入回收站或恢复", "kind" to "image、video 或 audio",
                "id" to "媒体编号", "restore" to "是否恢复，默认 false", minSdk = 30) {
                files()
                val uri = item()
                confirmTrash(MediaStore.createTrashRequest(resolver, listOf(uri), !bool("restore", false)).intentSender)
            }
            operation("print_file", "让用户确认打印工作区 PDF", "path" to "workspace: PDF 文件", background = true) {
                files()
                val path = text("path")
                if (!path.startsWith("workspace:") || !path.endsWith(".pdf", true)) invalidApi()
                val uri = Uri.parse(device.files.prepareShare(path, { files(); check() }).getString("uri"))
                try {
                    device.launchFromWorker(Intent(context, PhonePrintActivity::class.java).setData(uri), { files(); check() }, dispatch)
                    PhoneReply.success().put("result", "awaiting_user").put("handoff", true)
                } catch (error: Exception) {
                    PhoneApiPicker.discard(context, uri)
                    throw error
                }
            }
        }

    private fun files() {
        if (!device.allowed("files")) throw PhoneFailure("capability_disabled", "请允许手机文件操作")
    }

    private fun PhoneApiCall.item(): Uri = ContentUris.withAppendedId(collection(choice("kind", kinds)),
        number("id", 1L..Long.MAX_VALUE))

    private fun collection(kind: String): Uri = when (kind) {
        "image" -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        "video" -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        else -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
    }

    companion object {
        private val kinds = setOf("image", "video", "audio")

        fun scan(context: Context, uri: Uri?, check: () -> Unit): JSONObject {
            val source = uri ?: throw PhoneFailure("file_unavailable", "相机未返回图片")
            val resolver = context.contentResolver
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, options) }
            if (options.outWidth <= 0 || options.outHeight <= 0) throw PhoneFailure("invalid_image", "无法读取拍摄的文档图片")
            options.inJustDecodeBounds = false
            options.inSampleSize = 1
            while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > 3000) options.inSampleSize *= 2
            check()
            val bitmap = resolver.openInputStream(source)?.use { BitmapFactory.decodeStream(it, null, options) }
                ?: throw PhoneFailure("invalid_image", "无法读取拍摄的文档图片")
            val pdf = PhoneDevice.get(context).files.newCapture("pdf")
            try {
                val document = PdfDocument()
                try {
                    val page = document.startPage(PdfDocument.PageInfo.Builder(595, 842, 1).create())
                    val scale = minOf(555.0 / bitmap.width, 802.0 / bitmap.height)
                    val width = (bitmap.width * scale).toInt().coerceAtLeast(1)
                    val height = (bitmap.height * scale).toInt().coerceAtLeast(1)
                    val left = (595 - width) / 2
                    val top = (842 - height) / 2
                    page.canvas.drawBitmap(bitmap, null, Rect(left, top, left + width, top + height), null)
                    document.finishPage(page)
                    resolver.openOutputStream(pdf)?.use(document::writeTo)
                        ?: throw PhoneFailure("write_failed", "无法保存扫描文档")
                } finally { document.close() }
                return PhoneDevice.get(context).files.importSelection(pdf, check, "application/pdf")
            } finally {
                bitmap.recycle()
                PhoneApiPicker.discard(context, pdf)
            }
        }
    }
}

class PhonePrintActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uri = intent.data
        if (savedInstanceState != null || uri?.authority != packageName + ".phone.files" ||
            !PhoneControl(this).let { it.enabled() && it.modeEnabled("api") && it.allowed("files") }) {
            finish()
            return
        }
        getSystemService(PrintManager::class.java).print("DSHX 文档", object : PrintDocumentAdapter() {
            override fun onLayout(old: PrintAttributes?, new: PrintAttributes?, signal: CancellationSignal,
                                  callback: LayoutResultCallback, extras: Bundle?) {
                if (signal.isCanceled) callback.onLayoutCancelled()
                else callback.onLayoutFinished(PrintDocumentInfo.Builder("DSHX.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), old != new)
            }

            override fun onWrite(pages: Array<out PageRange>, destination: ParcelFileDescriptor, signal: CancellationSignal,
                                 callback: WriteResultCallback) {
                kotlin.concurrent.thread(name = "phone-print", isDaemon = true) {
                    try {
                        ParcelFileDescriptor.AutoCloseOutputStream(destination).use { output ->
                            if (PageRange.ALL_PAGES !in pages || !PhoneControl(this@PhonePrintActivity).let {
                                    it.enabled() && it.modeEnabled("api") && it.allowed("files")
                                }) throw IllegalStateException()
                            contentResolver.openFileDescriptor(uri, "r")?.use { source ->
                                FileInputStream(source.fileDescriptor).use { input ->
                                    val buffer = ByteArray(64 * 1024)
                                    while (true) {
                                        signal.throwIfCanceled()
                                        val size = input.read(buffer)
                                        if (size < 0) break
                                        output.write(buffer, 0, size)
                                    }
                                }
                            } ?: throw IllegalStateException()
                        }
                        if (signal.isCanceled) callback.onWriteCancelled() else callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                    } catch (_: Exception) {
                        if (signal.isCanceled) callback.onWriteCancelled() else callback.onWriteFailed("无法打印该文件或指定页码")
                    }
                }
            }

            override fun onFinish() {
                PhoneApiPicker.discard(this@PhonePrintActivity, uri)
                finish()
            }
        }, null)
    }
}
