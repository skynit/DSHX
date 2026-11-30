package local.dshx.app

import android.app.role.RoleManager
import android.content.Context
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.TelecomManager
import android.telephony.PhoneNumberUtils
import org.json.JSONArray
import org.json.JSONObject

class PhoneCallScreening : CallScreeningService() {
    override fun onScreenCall(callDetails: Call.Details) {
        if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) return
        val response = CallResponse.Builder()
        try {
            val prefs = getSharedPreferences("phone", MODE_PRIVATE)
            val number = callDetails.handle?.takeIf { it.scheme == "tel" }?.schemeSpecificPart?.let(::normalize)
            if (number != null && prefs.getBoolean("enabled", true) && prefs.getBoolean("mode_api", true)) {
                when (rules(this).getString(number, null)) {
                    "silence" -> response.setSilenceCall(true)
                    "reject" -> response.setDisallowCall(true).setRejectCall(true)
                }
            }
        } finally { respondToCall(callDetails, response.build()) }
    }

    companion object {
        private fun rules(context: Context) = context.getSharedPreferences("phone_call_rules", Context.MODE_PRIVATE)
        private fun normalize(value: String) = PhoneNumberUtils.normalizeNumber(value)

        internal fun register(context: Context, device: PhoneDevice, operations: MutableMap<String, PhoneApiOperation>) =
            with(operations) {
                operation("call_screening", "查看或管理指定号码的来电静音或拒接规则",
                    "action" to "request、status、silence、reject 或 remove", "number" to "规则针对的来电号码", minSdk = 29) {
                    val action = choice("action", setOf("request", "status", "silence", "reject", "remove"))
                    if (has("number") != (action in setOf("silence", "reject", "remove"))) invalidApi()
                    val manager = context.getSystemService(RoleManager::class.java)
                    val role = RoleManager.ROLE_CALL_SCREENING
                    if (manager == null || !manager.isRoleAvailable(role))
                        throw PhoneFailure("unsupported", "当前设备没有来电筛选角色")
                    val authorized = manager.isRoleHeld(role)
                    if (action == "request" && !authorized) return@operation launch(device, manager.createRequestRoleIntent(role))
                    if (has("number")) {
                        val number = text("number").takeIf { it.matches(Regex("\\+?[0-9][0-9 ()-]{4,29}")) }
                            ?.let(::normalize)?.takeIf { it.count(Char::isDigit) >= 5 } ?: invalidApi()
                        if (action != "remove" && !authorized) PhoneApiDevice.access("授权 DSHX 担任来电筛选应用")
                        val prefs = rules(context)
                        if (!prefs.contains(number) && action != "remove" && prefs.all.size >= 100)
                            throw PhoneFailure("limit_reached", "来电筛选规则最多保留 100 条")
                        dispatch()
                        prefs.edit().apply {
                            if (action == "remove") remove(number) else putString(number, action)
                        }.apply()
                    }
                    PhoneReply.success().put("authorized", authorized).put("rules", JSONArray(rules(context).all.map {
                        JSONObject().put("number", it.key).put("action", it.value)
                    }))
                }
            }
    }
}
