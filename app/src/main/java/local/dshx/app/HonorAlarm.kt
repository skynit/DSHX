package local.dshx.app

import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** 荣耀时钟可能接受文本替换但不更新滚轮；提交前以实际选中值和响铃倒计时为准。 */
internal object HonorAlarm {
    private const val PACKAGE = "com.hihonor.deskclock"
    private val selected = Regex("已选中[，,]\\s*(\\d{1,2})")
    private val countdown = Regex("(?:(\\d+)\\s*天\\s*)?(?:(\\d+)\\s*小时\\s*)?(?:(\\d+)\\s*分钟\\s*)?后响铃")

    fun save(node: AccessibilityNodeInfo): Boolean = node.packageName?.toString() == PACKAGE &&
        node.viewIdResourceName == "$PACKAGE:id/icon2" && node.contentDescription?.toString() == "完成"

    fun verify(nodes: List<AccessibilityNodeInfo>, args: JSONObject) {
        val picker = nodes.filter { it.viewIdResourceName == "$PACKAGE:id/hwadvancednumberpicker_textview" }
        val once = nodes.any { it.viewIdResourceName == "$PACKAGE:id/detail" &&
            it.refresh() && it.text?.toString() == "只响一次" }
        if (!once && !args.has("alarmDate") && nodes.any {
                it.viewIdResourceName == "$PACKAGE:id/detail" && it.refresh() &&
                    it.text?.toString()?.let { text -> text.contains("每天") || text.contains("工作日") || text.contains("周") } == true
            }) return
        val date = runCatching { LocalDate.parse(args.getString("alarmDate")) }.getOrNull()
            ?: throw PhoneFailure("alarm_confirmation_required", "保存荣耀闹钟前请提供用户确认的单次日期、小时和分钟")
        val hour = args.optInt("alarmHour", -1)
        val minute = args.optInt("alarmMinute", -1)
        val actual = picker.map { node ->
            if (node.refresh()) selected.find(node.contentDescription?.toString().orEmpty())?.groupValues?.get(1)?.toIntOrNull() else null
        }
        if (hour !in 0..23 || minute !in 0..59 || actual != listOf(hour, minute)) {
            throw PhoneFailure("alarm_time_mismatch", "时钟滚轮实际选中 ${actual.joinToString(":")}，请先提交输入并核对再保存")
        }
        val time = LocalTime.of(hour, minute)
        val now = ZonedDateTime.now()
        val local = date.atTime(time)
        val offsets = now.zone.rules.getValidOffsets(local)
        if (offsets.size != 1) throw PhoneFailure("alarm_date_unverified", "当地时区在目标时刻发生切换，需要手动核对响铃日期")
        val expected = Duration.between(now.toInstant(), local.toInstant(offsets.single())).seconds
        val info = nodes.singleOrNull { it.viewIdResourceName == "$PACKAGE:id/next_alarm_time_diff" }
        val display = info?.takeIf { it.refresh() }?.text?.toString().orEmpty()
        val actualMinutes = parseMinutes(display)
        if (!once || expected < 0 || actualMinutes == null || kotlin.math.abs(actualMinutes * 60 - expected) > 90) {
            throw PhoneFailure("alarm_date_unverified", "时钟当前没有确认指定日期的单次响铃，请检查重复设置和响铃倒计时")
        }
    }

    internal fun parseMinutes(text: String): Long? {
        val fields = countdown.matchEntire(text.trim())?.groupValues?.drop(1) ?: return null
        if (fields.all { it.isEmpty() }) return null
        val (days, hours, minutes) = fields.map { it.toIntOrNull() ?: 0 }
        return days * 1440L + hours * 60L + minutes
    }
}
