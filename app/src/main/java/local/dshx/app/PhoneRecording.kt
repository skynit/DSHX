package local.dshx.app

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import java.io.File
import java.util.UUID

class PhoneRecording : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var recorder: MediaRecorder? = null
    private var projection: MediaProjection? = null
    private var display: VirtualDisplay? = null
    private var output: File? = null
    private var started = false
    private val finishRecording = Runnable { complete() }
    private val callback = object : MediaProjection.Callback() {
        override fun onStop() { complete() }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra("requestId")
        if (intent?.action == stop) {
            if (id != null && id == active) complete()
            else if (active == null) stopSelf()
            return START_NOT_STICKY
        }
        if (active != null) return START_NOT_STICKY
        if (id == null) { stopSelf(); return START_NOT_STICKY }
        active = id
        try {
            startForeground(5423, notification(id), ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
            val grant = intent.getParcelableExtra("grant", Intent::class.java)
                ?: throw PhoneFailure("recording_unavailable", "系统未返回媒体投影授权")
            if (!allowed()) throw PhoneFailure("capability_disabled", "录屏能力已关闭")
            val metrics = resources.displayMetrics
            val scale = minOf(1.0, 1280.0 / maxOf(metrics.widthPixels, metrics.heightPixels))
            val width = ((metrics.widthPixels * scale).toInt() / 2 * 2).coerceAtLeast(2)
            val height = ((metrics.heightPixels * scale).toInt() / 2 * 2).coerceAtLeast(2)
            val file = File(cacheDir, "phone-screen-${UUID.randomUUID()}.mp4")
            output = file
            val capture = MediaRecorder(this)
            recorder = capture
            capture.setVideoSource(MediaRecorder.VideoSource.SURFACE)
            capture.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            capture.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
            capture.setVideoSize(width, height)
            capture.setVideoFrameRate(24)
            capture.setVideoEncodingBitRate(950_000)
            capture.setOutputFile(file.absolutePath)
            capture.setOnErrorListener { _, _, _ -> fail("录制设备报告错误") }
            capture.prepare()
            val screen = getSystemService(MediaProjectionManager::class.java).getMediaProjection(Activity.RESULT_OK, grant)
                ?: throw PhoneFailure("recording_unavailable", "Android 拒绝了媒体投影授权")
            projection = screen
            screen.registerCallback(callback, main)
            display = screen.createVirtualDisplay("DSHX 录屏", width, height, metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, capture.surface, null, main)
                ?: throw PhoneFailure("recording_unavailable", "无法建立录屏画面")
            capture.start()
            started = true
            main.postDelayed(finishRecording, intent.getIntExtra("seconds", 30).coerceIn(2, 120) * 1000L)
        } catch (_: Exception) { fail("Android 未启动录屏") }
        return START_NOT_STICKY
    }

    private fun notification(id: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        val channel = "phone_recording"
        manager.createNotificationChannel(NotificationChannel(channel, "手机录屏", NotificationManager.IMPORTANCE_LOW))
        val end = PendingIntent.getService(this, 0, Intent(this, PhoneRecording::class.java).setAction(stop).putExtra("requestId", id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, channel).setSmallIcon(android.R.drawable.ic_menu_camera)
            .setContentTitle("DSHX 正在录屏").setOngoing(true)
            .addAction(Notification.Action.Builder(null, "停止录屏", end).build()).build()
    }

    private fun allowed() = PhoneControl(this).let { it.enabled() && it.modeEnabled("api") && it.allowed("files") }

    private fun fail(message: String) {
        active?.let { PhoneApiPicker.finish(it, PhoneReply.failure("recording_failed", message)) }
        release()
        stopSelf()
    }

    private fun complete() {
        val id = active ?: return
        val file = output
        val result = if (started && file != null && runCatching { recorder?.stop() }.isSuccess && allowed() && file.length() > 0) {
            val workspace = File(filesDir, "workspace").apply { mkdirs() }
            val target = File(workspace, file.name)
            if (file.renameTo(target)) PhoneReply.success().put("result", "recorded").put("mime", "video/mp4")
                .put("path", "workspace:${target.name}")
            else PhoneReply.failure("write_failed", "无法将录像保存到工作区")
        } else PhoneReply.failure("recording_failed", "录屏已取消或未生成可用视频")
        PhoneApiPicker.finish(id, result)
        release()
        stopSelf()
    }

    private fun release() {
        active = null
        main.removeCallbacks(finishRecording)
        runCatching { display?.release() }
        runCatching { recorder?.release() }
        runCatching { projection?.unregisterCallback(callback); projection?.stop() }
        output?.delete()
        display = null
        recorder = null
        projection = null
        started = false
        output = null
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        if (active != null) {
            active?.let { PhoneApiPicker.finish(it, PhoneReply.failure("cancelled", "录屏已停止")) }
            release()
        }
        super.onDestroy()
    }

    companion object {
        const val stop = "local.dshx.app.STOP_PHONE_RECORDING"
        var active: String? = null
            private set
    }
}
