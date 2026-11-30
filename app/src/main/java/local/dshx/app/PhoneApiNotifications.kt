package local.dshx.app

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.session.MediaSessionManager
import android.os.Bundle
import android.service.notification.NotificationListenerService
import org.json.JSONArray
import org.json.JSONObject

class PhoneNotifications : NotificationListenerService() {
    override fun onListenerConnected() { current = this }
    override fun onListenerDisconnected() { if (current === this) current = null }
    override fun onDestroy() { if (current === this) current = null; super.onDestroy() }

    companion object {
        @Volatile internal var current: PhoneNotifications? = null
            private set
    }
}

internal object PhoneApiNotifications {
    fun register(context: Context, operations: MutableMap<String, PhoneApiOperation>) = with(operations) {
        operation("notifications", "列出当前通知和支持的交互", "package" to "可选应用包名") {
            val target = text("package", "")
            if (target.isNotEmpty() && !PhoneApiIntents.packageName.matches(target)) invalidApi()
            val rows = service().activeNotifications.orEmpty().asSequence().filter { target.isEmpty() || it.packageName == target }
                .sortedByDescending { it.postTime }.take(40).map { entry ->
                    val notification = entry.notification
                    val actions = notification.actions.orEmpty().take(10).mapIndexed { index, action ->
                        JSONObject().put("index", index).put("label", action.title.toString().take(150))
                            .put("reply", action.remoteInputs.orEmpty().any { it.allowFreeFormInput })
                    }
                    JSONObject().put("key", entry.key).put("package", entry.packageName).put("timeMs", entry.postTime)
                        .put("title", notification.extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().take(200))
                        .put("text", notification.extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().take(400))
                        .put("clearable", entry.isClearable).put("canOpen", notification.contentIntent != null)
                        .put("actions", JSONArray(actions))
                }.toList()
            PhoneReply.success().put("notifications", JSONArray(rows))
        }
        operation("notification_action", "打开、清除、稍后显示或操作一条明确指定的通知",
            "key" to "通知编号", "action" to "open、dismiss、snooze、button 或 reply",
            "index" to "button 或 reply 使用的动作编号", "text" to "回复正文", "minutes" to "稍后显示的分钟数") {
            val key = text("key")
            val action = choice("action", setOf("open", "dismiss", "snooze", "button", "reply"))
            if (has("index") != (action == "button" || action == "reply") || has("text") != (action == "reply") ||
                has("minutes") && action != "snooze") invalidApi()
            val listener = service()
            val entry = listener.getActiveNotifications(arrayOf(key)).orEmpty().singleOrNull()
                ?: throw PhoneFailure("notification_gone", "通知已消失，请重新读取")
            if (action == "dismiss" || action == "snooze") {
                if (!entry.isClearable) throw PhoneFailure("protected_notification", "系统要求保留此通知")
                val minutes = int("minutes", 1..1440, 15)
                dispatch()
                if (action == "dismiss") listener.cancelNotification(key) else listener.snoozeNotification(key, minutes * 60000L)
                return@operation PhoneReply.success().put("result", "submitted")
            }
            val selected = if (action == "open") null else entry.notification.actions.orEmpty().getOrNull(int("index", 0..9))
                ?: throw PhoneFailure("action_unavailable", "原应用未提供该通知动作")
            val pending = (if (action == "open") entry.notification.contentIntent else selected?.actionIntent)
                ?: throw PhoneFailure("action_unavailable", "原应用未提供该通知动作")
            val fill = if (action == "reply") {
                val input = selected?.remoteInputs.orEmpty().singleOrNull { it.allowFreeFormInput }
                    ?: throw PhoneFailure("action_unavailable", "这条通知没有可用的文字回复框")
                Intent().also { RemoteInput.addResultsToIntent(arrayOf(input), it, Bundle().apply { putCharSequence(input.resultKey, text("text")) }) }
            } else {
                if (selected?.remoteInputs?.isNotEmpty() == true) invalidApi()
                null
            }
            dispatch()
            try { pending.send(context, 0, fill) }
            catch (_: PendingIntent.CanceledException) { throw PhoneFailure("notification_gone", "通知操作已失效，请重新读取") }
            PhoneReply.success().put("result", "submitted").put("handoff", pending.isActivity)
        }
        operation("media_playback", "读取播放状态，或控制指定播放器",
            "action" to "可选，play、pause、previous、next 或 seek", "package" to "控制时必填，播放器包名",
            "positionMs" to "seek 时必填，目标位置毫秒") {
            service()
            val manager = context.getSystemService(MediaSessionManager::class.java)
            val sessions = manager.getActiveSessions(ComponentName(context, PhoneNotifications::class.java))
            if (!has("action")) {
                if (has("positionMs")) invalidApi()
                val target = text("package", "")
                val rows = sessions.filter { target.isEmpty() || it.packageName == target }.take(30).map {
                    JSONObject().put("package", it.packageName).put("title", it.metadata?.description?.title?.toString().orEmpty().take(300))
                        .put("state", it.playbackState?.state ?: JSONObject.NULL).put("positionMs", it.playbackState?.position ?: JSONObject.NULL)
                }
                return@operation PhoneReply.success().put("sessions", JSONArray(rows))
            }
            val target = text("package")
            val action = choice("action", controls.keys)
            if (has("positionMs") != (action == "seek")) invalidApi()
            val player = sessions.singleOrNull { it.packageName == target }
                ?: throw PhoneFailure("player_unavailable", "没有找到唯一的指定播放器")
            if ((player.playbackState?.actions ?: 0L) and controls.getValue(action) == 0L)
                throw PhoneFailure("action_unavailable", "播放器未声明支持这个动作")
            val position = if (action == "seek") number("positionMs", 0L..864000000L) else 0L
            dispatch()
            val transport = player.transportControls
            when (action) {
                "play" -> transport.play()
                "pause" -> transport.pause()
                "previous" -> transport.skipToPrevious()
                "next" -> transport.skipToNext()
                "seek" -> transport.seekTo(position)
            }
            PhoneReply.success().put("result", "submitted")
        }
    }

    private fun service() = PhoneNotifications.current ?: PhoneApiDevice.access("开启 DSHX 通知访问权限")
    private val controls = mapOf("play" to android.media.session.PlaybackState.ACTION_PLAY, "pause" to android.media.session.PlaybackState.ACTION_PAUSE,
            "previous" to android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS, "next" to android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT,
            "seek" to android.media.session.PlaybackState.ACTION_SEEK_TO)
}
