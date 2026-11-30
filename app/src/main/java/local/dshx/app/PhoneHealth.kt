package local.dshx.app

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.reflect.KClass

internal class PhoneHealth(private val context: Context) {
    fun register(operations: MutableMap<String, PhoneApiOperation>) = with(operations) {
        operation("health_records", "读取用户授权的健康记录",
            "type" to types.keys.joinToString("、"), "start" to "带时区的起始时间",
            "end" to "带时区的截止时间，最长 30 天", minSdk = 28, background = true) {
            val type = types.getValue(choice("type", types.keys))
            val start = timestamp("start")
            val end = timestamp("end")
            if (end <= start || end.epochSecond - start.epochSecond > 30L * 86400L) invalidApi()
            if (HealthConnectClient.getSdkStatus(context) != HealthConnectClient.SDK_AVAILABLE) {
                throw PhoneFailure("health_provider_unavailable", "设备需要安装或更新 Health Connect")
            }
            val client = HealthConnectClient.getOrCreate(context)
            val response = runBlocking {
                if (HealthPermission.getReadPermission(type) !in client.permissionController.getGrantedPermissions())
                    throw PhoneFailure("permission_required", "请在 DSHX 手机操作与权限中授予对应健康数据权限")
                check()
                client.readRecords(ReadRecordsRequest(type, TimeRangeFilter.between(start, end), pageSize = 80))
            }
            val rows = response.records.map { record ->
                check()
                when (record) {
                    is StepsRecord -> range(record.startTime, record.endTime).put("count", record.count)
                    is ExerciseSessionRecord -> range(record.startTime, record.endTime)
                        .put("type", record.exerciseType).put("title", record.title.orEmpty().take(150))
                    is SleepSessionRecord -> range(record.startTime, record.endTime)
                    is HeartRateRecord -> range(record.startTime, record.endTime).put("samples",
                        JSONArray(record.samples.take(30).map { JSONObject().put("time", it.time.toString()).put("bpm", it.beatsPerMinute) }))
                        .put("samplesTruncated", record.samples.size > 30)
                    else -> error("Unexpected Health Connect record")
                }
            }
            PhoneReply.success().put("records", JSONArray(rows)).put("truncated", response.pageToken != null)
        }
    }

    private fun PhoneApiCall.timestamp(key: String) = runCatching { OffsetDateTime.parse(text(key)).toInstant() }
        .getOrElse { invalidApi() }
    private fun range(start: Instant, end: Instant) = JSONObject().put("start", start.toString()).put("end", end.toString())

    companion object {
        private val types: Map<String, KClass<out Record>> = mapOf("steps" to StepsRecord::class,
            "exercise" to ExerciseSessionRecord::class, "sleep" to SleepSessionRecord::class, "heart_rate" to HeartRateRecord::class)
        val permissions get() = types.values.map(HealthPermission::getReadPermission).toSet()
    }
}

class PhoneHealthPermissionActivity : android.app.Activity() {
    override fun onCreate(savedInstanceState: android.os.Bundle?) {
        super.onCreate(savedInstanceState)
        android.app.AlertDialog.Builder(this)
            .setTitle("DSHX 健康数据权限")
            .setMessage("助手按你的请求读取已授权的步数、锻炼、睡眠或心率。读取结果随当前会话返回。使用云端模型时，结果会发送给该模型。可在 Health Connect 中撤销权限。")
            .setPositiveButton(android.R.string.ok) { _, _ -> finish() }
            .setOnCancelListener { finish() }.show()
    }
}
