package local.dshx.app

import android.content.Context
import android.content.Intent
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject

/** Android API 模式的固定操作目录。每项只接受自己声明的参数。 */
internal class PhoneApi(context: Context, device: PhoneDevice, private val legacy: AndroidActions) {
    private val actions = buildMap {
        PhoneApiIntents(context, device).register(this)
        PhoneApiDevice(context, device).register(this)
        PhoneApiData(context, device).register(this)
        PhoneApiPicker(context, device).register(this)
        PhoneReminders(context).register(this)
        PhoneHealth(context).register(this)
        PhoneTracking(context, device).register(this)
    }

    fun validate(method: String, input: JSONObject) {
        if (method == "api_catalog") {
            if (input.length() != 0) invalidApi()
            return
        }
        request(input)
    }

    fun execute(method: String, input: JSONObject, session: String, check: () -> Unit, dispatch: () -> Unit): JSONObject {
        check()
        if (method == "api_catalog") {
            val operations = JSONArray()
            for ((name, operation) in actions) {
                operations.put(JSONObject().put("name", name).put("description", operation.description)
                    .put("fields", JSONObject(operation.fields)).put("minimumAndroidApi", operation.minSdk)
                    .put("supportedVersion", Build.VERSION.SDK_INT >= operation.minSdk))
            }
            return PhoneReply.success().put("operations", operations).put("existingClockAndAppActions", JSONArray(legacy.names()))
        }
        val (operation, args) = request(input)
        if (Build.VERSION.SDK_INT < operation.minSdk) throw PhoneFailure("unsupported", "此操作需要 Android API ${operation.minSdk} 或更新版本")
        return operation.run(PhoneApiCall(args, session, check, dispatch))
    }

    fun background(input: JSONObject): Boolean = actions[input.optString("operation")]?.background == true

    private fun request(input: JSONObject): Pair<PhoneApiOperation, JSONObject> {
        if (input.keys().asSequence().any { it != "operation" && it != "arguments" }) invalidApi()
        val name = input.opt("operation") as? String ?: invalidApi()
        val operation = actions[name] ?: throw PhoneFailure("unknown_api_operation", "请先查看 Android API 操作目录")
        val args = if (input.has("arguments")) input.optJSONObject("arguments") ?: invalidApi() else JSONObject()
        if (args.keys().asSequence().any { it !in operation.fields }) invalidApi()
        return operation to args
    }

    companion object {
        val methods = setOf("api_catalog", "api")
    }
}

internal class PhoneApiOperation(
    val description: String,
    val fields: Map<String, String>,
    val minSdk: Int,
    val background: Boolean,
    val run: PhoneApiCall.() -> JSONObject,
)

internal fun MutableMap<String, PhoneApiOperation>.operation(
    name: String, description: String, vararg fields: Pair<String, String>,
    minSdk: Int = 26, background: Boolean = false, run: PhoneApiCall.() -> JSONObject,
) {
    check(put(name, PhoneApiOperation(description, fields.toMap(), minSdk, background, run)) == null)
}

internal fun invalidApi(): Nothing = throw PhoneFailure("invalid_args", "Android API 参数缺失、类型错误或超出范围")

internal class PhoneApiCall(
    private val args: JSONObject,
    val session: String,
    val check: () -> Unit,
    val dispatch: () -> Unit,
) {
    fun has(key: String): Boolean = args.has(key)
    fun text(key: String, default: String? = null): String {
        if (default != null && !has(key)) return default
        val value = args.opt(key) as? String ?: invalidApi()
        PhoneService.requireInput(value)
        if (value.isBlank() && default == null) invalidApi()
        return value
    }

    fun choice(key: String, choices: Set<String>, default: String? = null): String =
        text(key, default).takeIf { it in choices } ?: invalidApi()

    fun number(key: String, range: LongRange, default: Long? = null): Long {
        if (default != null && !has(key)) return default
        val value = args.opt(key) as? Number ?: invalidApi()
        return value.toLong().takeIf { it in range && value.toDouble() == it.toDouble() } ?: invalidApi()
    }

    fun int(key: String, range: IntRange, default: Int? = null): Int =
        number(key, range.first.toLong()..range.last.toLong(), default?.toLong()).toInt()

    fun bool(key: String, default: Boolean? = null): Boolean {
        if (default != null && !has(key)) return default
        return args.opt(key) as? Boolean ?: invalidApi()
    }

    fun texts(key: String, max: Int): List<String> {
        val list = args.optJSONArray(key) ?: invalidApi()
        if (list.length() !in 1..max) invalidApi()
        return (0 until list.length()).map { index ->
            val value = list.opt(index) as? String ?: invalidApi()
            PhoneService.requireInput(value)
            value.takeIf(String::isNotBlank) ?: invalidApi()
        }
    }

    fun launch(device: PhoneDevice, intent: Intent, state: String = "awaiting_user"): JSONObject {
        device.launch(intent, check, dispatch)
        return PhoneReply.success().put("accepted", true).put("result", state).put("handoff", true)
    }
}
