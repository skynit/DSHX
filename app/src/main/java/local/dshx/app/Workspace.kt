package local.dshx.app

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal enum class Shortcut(val title: String, val icon: ImageVector) {
    Knowledge("知识库", Lucide.BookOpen), Files("文件", Lucide.FolderOpen),
    Apps("微应用", Lucide.Blocks), Phone("手机操作", Lucide.Smartphone),
    Memory("记忆", Lucide.NotebookText), Tasks("任务分工", Lucide.Workflow), Logs("运行诊断", Lucide.Activity);

    companion object {
        fun read(saved: String?): List<Shortcut> = saved.orEmpty().split(",")
            .mapNotNull { key -> entries.find { it.name == key } }.distinct().take(4)
            .ifEmpty { listOf(Knowledge, Files, Apps, Phone) }
    }
}

internal fun List<Shortcut>.moveTool(from: Int, to: Int): List<Shortcut> {
    if (from !in indices) return this
    return toMutableList().apply { add(to.coerceIn(indices), removeAt(from)) }
}

private data class RecentChat(val id: String, val title: String, val updated: Long, val running: Boolean)

private enum class HomeDialog { Tools, Manage, History }

@Composable
internal fun Workspace(
    state: EngineState, current: Boolean, webReady: Boolean, operation: JSONObject?,
    request: (String) -> JSONObject, start: () -> Unit, stop: () -> Unit, open: (String) -> Unit,
    chat: () -> Unit, voice: () -> Unit, shortcut: (Shortcut) -> Unit, settings: () -> Unit,
) {
    val context = LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("workspace", Context.MODE_PRIVATE) }
    var tools by remember { mutableStateOf(Shortcut.read(preferences.getString("tools", null))) }
    var pins by remember { mutableStateOf(preferences.getStringSet("pinned", null).orEmpty().toSet()) }
    fun togglePin(id: String) {
        pins = if (id in pins) pins - id else pins + id
        preferences.edit().putStringSet("pinned", pins).apply()
    }
    val colors = MiuixTheme.colorScheme
    val running = state.url != null
    val ready = running && state.policy.connected
    var dialog by remember { mutableStateOf<HomeDialog?>(null) }
    var recent by remember(state.url) { mutableStateOf<List<RecentChat>?>(null) }
    val ordered = remember(recent, pins) { recent.orEmpty().sortedByDescending { it.id in pins } }
    var total by remember(state.url) { mutableIntStateOf(0) }
    var failed by remember(state.url) { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var creating by remember(state.url) { mutableStateOf(false) }
    var createError by remember(state.url) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val visible by rememberUpdatedState(current && running)
    val instance by rememberUpdatedState(state.url)
    LaunchedEffect(current, state.url, ready, retry) {
        if (!current || !ready) return@LaunchedEffect
        failed = false
        try {
            val result = runInterruptible(Dispatchers.IO) { request("list") }
            val items = result.getJSONArray("items")
            recent = List(items.length()) { index ->
                val row = items.getJSONObject(index)
                RecentChat(row.getString("sessionId"), row.getString("title").ifBlank { "未命名对话" },
                    row.getLong("updatedAt"), row.optBoolean("running"))
            }
            total = result.getInt("total")
        } catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    fun create() {
        if (!webReady) { chat(); return }
        if (creating || !visible || !ready) return
        creating = true
        createError = false
        scope.launch {
            try {
                val id = runInterruptible(Dispatchers.IO) { request("create").getString("sessionId") }
                if (visible && instance == state.url) open(id)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { createError = true }
            finally { creating = false }
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("DSHX", Modifier.weight(1f).semantics { heading() }, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        LibraryIcon(Lucide.History, "对话历史", { dialog = HomeDialog.History }, enabled = ready)
        VoiceButton("工作区管理", Lucide.Ellipsis, { dialog = HomeDialog.Manage })
    }
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val tint = if (ready) LocalStatusColor.current else colors.onSurfaceVariantSummary
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(7.dp).background(tint, CircleShape))
                    Text(if (ready && !state.busy) "工作区已就绪" else state.phase, color = tint,
                        fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                }
                if (ready && !webReady) Note("请更新 Android System WebView 后使用对话。")
                else if (ready && !state.busy && recent?.isEmpty() == true) Note("首次使用可在对话页配置模型。")
            }
            WhaleScene(remember { Animatable(1f) }, remember { Animatable(0.55f) }, Modifier.size(78.dp, 60.dp))
        }
        if (!running || state.busy) Note(state.message)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (running) {
                Action(if (!webReady) "查看要求" else if (creating) "创建中…" else "新建对话", ::create, Modifier.weight(1f),
                    enabled = ready && !creating && !state.busy, primary = true, icon = Lucide.Plus)
                Action("语音对话", voice, Modifier.weight(1f), enabled = !state.busy, icon = Lucide.AudioLines)
            } else {
                Action(if (state.busy) "请稍候…" else "启动服务", start, Modifier.weight(1f),
                    enabled = !state.busy, primary = true, icon = Lucide.Play)
                if (state.busy && !state.backup.busy && state.phase != "正在停止")
                    Action("取消启动", stop, Modifier.weight(1f), danger = true)
            }
        }
        if (createError) LinkRow("前往对话页", "未能确认新建结果，请查看已有会话。", chat)
        if (operation != null && operation.optString("state") != "idle") {
            Spacer(Modifier.height(12.dp))
            Note(when (operation.optString("state")) {
                "accepted" -> "重启请求已受理"
                "stopping" -> "正在停止旧引擎"
                "starting" -> "正在等待新引擎就绪"
                "succeeded" -> "引擎重启完成"
                "cancelled" -> "重启已取消"
                else -> operation.optString("message").takeUnless { it.isBlank() || it == "null" } ?: "重启未完成，请查看运行诊断"
            })
        }
    }
    HomeHeading("常用工具", "编辑") { dialog = HomeDialog.Tools }
    Panel(padding = 4) {
        Row(Modifier.fillMaxWidth()) {
            tools.forEach { tool ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                    .clickable(role = Role.Button) { shortcut(tool) }.padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ToolIcon(tool)
                    Text(tool.title, fontSize = 13.sp)
                }
            }
        }
    }
    HomeHeading("最近对话", if (ready) "全部" else null) { dialog = HomeDialog.History }
    Panel(padding = 0) {
        when {
            !running -> Column(Modifier.padding(16.dp)) { Note("启动工作区后可查看最近对话。") }
            !ready -> Column(Modifier.padding(16.dp)) { Note("正在连接会话服务…") }
            failed -> LinkRow("重新加载", "暂时无法读取对话，点此重试。") { retry++ }
            recent == null -> Column(Modifier.padding(16.dp)) { Note("正在读取对话…") }
            recent.isNullOrEmpty() -> LinkRow("模型与会话", "还没有对话，前往配置模型或开始提问。", chat)
            else -> ordered.take(3).forEachIndexed { index, entry ->
                if (index > 0) Box(Modifier.padding(start = 62.dp, end = 14.dp)) { Divider() }
                ChatRow(entry, entry.id in pins, { togglePin(entry.id) }) { open(entry.id) }
            }
        }
    }
    Note("数据保存在本机，模型请求发送至你配置的服务商。")

    if (!current) return
    val close = { dialog = null }
    when (dialog) {
        HomeDialog.Tools -> {
            var selection by remember { mutableStateOf(tools) }
            MemoryDialog("编辑常用工具", close, footer = {
                Action("保存", {
                    preferences.edit().putString("tools", selection.joinToString(",") { it.name }).apply()
                    tools = selection
                    close()
                }, Modifier.fillMaxWidth(), enabled = selection.isNotEmpty(), primary = true)
            }) {
                Note("选择 1 至 4 个工具。左右拖动下方图标排序，点按可移到首位。")
                Row(Modifier.fillMaxWidth()) {
                    selection.forEachIndexed { index, tool ->
                        key(tool) {
                            var drag by remember { mutableFloatStateOf(0f) }
                            Column(Modifier.weight(1f).zIndex(if (drag == 0f) 0f else 1f)
                                .pointerInput(selection) {
                                    detectHorizontalDragGestures(
                                        onDragCancel = { drag = 0f },
                                        onDragEnd = {
                                            val destination = index + (drag / size.width.coerceAtLeast(1)).roundToInt()
                                            selection = selection.moveTool(index, destination)
                                            drag = 0f
                                        },
                                    ) { change, amount -> change.consume(); drag += amount }
                                }
                                .graphicsLayer { translationX = drag }
                                .clickable(role = Role.Button, onClickLabel = "移到首位") { selection = selection.moveTool(index, 0) }
                                .padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                ToolIcon(tool)
                                Text(tool.title, fontSize = 13.sp)
                            }
                        }
                    }
                }
                Divider()
                Shortcut.entries.forEach { tool ->
                    val index = selection.indexOf(tool)
                    val enabled = index >= 0 || selection.size < 4
                    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .toggleable(index >= 0, enabled = enabled, role = Role.Checkbox) {
                            selection = if (it) selection + tool else selection - tool
                        }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        ToolIcon(tool)
                        Text(tool.title, Modifier.weight(1f), color = if (enabled) colors.onSurface else colors.onSurfaceVariantSummary)
                        if (index >= 0) Text("第 ${index + 1} 位", fontSize = 13.sp, color = colors.primary)
                        Icon(if (index >= 0) Lucide.CircleCheck else Lucide.Circle, null, Modifier.size(20.dp),
                            tint = if (index >= 0) colors.primary else colors.outline)
                    }
                }
            }
        }
        HomeDialog.Manage -> MemoryDialog("工作区管理", close) {
            Note(state.message)
            LinkRow("模型与会话", "打开对话页配置模型") { close(); chat() }
            Divider()
            LinkRow("运行诊断", "设备信息与本机日志") { close(); shortcut(Shortcut.Logs) }
            Divider()
            LinkRow("设置", "外观、语音与设备权限") { close(); settings() }
            if (running) Action("停止服务", { close(); stop() }, Modifier.fillMaxWidth(),
                enabled = !state.busy, danger = true, icon = Lucide.Square)
        }
        HomeDialog.History -> MemoryDialog("对话历史", close, scroll = false) {
            val search = rememberTextFieldState()
            LibrarySearch(search, "搜索对话标题")
            val rows = ordered.filter { it.title.contains(search.text.toString().trim(), ignoreCase = true) }
            LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
                if (rows.isEmpty()) item {
                    Note(when {
                        !running -> "请先启动工作区。"
                        failed -> "对话暂时不可用。"
                        recent == null -> "正在读取对话…"
                        else -> "暂无匹配的对话"
                    })
                }
                items(rows, key = { it.id }) { entry ->
                    ChatRow(entry, entry.id in pins, { togglePin(entry.id) }, showPin = true) { close(); open(entry.id) }
                }
            }
            if (total > recent.orEmpty().size) Note("仅在最近 100 条内置顶，更多历史可在对话页查看。")
            Action("前往对话页", { close(); chat() }, Modifier.fillMaxWidth(), enabled = running)
        }
        null -> Unit
    }
}

@Composable
private fun HomeHeading(title: String, label: String?, click: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f).semantics { heading() }, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        if (label != null) Row(Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Button, onClick = click).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 13.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
            Icon(Lucide.ChevronRight, null, Modifier.size(16.dp), tint = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        }
    }
}

@Composable
private fun ToolIcon(tool: Shortcut) {
    val colors = MiuixTheme.colorScheme
    val tint = when (tool) {
        Shortcut.Files -> LocalWarningColor.current
        Shortcut.Phone, Shortcut.Logs -> LocalStatusColor.current
        Shortcut.Tasks -> colors.onSurfaceVariantSummary
        else -> colors.primary
    }
    Box(Modifier.size(36.dp).background(tint.copy(alpha = 0.09f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        Icon(tool.icon, null, Modifier.size(19.dp), tint = tint)
    }
}

@Composable
private fun ChatRow(entry: RecentChat, pinned: Boolean, pin: () -> Unit, showPin: Boolean = false, click: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    val time = Instant.ofEpochMilli(entry.updated).atZone(ZoneId.systemDefault())
    val today = LocalDate.now()
    val label = when (time.toLocalDate()) {
        today -> time.format(DateTimeFormatter.ofPattern("HH:mm"))
        today.minusDays(1) -> "昨天"
        else -> time.format(DateTimeFormatter.ofPattern(if (time.year == today.year) "M月d日" else "yyyy.MM.dd"))
    }
    val pinLabel = if (pinned) "取消置顶" else "置顶对话"
    Row(Modifier.fillMaxWidth().combinedClickable(role = Role.Button, onClick = click, onLongClickLabel = pinLabel,
        onLongClick = pin).heightIn(min = 64.dp)
        .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(36.dp).background(colors.secondary, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Icon(if (pinned) Lucide.Pin else Lucide.MessageSquareText, if (pinned) "已置顶" else null,
                Modifier.size(19.dp), tint = if (pinned) colors.primary else colors.onSurfaceVariantSummary)
        }
        Column(Modifier.weight(1f)) {
            Text(entry.title, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (entry.running) Note("正在回答…")
        }
        Text(label, fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
        if (showPin) LibraryIcon(if (pinned) Lucide.PinOff else Lucide.Pin, pinLabel, pin)
    }
}
