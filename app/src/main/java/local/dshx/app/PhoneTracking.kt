package local.dshx.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal class PhoneTracking(private val context: Context, private val device: PhoneDevice) {
    fun register(operations: MutableMap<String, PhoneApiOperation>) = with(operations) {
        operation("location_tracking", "限时记录轨迹，可用持续通知在离开应用后采集，并在到达时提醒", "action" to "start、status 或 stop",
            "id" to "查询或停止时必填", "seconds" to "采集最长秒数，10 到 600",
            "background" to "是否在离开 DSHX 后继续，需先打开 DSHX 并允许通知",
            "latitudeE6" to "可选到达点纬度乘 1000000", "longitudeE6" to "可选到达点经度乘 1000000",
            "radius" to "可选到达半径，50 到 5000 米") {
            val action = choice("action", setOf("start", "status", "stop"))
            if (action != "start") {
                if (listOf("seconds", "latitudeE6", "longitudeE6", "radius", "background").any(::has)) invalidApi()
                val job = jobs[text("id")]?.takeIf { it.session == session }
                    ?: throw PhoneFailure("request_unavailable", "找不到当前会话的定位记录")
                if (action == "stop") { dispatch(); job.stop() }
                return@operation job.status()
            }
            if (has("id") || has("latitudeE6") != has("longitudeE6") || has("radius") && !has("latitudeE6")) invalidApi()
            if (!device.allowed("location")) throw PhoneFailure("capability_disabled", "请在 DSHX 设置中允许位置能力")
            if (!device.permission(Manifest.permission.ACCESS_FINE_LOCATION) && !device.permission(Manifest.permission.ACCESS_COARSE_LOCATION))
                PhoneApiDevice.access("允许获取位置")
            if (!device.inForeground()) throw PhoneFailure("foreground_required", "请让 DSHX 保持在前台")
            if (jobs.values.any { it.running }) throw PhoneFailure("busy", "已有一次定位记录在采集")
            val center = if (has("latitudeE6")) doubleArrayOf(int("latitudeE6", -90000000..90000000) / 1e6,
                int("longitudeE6", -180000000..180000000) / 1e6, int("radius", 50..5000, 150).toDouble()) else null
            val manager = context.getSystemService(LocationManager::class.java)
            val provider = if (device.permission(Manifest.permission.ACCESS_FINE_LOCATION) &&
                manager.isProviderEnabled(LocationManager.GPS_PROVIDER)) LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER
            if (!manager.isProviderEnabled(provider)) throw PhoneFailure("location_off", "系统定位不可用")
            val duration = int("seconds", 10..600, 60)
            val background = bool("background", false)
            val notifications = context.getSystemService(NotificationManager::class.java)
            if ((background || center != null) && !notifications.areNotificationsEnabled())
                PhoneApiDevice.access("允许 DSHX 显示定位通知")
            val id = UUID.randomUUID().toString()
            val job = Tracking(session, id, manager, provider, duration, center, background, {
                (background || device.inForeground()) && device.allowed("location") &&
                    context.getSharedPreferences("phone", Context.MODE_PRIVATE).getBoolean("enabled", true) &&
                    context.getSharedPreferences("phone", Context.MODE_PRIVATE).getBoolean("mode_api", true)
            }, { notifyArrival(context, id) })
            dispatch()
            while (jobs.size >= 8) jobs.remove(jobs.keys.first())
            jobs[id] = job
            try {
                if (background) context.startForegroundService(Intent(context, PhoneTrackingService::class.java).putExtra("id", id))
                else job.start()
            } catch (error: Exception) {
                job.stop()
                jobs.remove(id)
                throw error
            }
            job.status()
        }
    }

    internal class Tracking(val session: String, val id: String, private val manager: LocationManager,
                            private val provider: String, private val duration: Int, private val center: DoubleArray?,
                            val background: Boolean, private val active: () -> Boolean, private val onArrival: () -> Unit) : LocationListener {
        val points = ArrayDeque<JSONObject>()
        var running = true
            private set
        private var arrived: Long? = null
        private var failure: String? = null
        private var started = false
        private var onStop: (() -> Unit)? = null
        private val deadline = Runnable { stop() }
        private val watch = object : Runnable {
            override fun run() {
                if (!running) return
                if (active()) main.postDelayed(this, 1000L) else stop()
            }
        }

        fun start(onStop: (() -> Unit)? = null) {
            if (!running || !active()) throw PhoneFailure("cancelled", "定位请求已停止")
            this.onStop = onStop
            manager.requestLocationUpdates(provider, 5000L, 0f, this, Looper.getMainLooper())
            started = true
            main.postDelayed(deadline, duration * 1000L)
            main.postDelayed(watch, 1000L)
        }

        fun fail(message: String) { failure = message; stop() }

        override fun onLocationChanged(location: Location) {
            if (!running || !active()) { stop(); return }
            val row = JSONObject().put("latitude", location.latitude).put("longitude", location.longitude)
                .put("accuracyMeters", location.accuracy.toDouble()).put("timeMs", location.time)
            points.add(row)
            if (points.size > 120) points.removeFirst()
            if (center != null && arrived == null) {
                val distance = FloatArray(1)
                Location.distanceBetween(location.latitude, location.longitude, center[0], center[1], distance)
                if (distance[0] + location.accuracy <= center[2]) {
                    arrived = location.time
                    onArrival()
                }
            }
        }

        fun status() = PhoneReply.success().put("id", id).put("running", running)
            .put("state", if (failure != null) "failed" else if (!running) "stopped" else if (started) "tracking" else "starting")
            .put("error", failure)
            .put("points", JSONArray(points.toList())).put("arrivedAtMs", arrived ?: JSONObject.NULL)
            .put("scope", if (background) "background" else "foreground")

        fun stop() {
            if (!running) return
            running = false
            if (started) runCatching { manager.removeUpdates(this) }
            main.removeCallbacks(deadline)
            main.removeCallbacks(watch)
            onStop?.invoke()
            onStop = null
        }
    }

    companion object {
        private val main = Handler(Looper.getMainLooper())
        private val jobs = linkedMapOf<String, Tracking>()
        fun find(id: String?) = jobs[id]?.takeIf { it.running && it.background }

        private fun notifyArrival(context: Context, id: String) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val channel = "phone_arrival"
            manager.createNotificationChannel(NotificationChannel(channel, "到达提醒", NotificationManager.IMPORTANCE_DEFAULT))
            val notification = Notification.Builder(context, channel).setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("已到达指定范围").setAutoCancel(true).build()
            runCatching { manager.notify(id, 1, notification) }
        }
    }
}

class PhoneTrackingService : Service() {
    private var tracking: PhoneTracking.Tracking? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra("id")
        if (intent?.action == "stop") {
            tracking?.takeIf { it.id == id }?.stop()
            return START_NOT_STICKY
        }
        if (tracking != null) return START_NOT_STICKY
        if (id == null) { stopSelf(); return START_NOT_STICKY }
        val job = PhoneTracking.find(id)
        try {
            val channel = "phone_tracking"
            getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, "持续定位", NotificationManager.IMPORTANCE_LOW))
            val stop = PendingIntent.getService(this, 0, Intent(this, PhoneTrackingService::class.java)
                .setAction("stop").putExtra("id", id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val notice = Notification.Builder(this, channel).setSmallIcon(android.R.drawable.ic_menu_mylocation)
                .setContentTitle("DSHX 正在记录位置").setOngoing(true)
                .addAction(Notification.Action.Builder(null, "停止定位", stop).build()).build()
            if (Build.VERSION.SDK_INT >= 29) startForeground(5426, notice, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            else startForeground(5426, notice)
            if (job == null) { stopSelf(); return START_NOT_STICKY }
            tracking = job
            job.start {
                tracking = null
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        } catch (_: Exception) {
            job?.fail("Android 未启动持续定位")
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        tracking?.stop()
        super.onDestroy()
    }
}
