package local.dshx.app

import android.app.Activity
import android.graphics.Rect
import android.view.View
import android.view.ViewTreeObserver
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import com.composables.icons.lucide.AudioLines
import com.composables.icons.lucide.PhoneOff
import com.composables.icons.lucide.House
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.MessageSquare
import com.composables.icons.lucide.MessagesSquare
import com.composables.icons.lucide.Settings2
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Ellipsis
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.Save
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.Mic
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Phone
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Upload
import com.composables.icons.lucide.X
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import top.yukonga.miuix.kmp.utils.MiuixIndication

data class BundleInfo(val dsh: String, val node: String, val abi: String, val unpackedSize: Long)

internal enum class AppPage(val title: String, val settings: Boolean = false) {
    Home("DSHX"), Chat("对话"), Settings("设置", true), Voice("语音对话"), Logs("运行诊断"), Library("知识库"),
    Assistant("助手与资料", true), VoiceOptions("语音交互", true), Tasks("任务分工", true),
    Permissions("手机操作与权限", true), Hosting("实验体", true), HostingOptions("培养设置", true),
    Apps("微应用", true), TunnelChat("聊天设置", true), WebShares("网页共享", true), Backup("备份与恢复", true), Update("应用更新", true),
    TunnelInbox("消息");

    val previous: AppPage get() = when {
        this == HostingOptions -> Hosting
        settings && this != Settings -> Settings
        else -> Home
    }
}

private const val TUNNEL_TAB = 4

internal val LocalStatusColor = staticCompositionLocalOf { Color(0xFF23845F) }
internal val LocalWarningColor = staticCompositionLocalOf { Color(AppColors(dark = false).warning) }

internal fun isDarkTheme(theme: String, systemDark: Boolean) = theme == "dark" || theme == "system" && systemDark

/** One semantic palette is shared by the Miuix controls and product surfaces. */
@Composable
private fun AppTheme(theme: String, content: @Composable () -> Unit) {
    val dark = isDarkTheme(theme, isSystemInDarkTheme())
    val palette = remember(dark) { AppColors(dark) }
    val background = Color(palette.background)
    val surface = Color(palette.surface)
    val text = Color(palette.text)
    val muted = Color(palette.muted)
    val border = Color(palette.border)
    val primary = Color(palette.primary)
    val input = Color(palette.input)
    val selected = Color(palette.selected)
    val danger = Color(palette.danger)
    val colors = if (dark) darkColorScheme() else lightColorScheme()
    val view = LocalView.current
    @Suppress("DEPRECATION")
    SideEffect {
        (view.context as? Activity)?.window?.apply {
            statusBarColor = background.toArgb()
            navigationBarColor = surface.toArgb()
            decorView.systemUiVisibility = if (dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        }
    }
    CompositionLocalProvider(
        LocalStatusColor provides Color(palette.success),
        LocalWarningColor provides Color(palette.warning),
    ) {
        MiuixTheme(colors = colors.copy(
            primary = primary, onPrimary = if (dark) Color(0xFF172336) else Color.White,
            surface = background, onSurface = text, surfaceVariant = surface,
            onSurfaceSecondary = text, onSurfaceVariantSummary = muted,
            onSurfaceVariantActions = muted, surfaceContainer = surface,
            onSurfaceContainer = text, onSurfaceContainerVariant = muted,
            surfaceContainerHigh = input, secondary = selected, onSecondary = text,
            error = danger, onError = text,
            outline = border, dividerLine = border,
            secondaryVariant = border, onSecondaryVariant = text,
            disabledPrimaryButton = border, disabledOnPrimaryButton = muted,
            background = background, onBackground = text,
        ), content = content)
    }
}

@Composable
fun DshScreen(
    state: EngineState, bundle: BundleInfo, webVersion: String?, theme: String,
    onTheme: (String) -> Unit, onStart: () -> Unit, onStop: () -> Unit,
    diagnostics: () -> String, pageError: String?, onReload: () -> Unit,
    assistantStore: AssistantStore,
    tunnelChat: TunnelChatRuntime, tunnelChatState: TunnelChatRuntimeState,
    memoryStore: MemoryStore, onMemory: (String, org.json.JSONObject) -> org.json.JSONObject,
    onHosting: (String, org.json.JSONObject) -> org.json.JSONObject,
    onWorkspace: (String) -> org.json.JSONObject, onOpenSession: (String) -> Unit,
    knowledgeStore: KnowledgeStore, onKnowledge: (String, org.json.JSONObject) -> org.json.JSONObject,
    knowledgePicking: Boolean, onKnowledgeFile: (String, org.json.JSONObject) -> Unit,
    libraryStore: LibraryStore, libraryRevision: Int, libraryBusy: Boolean,
    libraryMessage: String?, onLibraryFile: (String, String?) -> Unit,
    backupPicking: Boolean, onBackup: (Boolean) -> Unit,
    phone: PhoneControl, phoneRevision: Int, onPhonePermission: (String) -> Unit,
    voice: VoiceControl, voiceState: VoiceControl.State, onVoice: (String) -> Unit,
    chat: @Composable (Modifier, Boolean) -> Unit,
    canSwipeChat: (Int) -> Boolean = { true },
    startup: Boolean = false, onStartupFinished: () -> Unit = {},
    onApps: (String, org.json.JSONObject) -> org.json.JSONObject = { _, _ -> error("微应用管理尚未连接。") },
    onCreateApp: (org.json.JSONObject) -> org.json.JSONObject = { error("微应用创建尚未连接。") },
    enginePage: String? = null, onEnginePageHandled: () -> Unit = {},
    engineInfo: () -> org.json.JSONObject = { org.json.JSONObject() },
    engineStatus: () -> org.json.JSONObject = { org.json.JSONObject() },
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settingsPage by rememberSaveable { mutableStateOf(AppPage.Settings) }
    var tunnelSettings by rememberSaveable { mutableStateOf(false) }
    var tunnelConversationId by rememberSaveable { mutableStateOf<String?>(null) }
    var logs by rememberSaveable { mutableStateOf(false) }
    var library by rememberSaveable { mutableStateOf(false) }
    var libraryTab by rememberSaveable { mutableStateOf("documents") }
    var settingsOrigin by rememberSaveable { mutableStateOf(AppPage.Settings) }
    var confirmStop by remember(state.url) { mutableStateOf(false) }
    val backGesture = remember { BackGesture() }
    var logText by remember { mutableStateOf("") }
    val savedPages = rememberSaveableStateHolder()
    val tabPage = when (tab) {
        1 -> AppPage.Chat
        2 -> settingsPage
        3 -> AppPage.Voice
        TUNNEL_TAB -> if (tunnelSettings) AppPage.TunnelChat else AppPage.TunnelInbox
        else -> AppPage.Home
    }
    val page = when {
        library -> AppPage.Library
        logs -> AppPage.Logs
        else -> tabPage
    }
    val previousPage = when {
        library || logs -> tabPage
        tab == TUNNEL_TAB && tunnelSettings -> AppPage.TunnelInbox
        tab == 2 && settingsPage.previous == AppPage.Settings -> settingsOrigin
        else -> page.previous
    }
    val showTabs = page in listOf(AppPage.Home, AppPage.Chat, AppPage.Voice, AppPage.TunnelInbox, AppPage.Settings)
    val marks = rememberInboxMarks(tunnelChat.settings())
    val tunnelConversationOpen = page == AppPage.TunnelInbox &&
        tunnelChatState.conversations.any { it.conversationId == tunnelConversationId }
    val visited = remember { mutableSetOf(page) }
    SideEffect { visited += page }
    val running = state.url != null
    val specimen = rememberSpecimenState(running, page == AppPage.Hosting || page == AppPage.HostingOptions,
        page == AppPage.HostingOptions, onHosting)
    val webReady = (webVersion?.substringBefore('.')?.toIntOrNull() ?: 0) >= 126
    var keyboardOpen by remember { mutableStateOf(false) }
    val view = LocalView.current
    DisposableEffect(view) {
        val visible = Rect()
        // The target-28 window resizes for the keyboard before Compose receives
        // its insets. Observe the visible window instead of consumed IME insets.
        val listener = ViewTreeObserver.OnGlobalLayoutListener {
            view.getWindowVisibleDisplayFrame(visible)
            keyboardOpen = view.rootView.height - visible.bottom > view.rootView.height / 5
        }
        view.viewTreeObserver.addOnGlobalLayoutListener(listener)
        onDispose { view.viewTreeObserver.removeOnGlobalLayoutListener(listener) }
    }
    fun leaveVoice() {
        if (page == AppPage.Voice) onVoice("leave-talk")
    }
    fun openLogs() { leaveVoice(); backGesture.reset(); logText = diagnostics(); logs = true }
    fun selectTab(index: Int) {
        backGesture.reset()
        if (index != 3) leaveVoice()
        tab = index
        logs = false
        library = false
        if (index == 2) {
            settingsPage = AppPage.Settings
            settingsOrigin = AppPage.Settings
        }
        if (index == TUNNEL_TAB) tunnelSettings = false
    }
    fun openSettings(target: AppPage) {
        val origin = page
        selectTab(2)
        settingsOrigin = origin
        settingsPage = target
    }
    fun openLibrary(target: String = "documents") {
        backGesture.reset()
        libraryTab = target
        library = true
    }
    fun goBack() {
        backGesture.reset()
        when {
            library -> library = false
            logs -> logs = false
            tab == TUNNEL_TAB && tunnelSettings -> tunnelSettings = false
            tab == 2 && settingsPage != AppPage.Settings -> when (previousPage) {
                AppPage.Home -> selectTab(0)
                AppPage.Voice -> selectTab(3)
                else -> settingsPage = previousPage
            }
            else -> selectTab(0)
        }
    }
    LaunchedEffect(enginePage, startup, running) {
        if (!startup) when (enginePage) {
            "chat" -> if (running) { selectTab(1); onEnginePageHandled() }
            "voice" -> { selectTab(3); onEnginePageHandled() }
            "logs" -> { openLogs(); onEnginePageHandled() }
        }
    }
    BackHandler(library || logs) { goBack() }
    AppTheme(theme) {
        if (startup) {
            StartupScreen(state, onStartupFinished)
            return@AppTheme
        }
        if (confirmStop) MemoryDialog("停止本机服务？", { confirmStop = false }) {
            Note("对话和语音将暂停，已有记录会保留。之后可在工作台重新启动。")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Action("取消", { confirmStop = false }, Modifier.weight(1f))
                Action("确认停止", { confirmStop = false; onStop() }, Modifier.weight(1f),
                    enabled = running && !state.busy, danger = true)
            }
        }
        Scaffold(
            modifier = Modifier.clipToBounds(),
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                val phoneActive by phone.window.active.collectAsState()
                if (phoneActive) Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.End) {
                    Action("停止手机操作", onClick = phone.window::stop, icon = Lucide.Square, danger = true)
                }
            },
            bottomBar = {
                val showVoice = page != AppPage.Voice && voiceState.active && voice.talking
                val showNavigation = showTabs && !keyboardOpen && !tunnelConversationOpen
                if (showVoice || showNavigation) Column(Modifier.background(MiuixTheme.colorScheme.surfaceVariant)) {
                    if (showVoice) {
                        Divider()
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button,
                                onClickLabel = "返回语音对话") { selectTab(3) },
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Lucide.AudioLines, null, Modifier.size(20.dp), tint = MiuixTheme.colorScheme.primary)
                                Text(voiceState.status, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            VoiceButton("结束语音", Lucide.PhoneOff, { onVoice("stop") }, danger = true)
                        }
                    }
                    if (!showNavigation) return@Column
                    Divider()
                    Row(Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(Triple("工作台", Lucide.House, 0), Triple("对话", Lucide.MessageSquare, 1),
                            Triple("语音", Lucide.AudioLines, 3), Triple("消息", Lucide.MessagesSquare, TUNNEL_TAB),
                            Triple("设置", Lucide.Settings2, 2)).forEach { (label, icon, index) ->
                            val selected = tab == index
                            val colors = MiuixTheme.colorScheme
                            val color = if (selected) colors.primary else colors.onSurfaceVariantSummary
                            Column(Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
                                .selectable(selected, role = Role.Tab, onClick = { selectTab(index) }),
                                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(Modifier.size(48.dp, 30.dp).background(
                                    if (selected) colors.primary.copy(alpha = 0.11f) else Color.Transparent,
                                    RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(21.dp), tint = color)
                                    if (index == TUNNEL_TAB && tunnelChatState.conversations.any(marks::unread)) {
                                        Box(Modifier.align(Alignment.TopEnd).size(8.dp).background(colors.primary, RoundedCornerShape(4.dp))
                                            .semantics { contentDescription = "有未读消息" })
                                    }
                                }
                                Text(label, fontSize = 12.sp, color = color, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                            }
                        }
                    }
                }
            },
        ) { padding ->
            BackPages(page, previousPage, backGesture,
                enabled = !library && !logs && !tunnelConversationOpen && page != AppPage.Home, onBack = ::goBack,
                pages = if (tunnelConversationOpen || !showTabs) emptyList() else
                    listOf(AppPage.Home, AppPage.Chat, AppPage.Voice, AppPage.TunnelInbox, AppPage.Settings),
                onPage = { selectTab(when (it) {
                    AppPage.Chat -> 1; AppPage.Voice -> 3; AppPage.TunnelInbox -> TUNNEL_TAB; AppPage.Settings -> 2; else -> 0
                }) },
                web = page == AppPage.Chat && running && webReady && pageError == null,
                canSwipe = { page != AppPage.Chat || !running || !webReady || pageError != null || canSwipeChat(it) },
                modifier = Modifier.padding(padding).fillMaxSize()) { shownPage, current ->
                savedPages.SaveableStateProvider(shownPage.name) {
                    DisposableEffect(shownPage) {
                        onDispose { if (shownPage !in visited) savedPages.removeState(shownPage.name) }
                    }
                    val showLogs = shownPage == AppPage.Logs
                    val scroll = rememberScrollState()
                    if (shownPage == AppPage.Library) {
                        LibraryScreen(Modifier.fillMaxSize(), { library = false }, running, state.busy, onStart,
                            memoryStore, onMemory, knowledgeStore, state.knowledgeFiles, knowledgePicking, onKnowledge, onKnowledgeFile,
                            libraryStore, libraryRevision, libraryBusy, libraryMessage, onLibraryFile, visible = current, tab = libraryTab, select = { libraryTab = it })
                    } else if (shownPage == AppPage.Chat && !showLogs && running && webReady && pageError == null) {
                        chat(Modifier.fillMaxSize(), current)
                    } else if (shownPage == AppPage.Voice && !showLogs) {
                        VoiceChat(Modifier.fillMaxSize(), voice, voiceState, running, state.busy, onVoice, onStart,
                            onSettings = { openSettings(AppPage.VoiceOptions) })
                    } else if (shownPage == AppPage.TunnelInbox) {
                        TunnelChatScreen(tunnelChat, tunnelChatState, marks, visible = current,
                            selectedConversationId = tunnelConversationId, onSelect = { tunnelConversationId = it }, onSettings = {
                            backGesture.reset()
                            tunnelSettings = true
                        })
                    } else if (shownPage == AppPage.Hosting || shownPage == AppPage.HostingOptions) {
                        SpecimenScreen(specimen, running, shownPage == AppPage.HostingOptions, current, ::goBack,
                            onOptions = { backGesture.reset(); settingsPage = AppPage.HostingOptions },
                            onSaved = { backGesture.reset(); settingsPage = AppPage.Hosting },
                            openSession = { onOpenSession(it); selectTab(1) })
                    } else {
                        BoxWithConstraints(Modifier.fillMaxSize().verticalScroll(scroll)) {
                          val gutter = if (maxWidth >= 600.dp) 32.dp else 16.dp
                          Column(
                            Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxWidth().padding(horizontal = gutter, vertical = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(if (shownPage == AppPage.Home) 8.dp else 12.dp),
                          ) {
                            val hasBack = shownPage.settings && shownPage != AppPage.Settings || shownPage == AppPage.Chat
                            if (shownPage != AppPage.Apps && shownPage != AppPage.Home) Row(Modifier.fillMaxWidth().offset(x = if (hasBack) (-12).dp else 0.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                if (hasBack) {
                                    val backLabel = when {
                                        shownPage == AppPage.TunnelChat && tab == TUNNEL_TAB -> "返回消息"
                                        previousPage == AppPage.Voice -> "返回语音对话"
                                        previousPage == AppPage.Home -> "返回工作台"
                                        shownPage.settings && shownPage != AppPage.Settings -> "返回设置总览"
                                        else -> "返回工作台"
                                    }
                                    LibraryIcon(Lucide.ChevronLeft, backLabel, ::goBack, iconSize = 16)
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                                    Text(shownPage.title, fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.semantics { heading() })
                                    if (showLogs) Note("最近 120 行 · 已脱敏并保存在本机")
                                }
                            }
                            when {
                                showLogs -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Action("返回", onClick = { logs = false })
                                        Action("刷新日志", onClick = { logText = diagnostics() })
                                    }
                                    val info = engineInfo()
                                    Panel {
                                        Info("DSHX", info.optString("version", "未知版本"))
                                        Divider()
                                        Info("dsh", bundle.dsh)
                                        Divider()
                                        Info("网页组件", if (webReady) "可用 · ${webVersion?.substringBefore('.')}" else "需升级至 126 或更新版本")
                                        Divider()
                                        Info("运行环境", "${bundle.abi} · ${bundle.unpackedSize / 1024 / 1024} MiB")
                                        Divider()
                                        Info("日志目录", info.optString("logPath", "暂无"))
                                    }
                                    Panel {
                                        SelectionContainer { Text(logText.ifBlank { "暂无日志" }, fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 18.sp) }
                                    }
                                }
                                shownPage == AppPage.Home -> Workspace(
                                    state, current, webReady, engineStatus().optJSONObject("operation"),
                                    onWorkspace, onStart, stop = { if (running) confirmStop = true else onStop() },
                                    open = { onOpenSession(it); selectTab(1) },
                                    chat = { selectTab(1) }, voice = { selectTab(3) },
                                    shortcut = { tool ->
                                        when (tool) {
                                            Shortcut.Knowledge -> openLibrary()
                                            Shortcut.Files -> openLibrary("files")
                                            Shortcut.Memory -> openLibrary("memory")
                                            Shortcut.Apps -> openSettings(AppPage.Apps)
                                            Shortcut.Phone -> openSettings(AppPage.Permissions)
                                            Shortcut.Tasks -> openSettings(AppPage.Tasks)
                                            Shortcut.Logs -> openLogs()
                                        }
                                    },
                                    settings = { selectTab(2) },
                                )
                                shownPage == AppPage.Chat -> Panel {
                                    Text(if (!running) "先启动工作区" else if (!webReady) "需要更新网页组件" else "聊天暂时不可用", fontSize = 18.sp, fontWeight = FontWeight.Medium)
                                    Spacer(Modifier.height(12.dp))
                                    Note(if (!running) "在工作台启动 dsh 后，即可聊天和配置模型。" else if (!webReady) "请将 Android System WebView 更新至 126 或更新版本。" else pageError.orEmpty())
                                    Spacer(Modifier.height(20.dp))
                                    if (!running) Action("启动服务", onStart, enabled = !state.busy, primary = true)
                                    else if (webReady) Action("重新加载", onClick = onReload)
                                    Action("返回工作台", onClick = ::goBack)
                                }
                                else -> SettingsContent(
                                    shownPage, state, theme, onTheme, { confirmStop = true }, assistantStore,
                                    voice, voiceState, onVoice, phone, phoneRevision, onPhonePermission,
                                    backupPicking, onBackup, onPage = {
                                        if (it == AppPage.Settings) goBack()
                                        else { backGesture.reset(); settingsPage = it }
                                    },
                                    onLibrary = { openLibrary() },
                                    onHostingSession = { onOpenSession(it); selectTab(1) },
                                    tunnelChat = tunnelChat, tunnelChatState = tunnelChatState,
                                    onApps = onApps, onCreateApp = onCreateApp,
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                          }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DictationDialog(
    state: VoiceControl.State, error: String?, start: (String) -> Unit, insert: (String) -> Unit,
    close: () -> Unit, setup: () -> Unit,
) {
    MemoryDialog("语音输入", close) {
        Note(VoiceModels.recognitionOptions.getValue(state.recognition))
        when {
            state.active -> {
                VoiceStatus(state, true)
                Action("取消收音", close, Modifier.fillMaxWidth(), danger = true)
            }
            state.draft.isNotBlank() -> {
                val draft = rememberTextFieldState(state.draft)
                val text = draft.text.toString().trim()
                AssistantField("识别结果", draft, 8000, false, 6, minLines = 2, bottomSpacing = 0.dp)
                Note(error ?: state.error ?: "确认后填入输入框，不会自动发送。")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action("重新录入", { start(text) }, Modifier.weight(1f), enabled = text.length <= 8000)
                    Action("填入对话", { insert(text) }, Modifier.weight(1f), enabled = text.length in 1..8000, primary = true)
                }
            }
            !state.speechAvailable -> {
                Note("请先准备识别模型或启用系统识别。")
                Action("前往语音页", setup, Modifier.fillMaxWidth(), primary = true)
            }
            else -> {
                Note(state.error ?: "点击开始后说话，停顿后自动识别。")
                Action("开始语音输入", { start("") }, Modifier.fillMaxWidth(), primary = true, icon = Lucide.Mic)
            }
        }
    }
}

@Composable
private fun VoiceChat(
    modifier: Modifier, voice: VoiceControl, state: VoiceControl.State, running: Boolean, busy: Boolean, action: (String) -> Unit,
    onStart: () -> Unit, onSettings: () -> Unit,
) {
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val earlier by remember { derivedStateOf { list.canScrollForward } }
    var follow by remember { mutableStateOf(true) }
    val userScroll = remember(list) { object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && available.y > 0) follow = false
            return Offset.Zero
        }
        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source == NestedScrollSource.UserInput && !list.canScrollForward) follow = true
            return Offset.Zero
        }
    } }
    LaunchedEffect(list) {
        snapshotFlow { !list.isScrollInProgress && !list.canScrollForward }.collect { atBottom ->
            if (atBottom) follow = true
        }
    }
    val phase = state.phase
    val capture = state.active && phase in setOf(VoiceControl.Phase.Listening, VoiceControl.Phase.Recognizing, VoiceControl.Phase.Waiting)
    val answering = state.active && phase == VoiceControl.Phase.Answering
    val last = state.turns.lastOrNull()
    // 末尾锚点保证长回答也能定位到底；程序滚动不改变用户的跟随选择。
    val bottom = state.turns.sumOf { if (it.reply != null || answering && it.id == last?.id) 2 else 1 } +
        (if (capture && state.turns.isNotEmpty()) 1 else 0) + (if (state.error != null) 1 else 0)
    LaunchedEffect(state.turns, state.error, capture, answering, list.isScrollInProgress) {
        if (state.turns.isEmpty()) follow = true
        if (follow && !list.isScrollInProgress) list.scrollToItem(bottom)
    }
    BoxWithConstraints(modifier) {
        val compact = maxHeight < 400.dp
        val gutter = if (maxWidth >= 600.dp) 32.dp else 16.dp
        val colors = MiuixTheme.colorScheme
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 680.dp).fillMaxSize().padding(horizontal = gutter, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("语音对话", fontSize = 22.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f).semantics { heading() })
                VoiceButton("语音设置", Lucide.Settings2, onSettings)
            }
            var choosing by remember { mutableStateOf(false) }
            if (!compact) Row(Modifier.heightIn(min = 48.dp).clickable(enabled = !state.active, role = Role.Button) { choosing = true },
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Lucide.Mic, null, Modifier.size(16.dp), tint = colors.onSurfaceVariantSummary)
                Text(VoiceModels.recognitionOptions.getValue(state.recognition), fontSize = 13.sp, color = colors.onSurfaceVariantSummary)
                if (!state.active) Icon(Lucide.ChevronDown, null, Modifier.size(16.dp), tint = colors.onSurfaceVariantSummary)
            }
            if (choosing && !state.active) MemoryDialog("识别方式", { choosing = false }) {
                var error by remember { mutableStateOf<String?>(null) }
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    VoiceModels.recognitionOptions.forEach { (source, label) ->
                        val summary = when (source) {
                            "mandarin" -> "约 60 MiB，适合普通话"
                            "local" -> "约 229 MiB，支持普通话、粤语、英语、日语和韩语"
                            else -> "使用手机配置的服务，可能需要联网"
                        }
                        VoiceChoice(label, summary, source == state.recognition, true) {
                            runCatching { voice.saveRecognition(source) }
                                .onSuccess { choosing = false }
                                .onFailure { error = it.message ?: "保存失败，请重试。" }
                        }
                    }
                }
                error?.let { Text(it, color = colors.error) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (state.turns.isEmpty() && state.error == null) Column(Modifier.align(Alignment.Center).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(when (phase) {
                        VoiceControl.Phase.Listening -> "我在听，请说话"
                        VoiceControl.Phase.Recognizing -> "正在把语音转成文字"
                        VoiceControl.Phase.Waiting -> "等待你的唤醒词"
                        else -> "聊聊你想了解的事"
                    }, fontSize = 18.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center)
                }
                LazyColumn(Modifier.fillMaxSize().nestedScroll(userScroll), state = list,
                    contentPadding = PaddingValues(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    state.turns.forEach { turn ->
                        item(key = "${turn.id}:user", contentType = "user") {
                            VoiceMessage("你 · 语音转文字", turn.text, true,
                                Modifier.animateItem(fadeInSpec = AppMotion.fade, placementSpec = null, fadeOutSpec = null))
                        }
                        if (turn.reply != null || answering && turn.id == last?.id) {
                            item(key = "${turn.id}:assistant", contentType = "assistant") {
                                if (turn.reply != null) VoiceMessage(
                                    if (turn.interrupted) "助手 · 已打断"
                                    else if (turn.incomplete) "助手 · 部分回答"
                                    else if (turn.id == last?.id && state.active && phase == VoiceControl.Phase.Speaking) "助手 · 正在播报" else "助手",
                                    turn.reply.ifBlank { if (turn.interrupted) "回答已打断" else "正在组织回答…" }, false,
                                    Modifier.animateItem(fadeInSpec = AppMotion.fade, placementSpec = null, fadeOutSpec = null))
                                else VoicePending("助手", "正在组织回答…", false)
                            }
                        }
                    }
                    if (capture && state.turns.isNotEmpty()) item(key = "capture", contentType = "capture") {
                        VoicePending("你 · 语音输入", if (phase == VoiceControl.Phase.Recognizing) "正在识别刚才的话…"
                            else if (phase == VoiceControl.Phase.Waiting) "等待唤醒词…" else "正在听你说…", true)
                    }
                    state.error?.let { message -> item(key = "error", contentType = "error") {
                        Row(Modifier.fillMaxWidth().border(1.dp, colors.outline, RoundedCornerShape(12.dp))
                            .padding(12.dp).semantics { liveRegion = LiveRegionMode.Polite },
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Lucide.CircleAlert, contentDescription = null, modifier = Modifier.size(18.dp), tint = colors.error)
                            Text(message, modifier = Modifier.weight(1f), fontSize = 14.sp, lineHeight = 22.sp, color = colors.error)
                        }
                    } }
                    item(key = "bottom", contentType = "anchor") { Spacer(Modifier.height(1.dp)) }
                }
                if (earlier) Box(Modifier.align(Alignment.BottomCenter).background(colors.surface, RoundedCornerShape(12.dp))) {
                    Action("回到最新", onClick = {
                        follow = true
                        scope.launch { list.animateScrollToItem(bottom) }
                    }, icon = Lucide.ChevronDown)
                }
            }
            Column(Modifier.fillMaxWidth().background(colors.surfaceVariant, RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!compact) Box(Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.Center) {
                    if (state.active && phase in setOf(VoiceControl.Phase.Listening, VoiceControl.Phase.Waiting)) VoiceLevel(voice)
                    else Icon(Lucide.AudioLines, null, Modifier.size(20.dp), tint = colors.primary)
                }
                VoiceStatus(state, running)
                if (!compact) Note(when {
                    state.downloading -> "模型就绪后即可开始"
                    phase == VoiceControl.Phase.Listening -> "说完稍作停顿，会自动识别"
                    phase == VoiceControl.Phase.Recognizing -> "正在识别，文字随后显示"
                    phase == VoiceControl.Phase.Answering || phase == VoiceControl.Phase.Speaking ->
                        if (state.autoInterrupt) "可直接说话，或点按打断" else if (state.canInterrupt) "点按打断后可继续说话" else "请稍候"
                    phase == VoiceControl.Phase.Waiting -> "说出唤醒词后开始对话"
                    phase == VoiceControl.Phase.Stopping -> "正在结束本次语音"
                    state.active -> "准备好后即可说话"
                    !running -> "启动工作区后即可使用语音"
                    !state.speechAvailable -> "可在语音设置中切换识别方式"
                    state.error != null -> "可重新开始，已显示的对话会保留"
                    else -> "点按开始后才会使用麦克风"
                })
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    when {
                        state.active -> {
                            if (state.canInterrupt) Action("打断回答", { action("interrupt") }, Modifier.weight(1f),
                                primary = true, icon = Lucide.Mic)
                            Action(if (state.downloading) "取消下载" else "结束语音", { action("stop") }, Modifier.weight(1f),
                                enabled = phase != VoiceControl.Phase.Stopping, danger = true, icon = Lucide.PhoneOff)
                        }
                        !running -> Action(if (busy) "正在启动…" else "启动服务", onStart, Modifier.weight(1f),
                            enabled = !busy, primary = true, icon = Lucide.Play)
                        !state.speechAvailable && state.speechModel != null ->
                            Action("下载识别模型", { action("download-speech") }, Modifier.weight(1f), primary = true, icon = Lucide.Download)
                        !state.speechAvailable -> Action("系统语音设置", { action("speech-settings") },
                            Modifier.weight(1f), primary = true, icon = Lucide.Settings2)
                        else -> Action(if (state.turns.isEmpty()) "开始语音" else "继续语音", { action("talk") },
                            Modifier.weight(1f), primary = true, icon = Lucide.Mic)
                    }
                }
            }
        }
    }
}

@Composable
private fun VoiceMessage(label: String, text: String, user: Boolean, modifier: Modifier = Modifier) {
    val colors = MiuixTheme.colorScheme
    Column(modifier.fillMaxWidth(), horizontalAlignment = if (user) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontSize = 12.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium,
            color = colors.onSurfaceVariantSummary)
        SelectionContainer(if (user) Modifier.widthIn(max = 520.dp).padding(start = 32.dp)
            .background(colors.surfaceContainerHigh, RoundedCornerShape(12.dp)).padding(horizontal = 16.dp, vertical = 12.dp)
            else Modifier.fillMaxWidth()) {
            Text(text, fontSize = 16.sp, lineHeight = 26.sp, color = colors.onSurface)
        }
    }
}

@Composable
private fun VoicePending(label: String, text: String, user: Boolean) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (user) Alignment.End else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, fontSize = 12.sp, lineHeight = 18.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        Text(text, fontSize = 14.sp, lineHeight = 22.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
private fun VoiceStatus(state: VoiceControl.State, running: Boolean) {
    val colors = MiuixTheme.colorScheme
    val tint by animateColorAsState(if (state.error != null) colors.error else if (state.active) colors.primary else colors.onSurfaceVariantSummary,
        animationSpec = AppMotion.color, label = "voice status")
    val icon = when {
        state.error != null -> Lucide.CircleAlert
        state.downloading -> Lucide.Download
        else -> when (state.phase) {
            VoiceControl.Phase.Listening, VoiceControl.Phase.Waiting -> Lucide.Mic
            VoiceControl.Phase.Recognizing -> Lucide.FileText
            VoiceControl.Phase.Answering -> Lucide.Ellipsis
            VoiceControl.Phase.Speaking -> Lucide.Volume2
            VoiceControl.Phase.Stopping -> Lucide.Square
            else -> if (state.active) Lucide.Phone else null
        }
    }
    Row(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        icon?.let { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp), tint = tint) }
        Text(when {
            state.active || state.error != null -> state.status
            !running -> "工作区未启动"
            !state.speechAvailable -> "识别服务未就绪"
            state.turns.isNotEmpty() -> "语音已结束"
            else -> "准备就绪"
        }, fontSize = 18.sp, lineHeight = 24.sp,
            fontWeight = FontWeight.Medium, color = colors.onSurface)
    }
}

@Composable
private fun VoiceLevel(voice: VoiceControl) {
    val level = voice.level.collectAsState()
    val display = animateFloatAsState(level.value, AppMotion.fade, label = "microphone level")
    val colors = MiuixTheme.colorScheme
    val motion = rememberCoroutineScope().coroutineContext[androidx.compose.ui.MotionDurationScale]
    // 音量只在绘制时读取，避免消息列表随输入频繁重组；关闭动画时保留静态录音标识。
    Canvas(Modifier.fillMaxWidth().height(20.dp).semantics { contentDescription = "麦克风已开启" }) {
        val value = if (motion?.scaleFactor == 0f) 0f else display.value
        val count = 32
        val step = size.width / count
        for (index in 0 until count) {
            val height = 2.dp.toPx() + value * (size.height - 2.dp.toPx()) * (0.35f + 0.65f * (1f - kotlin.math.abs(index - 15.5f) / 16f))
            drawLine(if (value > 0.01f) colors.primary else colors.outline,
                Offset(step * (index + 0.5f), (size.height - height) / 2),
                Offset(step * (index + 0.5f), (size.height + height) / 2), 3.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
internal fun VoiceButton(label: String, icon: ImageVector, onClick: () -> Unit, size: Int = 48, primary: Boolean = false, danger: Boolean = false,
    iconSize: Int = if (size > 48) 26 else 20) {
    val colors = MiuixTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val tint = if (danger) colors.error else if (primary) colors.primary else colors.onSurface
    val outline by animateColorAsState(if (focused) colors.primary else Color.Transparent,
        animationSpec = AppMotion.color, label = "voice button focus")
    Button(onClick = onClick, modifier = Modifier.size(size.dp).semantics { role = Role.Button }
        .onFocusChanged { focused = it.isFocused }
        .border(2.dp, outline, RoundedCornerShape((size / 2).dp)),
        minHeight = size.dp, cornerRadius = (size / 2).dp, insideMargin = PaddingValues(0.dp),
        indication = remember(tint) { MiuixIndication(tint) },
        colors = ButtonDefaults.buttonColors(color = colors.secondary)) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(iconSize.dp),
            tint = tint)
    }
}

@Composable
internal fun SettingsRow(title: String, summary: String, control: @Composable () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(16.dp)) {
        val stacked = maxWidth < 280.dp || LocalDensity.current.fontScale >= 1.3f
        val label: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                Note(summary)
            }
        }
        if (stacked) Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            label()
            control()
        } else Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { label() }
            control()
        }
    }
}

@Composable
internal fun SettingsSwitch(title: String, summary: String, checked: Boolean, enabled: Boolean = true, stateText: String? = null, onChange: (Boolean) -> Unit) {
    SettingsRow(title, summary) {
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled,
            modifier = Modifier.heightIn(min = 48.dp).semantics {
                contentDescription = title
                stateDescription = stateText ?: if (checked) "已开启" else "已关闭"
            })
    }
}

@Composable
internal fun MemorySettings(search: TextFieldState, store: MemoryStore, running: Boolean, visible: Boolean, call: (String, org.json.JSONObject) -> org.json.JSONObject) {
    var saved by remember { mutableStateOf<MemoryStore.Settings?>(null) }
    var status by remember { mutableStateOf<MemoryStore.Status?>(null) }
    var rows by remember { mutableStateOf<List<MemoryStore.Entry>?>(null) }
    var listRevision by remember { mutableStateOf<Long?>(null) }
    var options by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var current by remember { mutableStateOf<MemoryStore.Entry?>(null) }
    var editRevision by remember { mutableStateOf(0L) }
    var type by remember { mutableStateOf("fact") }
    var workspaceScope by remember { mutableStateOf(false) }
    val workspace = rememberTextFieldState()
    val topic = rememberTextFieldState()
    val summary = rememberTextFieldState()
    val content = rememberTextFieldState()
    val expiry = rememberTextFieldState()
    var filter by rememberSaveable { mutableStateOf("all") }
    var confirmation by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var task by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    val scope = rememberCoroutineScope()

    fun accept(value: org.json.JSONObject) {
        val next = MemoryStore.status(value)
        status = next
        saved = next.settings
    }
    suspend fun refresh() {
        // 读取失败时先撤销旧的可写状态，不能拿旧修订号继续操作。
        status = null
        saved = null
        rows = null
        listRevision = null
        if (running) {
            accept(runInterruptible(Dispatchers.IO) { call("status", org.json.JSONObject()) })
            val (entries, revision) = MemoryStore.entries(runInterruptible(Dispatchers.IO) { call("list", org.json.JSONObject()) })
            rows = entries
            listRevision = revision
        } else saved = runInterruptible(Dispatchers.IO) { store.readSettings() }
    }
    fun request(action: String? = null, data: org.json.JSONObject = org.json.JSONObject(), done: (() -> Unit)? = null) {
        if (loading) return
        loading = true
        failure = null
        message = null
        task = scope.launch {
            var confirmed = false
            try {
                if (action != null) {
                    val result = runInterruptible(Dispatchers.IO) { call(action, data) }
                    accept(result)
                    if (action == "save") MemoryStore.read(result)
                    confirmed = true
                    message = when (action) {
                        "settings" -> "设置已保存。"
                        "save" -> "记忆已保存。"
                        "remove" -> "记忆已删除。"
                        "clear" -> "记忆、候选和待整理任务已清空。"
                        else -> "已提交继续整理请求，请查看任务状态。"
                    }
                    done?.invoke()
                }
                refresh()
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                status = null
                saved = null
                rows = null
                listRevision = null
                failure = error.message?.take(220)?.takeIf(String::isNotBlank) ?: "长期记忆请求失败，请重新读取。"
                if (action != null && !confirmed) message = "尚未确认实际结果，请重新读取；编辑内容仍保留。"
            } finally {
                loading = false
            }
        }
    }
    fun cancel() {
        task?.cancel()
        status = null
        saved = null
        rows = null
        listRevision = null
        message = "已取消等待。操作可能已经保存，请重新读取确认实际结果。"
    }
    fun fill(entry: MemoryStore.Entry?, revision: Long) {
        current = entry
        editRevision = revision
        type = entry?.type ?: "fact"
        workspaceScope = entry?.scope?.getString("kind") == "workspace"
        workspace.setTextAndPlaceCursorAtEnd(entry?.scope?.optString("workspace").orEmpty())
        topic.setTextAndPlaceCursorAtEnd(entry?.key.orEmpty())
        summary.setTextAndPlaceCursorAtEnd(entry?.summary.orEmpty())
        content.setTextAndPlaceCursorAtEnd(entry?.content.orEmpty())
        expiry.setTextAndPlaceCursorAtEnd(entry?.expiresAt?.let(::memoryTime).orEmpty())
        editing = true
        failure = null
        message = null
    }
    fun read(entry: MemoryStore.Entry) {
        if (loading) return
        loading = true
        failure = null
        task = scope.launch {
            try {
                val (value, revision) = MemoryStore.read(runInterruptible(Dispatchers.IO) {
                    call("read", org.json.JSONObject().put("id", entry.id))
                })
                fill(value, revision)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                failure = error.message?.take(220) ?: "读取记忆详情失败，请重试。"
            } finally { loading = false }
        }
    }
    fun change(settings: MemoryStore.Settings) {
        val revision = status?.revision ?: return
        request("settings", settings.json().put("revision", revision))
    }
    fun save() {
        try {
            val memoryScope = org.json.JSONObject().put("kind", if (workspaceScope) "workspace" else "user")
            if (workspaceScope) memoryScope.put("workspace", workspace.text.toString().trim())
            val time = expiry.text.toString().trim()
            val expiresAt = if (time.isBlank()) null else if (time == current?.expiresAt?.let(::memoryTime)) current?.expiresAt
                else try {
                    java.time.LocalDateTime.parse(time, java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
                        .withResolverStyle(java.time.format.ResolverStyle.STRICT)).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
                } catch (_: Exception) { throw IllegalArgumentException("失效时间请填写为年-月-日 时:分，例如 2026-12-31 18:00。") }
            val data = MemoryStore.save(editRevision, current?.id, type, memoryScope, topic.text.toString(),
                summary.text.toString(), content.text.toString(), expiresAt)
            request("save", data) { editing = false }
        } catch (error: Exception) { failure = error.message ?: "请检查记忆内容。" }
    }

    LaunchedEffect(running) {
        task?.cancelAndJoin()
        loading = false
        confirmation = null
        if (!running) editing = false
        request()
    }
    val available = running && status?.ready == true && !loading
    val statusText = when {
        loading -> "正在处理长期记忆…"
        saved == null -> "长期记忆状态未知，请重新读取。"
        !running -> "显示本机已保存设置；启动 dsh 后可管理记忆。"
        status?.ready != true -> "本地记忆尚未就绪。"
        status?.active == true -> "已启用 · ${status!!.count} 条记忆 · ${status!!.pending} 条待确认"
        saved?.enabled == true -> "已保存启用设置，当前尚未生效；已有记忆仍可管理。"
        saved?.autoSave == true -> "对话读取已关闭，自动整理已开启。"
        else -> "对话读取与自动整理已关闭，已有记忆仍可管理。"
    }
    val feedback: @Composable () -> Unit = {
        Note(statusText)
        status?.message?.let { Note(it) }
        message?.let { Note(it) }
        failure?.let { Text(it, fontSize = 13.sp, lineHeight = 20.sp, color = MiuixTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        if (loading) Action("取消等待", onClick = ::cancel)
        else if (failure != null || saved == null) Action("重新读取", onClick = { request() })
    }
    if (options && visible) MemoryDialog("记忆设置", { options = false }) {
        Panel(padding = 0) {
            SettingsSwitch("长期记忆", "开启后，对话与实验体可读取相关记忆；此开关不影响自动整理保存。",
                saved?.enabled ?: false, available, if (saved == null) "状态未知" else null) { enabled ->
                saved?.let { change(it.copy(enabled = enabled)) }
            }
            Divider()
            SettingsSwitch("自动整理", "自动保存对话中的长期信息与实验体经验，无需逐条确认。使用云端模型时，相关片段会发送至该模型。",
                saved?.autoSave ?: false, available,
                if (saved == null) "状态未知" else null) { enabled ->
                saved?.let { change(it.copy(autoSave = enabled)) }
            }
            Divider()
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                feedback()
                if (saved?.autoSave == true && status?.autoReady == false) Note("自动整理模型尚未就绪；本地记忆管理仍可使用。")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Action("刷新状态", onClick = { request() }, enabled = !loading)
                    Action("清空记忆", onClick = { confirmation = "clear" }, enabled = available && listRevision != null, danger = true)
                }
                Note("记忆保存在本机，不含独立记忆备份或跨设备同步；会话备份仅包含会话与附件。卸载应用或清除应用数据会删除本地记忆。")
            }
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LibraryBar("长期记忆", status?.let { "${it.count} 条记忆 · ${it.pending} 条待确认" }) {
            Action("新增", onClick = { listRevision?.let { fill(null, it) } }, enabled = available && listRevision != null, primary = true, icon = Lucide.Plus)
            LibraryIcon(Lucide.Settings2, "记忆设置", { options = true })
        }
        LibrarySearch(search, "搜索记忆")
        LibraryFilters(listOf("all" to "全部记忆", "pending" to "待确认"), filter) { filter = it }
        val query = search.text.toString().trim()
        val filtered = rows?.filter { (filter != "pending" || it.state == "pending") && (query.isEmpty() || it.summary.contains(query, true) || it.content.contains(query, true) ||
            it.key.contains(query, true) || it.scopeText.contains(query, true)) }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "filter") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (loading || failure != null || message != null || status?.ready == false) feedback()
                    else if (saved?.enabled == false) Note("未用于对话，可在记忆设置中开启。")
                }
            }
            if (filtered != null && filtered.isEmpty()) item {
                LibraryEmpty(Lucide.BookOpen, if (filter == "pending") "没有待确认记忆" else if (query.isNotBlank()) "没有匹配的记忆" else "记住对你有用的事",
                    if (filter == "pending") "新的记忆候选会出现在这里。" else if (query.isNotBlank()) "换个关键词试试。" else "保存偏好、事实与经验，让后续对话更了解你。")
            }
            items(filtered?.size ?: 0, key = { filtered!![it].id }) { index ->
                val entry = filtered!![index]
                LibraryRow(Lucide.BookOpen, entry.summary, "${entry.typeText} · ${entry.scopeText}",
                    when {
                        entry.state == "pending" -> "待确认 · 确认后用于对话"
                        entry.expiresAt?.let { it <= System.currentTimeMillis() } == true -> "已过期"
                        entry.locked -> "已确认"
                        else -> null
                    }, available) { read(entry) }
                Divider()
            }
            status?.jobs?.forEach { job ->
                item(key = "job:${job.optString("id")}") {
                    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val state = job.getString("state")
                        Text(when (state) { "running" -> "整理中"; "failed" -> "整理失败"; else -> "待继续整理" }, fontSize = 14.sp)
                        job.optString("message").takeIf(String::isNotBlank)?.let { Note(it) }
                        if (!job.optBoolean("modelReady", false)) Note("来源模型当前未配置，请先恢复原模型配置。")
                        if (job.getInt("attempts") >= 2) Note("本次任务已重试，请检查模型配置后重新开启自动整理。")
                        Action("继续整理", onClick = { request("retry", org.json.JSONObject().put("id", job.getString("id"))) },
                            enabled = available && saved?.autoSave == true && status?.autoReady == true &&
                                job.optBoolean("modelReady", false) && state != "running" && job.getInt("attempts") < 2 && job.optString("id").isNotBlank())
                    }
                    Divider()
                }
            }
        }
    }
    if (editing && visible) MemoryDialog(if (current == null) "新增记忆" else if (current?.state == "pending") "确认记忆候选" else "编辑记忆", {
        if (loading) cancel()
        editing = false
    }) {
        if (current?.state == "pending") Note("这是待确认候选。核对或修改正文后保存，才会用于后续对话；删除可拒绝此候选。")
        MemoryChoice("类型", listOf("preference" to "偏好", "fact" to "事实", "experience" to "经验"), type, !loading) { type = it }
        MemoryChoice("适用范围", listOf("user" to "用户通用", "workspace" to "指定工作区"), if (workspaceScope) "workspace" else "user", !loading) { workspaceScope = it == "workspace" }
        if (workspaceScope) AssistantField("工作区", workspace, 2048, loading, 2, "填写实际工作区路径", codePoints = true)
        AssistantField("主题键", topic, 160, loading, 1, "同一范围内用于识别主题，例如 reply-language", codePoints = true)
        AssistantField("摘要", summary, 160, loading, 3, codePoints = true)
        AssistantField("正文", content, 2000, loading, 8, codePoints = true)
        AssistantField("失效时间（可选）", expiry, 16, loading, 1, "年-月-日 时:分，留空表示长期有效")
        current?.let { entry ->
            Note("来源：${if (entry.source.getString("kind") == "manual") "手动保存" else if (entry.source.optString("origin") == "specimen") "实验体自动整理" else "自动整理"}；${if (entry.locked) "已锁定，自动整理不会覆盖" else "未锁定"}")
            entry.source.optString("session").takeIf(String::isNotBlank)?.let { Note("来源会话：$it") }
            if (entry.source.has("events")) Note("来源事件：${entry.source.opt("events")}")
            Note("创建：${memoryTime(entry.createdAt)}；更新：${memoryTime(entry.updatedAt)}")
        }
        Note("手动保存后视为已确认，并锁定以防止自动整理覆盖。")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Action(if (current?.state == "pending") "确认并保存" else "保存", onClick = ::save, enabled = available, primary = true)
            if (current != null) {
                Action("删除", onClick = { confirmation = "remove" }, enabled = available, danger = true)
                Action("重新加载详情", onClick = { read(current!!) }, enabled = !loading && running)
            }
            Action("刷新状态", onClick = { request() }, enabled = !loading)
        }
        feedback()
    }
    confirmation?.takeIf { visible }?.let { action ->
        MemoryDialog(if (action == "remove") "删除这条记忆" else "清空全部记忆", { confirmation = null }) {
            Note(when (action) {
                "remove" -> "删除后不再用于后续对话，并阻止从原来源重新提取。此操作无法撤销。"
                else -> "将删除全部记忆、待确认候选和旧整理任务。开关保持原值。此操作无法撤销，会话备份不能恢复记忆。"
            })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("取消", onClick = { confirmation = null })
                Action("确认${if (action == "remove") "删除" else "清空"}", onClick = {
                    confirmation = null
                    when (action) {
                        "remove" -> current?.let { request("remove", org.json.JSONObject().put("revision", editRevision).put("id", it.id)) { editing = false } }
                        else -> listRevision?.let { request("clear", org.json.JSONObject().put("revision", it)) }
                    }
                }, enabled = available, danger = true)
            }
        }
    }
}

private fun memoryTime(value: Long): String = java.time.Instant.ofEpochMilli(value).atZone(java.time.ZoneId.systemDefault())
    .format(java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm"))

@Composable
internal fun MemoryChoice(title: String, options: List<Pair<String, String>>, selected: String, enabled: Boolean, change: (String) -> Unit) {
    Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            Box(Modifier.clip(RoundedCornerShape(8.dp)).selectionBackground(value == selected)
                .border(1.dp, MiuixTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                .selectable(selected == value, enabled = enabled, role = Role.RadioButton, onClick = { change(value) })
                .heightIn(min = 48.dp).padding(12.dp), contentAlignment = Alignment.Center) {
                Text(label, fontSize = 14.sp, color = if (enabled) MiuixTheme.colorScheme.onSurface else MiuixTheme.colorScheme.onSurfaceVariantSummary)
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
internal fun MemoryDialog(title: String, close: () -> Unit, scroll: Boolean = true,
    footer: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = close,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        val window = (LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        SideEffect { window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE) }
        BoxWithConstraints(Modifier.fillMaxWidth().imePadding().padding(16.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 680.dp).fillMaxWidth()
                .then(if (scroll) Modifier.heightIn(max = maxHeight) else Modifier.height(maxHeight * 0.85f))
                .clip(RoundedCornerShape(10.dp)).background(MiuixTheme.colorScheme.surfaceVariant)
                .border(1.dp, MiuixTheme.colorScheme.outline, RoundedCornerShape(10.dp)).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f).semantics { heading() })
                    LibraryIcon(Lucide.X, "关闭", close)
                }
                if (scroll) Column(Modifier.weight(1f, fill = false).verticalScroll(remember { ScrollState(0) }),
                    verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
                else content()
                footer?.invoke(this)
            }
        }
    }
}

@Composable
internal fun AssistantField(
    label: String, state: TextFieldState, limit: Int, disabled: Boolean, lines: Int, hint: String = "",
    secret: Boolean = false, codePoints: Boolean = false, issue: String? = null, minLines: Int = 1,
    bottomSpacing: Dp = 16.dp,
) {
    var focused by remember { mutableStateOf(false) }
    val value = state.text.toString().trim()
    val size = if (codePoints) value.codePointCount(0, value.length) else value.length
    val invalid = size > limit || issue != null
    val colors = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    val border by animateColorAsState(
        if (invalid) colors.error else if (focused) colors.primary else colors.outline,
        animationSpec = AppMotion.color, label = "field focus")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 20.dp), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            if (focused || invalid) Text("$size / $limit", fontSize = 12.sp, color = if (invalid) colors.error else colors.onSurfaceVariantSummary)
        }
        val style = TextStyle(fontSize = 14.sp, lineHeight = 21.sp, color = if (disabled) colors.onSurfaceVariantSummary else colors.onSurface)
        val fieldModifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = label; if (invalid) error(issue ?: "$label 超出长度限制") }
                .clip(shape).background(if (disabled) colors.secondary else colors.surfaceContainerHigh)
                .border(if (focused || invalid) 2.dp else 1.dp, border, shape)
                .padding(12.dp)
        val decorator = androidx.compose.foundation.text.input.TextFieldDecorator { inner ->
            Box(contentAlignment = if (minLines > 1) Alignment.TopStart else Alignment.CenterStart) {
                if (state.text.isEmpty() && hint.isNotEmpty()) Text(hint, fontSize = 14.sp, lineHeight = 21.sp, color = colors.onSurfaceVariantSummary)
                inner()
            }
        }
        if (secret) BasicSecureTextField(state = state, enabled = !disabled, textStyle = style,
            cursorBrush = SolidColor(colors.primary), modifier = fieldModifier, decorator = decorator)
        else BasicTextField(state = state, enabled = !disabled, textStyle = style,
            cursorBrush = SolidColor(colors.primary), modifier = fieldModifier, decorator = decorator,
            lineLimits = if (lines == 1) TextFieldLineLimits.SingleLine else TextFieldLineLimits.MultiLine(minHeightInLines = minLines, maxHeightInLines = lines))
        if (invalid) Text(issue ?: "超出长度限制，请缩短后保存。", fontSize = 12.sp, color = colors.error)
    }
    if (bottomSpacing > 0.dp) Spacer(Modifier.height(bottomSpacing))
}

@Composable
internal fun Panel(padding: Int = 16, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(MiuixTheme.colorScheme.surfaceVariant)
        .border(1.dp, MiuixTheme.colorScheme.outline, RoundedCornerShape(15.dp)).padding(padding.dp), content = content)
}

@Composable
internal fun Action(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    primary: Boolean = false, icon: ImageVector? = null, danger: Boolean = false,
) {
    val colors = MiuixTheme.colorScheme
    var focused by remember { mutableStateOf(false) }
    val palette = if (primary) ButtonDefaults.buttonColorsPrimary() else ButtonDefaults.buttonColors(
        color = if (danger) colors.error.copy(alpha = 0.08f) else colors.surfaceContainerHigh,
        disabledColor = colors.secondary,
        contentColor = if (danger) colors.error else colors.onSurface,
        disabledContentColor = colors.onSurfaceVariantSummary)
    val background by animateColorAsState(if (enabled) palette.color else palette.disabledColor,
        animationSpec = AppMotion.color, label = "button background")
    val foreground by animateColorAsState(if (enabled) palette.contentColor else palette.disabledContentColor,
        animationSpec = AppMotion.color, label = "button content")
    val outline by animateColorAsState(
        if (focused && enabled) colors.primary else if (primary) Color.Transparent else colors.outline,
        animationSpec = AppMotion.color, label = "button focus")
    Button(onClick = onClick, modifier = modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        .semantics { role = Role.Button }.onFocusChanged { focused = it.isFocused }
        .border(if (focused && enabled) 2.dp else 1.dp, outline, RoundedCornerShape(12.dp)),
        enabled = enabled, minWidth = 48.dp, minHeight = 48.dp, cornerRadius = 12.dp,
        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        indication = remember(foreground) { MiuixIndication(foreground) },
        colors = palette.copy(color = background, disabledColor = background,
            contentColor = foreground, disabledContentColor = foreground)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null && LocalDensity.current.fontScale < 1.5f) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp), tint = foreground)
            }
            Text(text, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium,
                color = foreground, textAlign = TextAlign.Center)
        }
    }
}

@Composable
internal fun LinkRow(title: String, summary: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Note(summary)
        }
        Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(16.dp), tint = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}

@Composable
internal fun Note(text: String) = Text(text, fontSize = 12.sp, lineHeight = 18.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)

@Composable
internal fun Section(text: String) = Text(text, modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)

@Composable
internal fun Divider() = Spacer(Modifier.fillMaxWidth().height(1.dp).background(MiuixTheme.colorScheme.dividerLine))

@Composable
private fun Info(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, fontSize = 13.sp, modifier = Modifier.weight(1f), color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
        Text(value, fontSize = 13.sp, modifier = Modifier.weight(1.6f))
    }
}

/** 延续现有记忆弹层和主题，原生仅保留编辑草稿与已经校验的状态。 */
@Composable
internal fun KnowledgeSettings(query: TextFieldState, store: KnowledgeStore, running: Boolean, visible: Boolean, transfer: KnowledgeStore.Transfer, picking: Boolean,
                              call: (String, org.json.JSONObject) -> org.json.JSONObject,
                              file: (String, org.json.JSONObject) -> Unit) {
    var status by remember { mutableStateOf<KnowledgeStore.Status?>(null) }
    var catalog by remember { mutableStateOf<KnowledgeStore.Catalog?>(null) }
    var page by remember { mutableStateOf("list") }
    var selected by rememberSaveable { mutableStateOf("") }
    var current by remember { mutableStateOf<KnowledgeStore.Source?>(null) }
    var original by remember { mutableStateOf("") }
    var nextOffset by remember { mutableStateOf<Long?>(null) }
    val savedDraft = remember(store) { store.draft }
    var hasDraft by remember { mutableStateOf(savedDraft != null) }
    var draftSource by remember { mutableStateOf(savedDraft?.source) }
    var draftOriginal by remember { mutableStateOf(savedDraft?.original.orEmpty()) }
    var draftCollection by remember { mutableStateOf(savedDraft?.collectionId.orEmpty()) }
    var draftOperation by remember { mutableStateOf(savedDraft?.operationId) }
    var reference by remember { mutableStateOf<KnowledgeStore.RefPage?>(null) }
    var foundJob by remember { mutableStateOf<KnowledgeStore.Job?>(null) }
    val taskQuery = rememberTextFieldState()
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }
    var pendingAction by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingData by rememberSaveable { mutableStateOf<String?>(null) }
    var searchResults by remember { mutableStateOf<List<org.json.JSONObject>?>(null) }
    var searchMode by remember { mutableStateOf("") }
    var task by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var foreground by remember { mutableStateOf(true) }
    var confirmation by remember { mutableStateOf<String?>(null) }
    var rebuildKind by rememberSaveable { mutableStateOf("keyword") }
    val title = rememberTextFieldState(savedDraft?.title.orEmpty())
    val note = rememberTextFieldState(savedDraft?.note.orEmpty())
    val body = rememberTextFieldState(savedDraft?.text.orEmpty())
    val savedCollection = remember(store) { store.collectionDraft }
    val collectionTitle = rememberTextFieldState(savedCollection?.optString("title").orEmpty())
    var collectionEditing by remember { mutableStateOf(savedCollection?.optJSONObject("editing")?.let { KnowledgeStore.collection(it) }) }
    var parentId by remember { mutableStateOf(savedCollection?.optString("parentId").orEmpty()) }
    var collectionWorkspace by remember { mutableStateOf(savedCollection?.optBoolean("workspace") ?: false) }
    val scope = rememberCoroutineScope()
    fun draft() = KnowledgeStore.Draft(draftSource, draftOriginal, title.text.toString(), note.text.toString(),
        body.text.toString(), draftCollection, draftOperation)
    val retainDraft = rememberUpdatedState {
        store.draft = if (hasDraft) draft() else null
        store.collectionDraft = org.json.JSONObject().put("title", collectionTitle.text.toString()).put("parentId", parentId)
            .put("workspace", collectionWorkspace).apply { collectionEditing?.let { value ->
                put("editing", org.json.JSONObject().put("id", value.id).put("parentId", value.parentId ?: org.json.JSONObject.NULL)
                    .put("title", value.title).put("scope", value.scope).put("revision", value.revision))
            } }
    }
    DisposableEffect(store) { onDispose { retainDraft.value.invoke() } }
    val lifecycle = (LocalView.current.context as? androidx.lifecycle.LifecycleOwner)?.lifecycle
    DisposableEffect(lifecycle) {
        foreground = lifecycle?.currentState?.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED) != false
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START) foreground = true
            if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) { retainDraft.value.invoke(); foreground = false; task?.cancel() }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer); task?.cancel() }
    }

    suspend fun refresh(filter: org.json.JSONObject = org.json.JSONObject()) {
        val request = org.json.JSONObject(filter.toString()).apply {
            if (!has("operationId")) draftOperation?.let { put("operationId", it) }
        }
        val next = KnowledgeStore.status(runInterruptible(Dispatchers.IO) { call("status", request) })
        status = next
        draftOperation?.let { operationId ->
            val job = next.jobs.firstOrNull { it.operationId == operationId }
                ?: next.raw.optJSONObject("job")?.let { KnowledgeStore.job(it) }?.takeIf { it.operationId == operationId }
            val operation = next.raw.optJSONObject("operation")?.takeIf { it.optString("operationId") == operationId }
            if (job?.effect == "published" || operation?.optString("effect") == "published") {
                hasDraft = false; draftOperation = null; store.draft = null
            } else if (job?.state in setOf("failed", "waitingRetry", "cancelled")) {
                draftOperation = null
                message = "资料尚未发布，编辑草稿已保留。"
            }
        }
        foundJob?.let { previous ->
            foundJob = next.jobs.firstOrNull { it.id == previous.id } ?: if (next.raw.optJSONObject("job")?.optString("id") == previous.id)
                KnowledgeStore.job(next.raw.getJSONObject("job")) else previous
        }
        catalog = runInterruptible(Dispatchers.IO) { KnowledgeStore.loadCatalog(call) }
        if (selected.isNotBlank() && catalog?.collections?.none { it.id == selected } == true) selected = ""
        if (page == "detail") current?.let { previous ->
            val latest = catalog?.sources?.firstOrNull { it.id == previous.id && it.state != "deleted" }
            if (latest == null || latest.version != previous.version || latest.revision != previous.revision) {
                current = null
                original = ""
                nextOffset = null
                page = "list"
                searchResults = null
                message = if (latest == null) "资料已删除，请查看最新目录。" else "资料已更新，请重新打开查看最新原文。"
            }
        }
    }
    suspend fun execute(action: String, data: org.json.JSONObject): org.json.JSONObject = runInterruptible(Dispatchers.IO) {
        // 大正文采用与系统选择器相同的票据流程，不把 UTF-16 长度当成连接字节数。
        val request = org.json.JSONObject(data.toString())
        val text = if (action == "import") request.opt("text") as? String
            else if (action == "update") request.optJSONObject("patch")?.opt("text") as? String else null
        if (text != null && text.toByteArray(Charsets.UTF_8).size > 96 * 1024) {
            val ticket = text.byteInputStream(Charsets.UTF_8).use {
                store.stage(it, request.optString("title", draftSource?.title ?: "资料"), request.optString("format", draftSource?.format ?: "txt"), request)
            }
            call("ticket", ticket.json())
            if (action == "import") request.remove("text") else request.getJSONObject("patch").remove("text")
            request.put("ticket", ticket.id)
            // 受理不确定后保留原始请求及票据，重试不会创建另一份文件操作。
            pendingData = request.toString()
        }
        call(action, request)
    }
    fun request(action: String? = null, data: org.json.JSONObject = org.json.JSONObject(), done: ((org.json.JSONObject) -> Unit)? = null) {
        if (loading || !running) return
        loading = true
        failure = null
        if (action != null && action !in setOf("status", "list", "read", "search")) {
            pendingAction = action
            pendingData = data.toString()
        }
        task = scope.launch {
            try {
                if (action != null && action != "status") {
                    val result = execute(action, data)
                    if (action !in setOf("list", "read", "search")) {
                        val job = KnowledgeStore.accepted(result, action, data)
                        message = job?.let { "已受理，请查看任务；${it.effectText}。" } ?: "操作已确认，请查看最新状态。"
                        pendingAction = null
                        pendingData = null
                    }
                    done?.invoke(result)
                }
                refresh(if (action == "status") data else org.json.JSONObject())
                if (action == "status") status?.raw?.let { done?.invoke(it) }
            } catch (error: kotlinx.coroutines.CancellationException) { throw error }
            catch (error: Exception) {
                if (action != "read") { status = null; catalog = null }
                if (action in setOf("import", "update") && error is KnowledgeStore.Error) {
                    draftOperation = null; pendingAction = null; pendingData = null
                }
                failure = "${if (error is KnowledgeStore.Error) "${error.code}：" else ""}${error.message?.take(260) ?: "知识请求失败，请刷新重试。"}"
                if (pendingAction != null) message = "尚未确认实际结果，草稿已保留；先核实原操作，再决定重试。"
            } finally { loading = false }
        }
    }

    fun read(source: KnowledgeStore.Source, append: Boolean = false) {
        if (!append) {
            current = source; original = ""; nextOffset = null; page = "detail"
            if (source.state != "active") { failure = "原文不可用，可替换正文或删除资料。"; return }
        }
        val offset = if (append) nextOffset ?: return else 0
        request("read", org.json.JSONObject().put("sourceId", source.id).put("offset", offset).put("maxChars", 3000)) { result ->
            val value = KnowledgeStore.page(result)
            require(value.source.id == source.id && value.source.version == source.version && value.source.revision == source.revision) { "资料已变化，请返回目录刷新。" }
            require(value.nextOffset == null || value.nextOffset > offset) { "原文分页位置无效。" }
            current = value.source
            original = if (append) original + value.text else value.text
            nextOffset = value.nextOffset
            page = "detail"
        }
    }
    fun readReference(ref: String, append: Boolean = false) {
        val offset = if (append) reference?.nextOffset ?: return else 0L
        request("read", org.json.JSONObject().put("ref", ref).put("offset", offset).put("maxChars", 3000)) { result ->
            val value = KnowledgeStore.reference(result)
            require(value.ref == ref) { "知识引用响应不匹配。" }
            reference = if (append) value.copy(text = reference!!.text + value.text) else value
            page = "reference"
        }
    }
    fun edit(source: KnowledgeStore.Source?) {
        if (hasDraft) {
            page = "edit"
            message = "已保留原草稿，请先保存或放弃。"
            return
        }
        if (source == null) {
            draftSource = null
            title.setTextAndPlaceCursorAtEnd("")
            note.setTextAndPlaceCursorAtEnd("")
            body.setTextAndPlaceCursorAtEnd("")
            hasDraft = true
            draftOriginal = ""
            draftCollection = selected
            draftOperation = null
            page = "edit"
            return
        }
        if (loading) return
        loading = true
        failure = null
        task = scope.launch {
            try {
                val text = runInterruptible(Dispatchers.IO) {
                    val buffer = StringBuilder()
                    var offset = 0L
                    var bytes = 0L
                    do {
                        val value = KnowledgeStore.page(call("read", org.json.JSONObject().put("sourceId", source.id)
                            .put("offset", offset).put("maxChars", 3000)))
                        require(value.source.id == source.id && value.source.revision == source.revision && value.source.version == source.version) { "资料已变化，请重新打开详情。" }
                        bytes += value.text.toByteArray(Charsets.UTF_8).size
                        require(bytes <= KnowledgeStore.MAX_SOURCE) { "正文超过编辑上限，请替换文件。" }
                        buffer.append(value.text)
                        val next = value.nextOffset
                        require(next == null || next > offset) { "原文分页位置无效。" }
                        offset = next ?: -1
                    } while (offset >= 0)
                    buffer.toString()
                }
                draftSource = source
                title.setTextAndPlaceCursorAtEnd(source.title)
                note.setTextAndPlaceCursorAtEnd(source.note)
                body.setTextAndPlaceCursorAtEnd(text)
                draftOriginal = text
                draftCollection = source.collectionId
                draftOperation = null
                hasDraft = true
                page = "edit"
            } catch (error: kotlinx.coroutines.CancellationException) { throw error }
            catch (error: Exception) { failure = error.message ?: "无法读取完整正文。" }
            finally { loading = false }
        }
    }
    fun save() {
        try {
            val (action, data) = draft().request()
            draftOperation = data.getString("operationId")
            retainDraft.value.invoke()
            request(action, data) { result ->
                page = "list"; searchResults = null
                val job = KnowledgeStore.accepted(result, action, data)
                if (job == null || job.effect == "published") { hasDraft = false; draftOperation = null; store.draft = null }
            }
        } catch (error: Exception) { failure = error.message }
    }
    val available = running && status?.ready == true && !loading && !transfer.busy && !picking
    val collections = catalog?.collections ?: status?.collections.orEmpty()
    val sources = catalog?.sources ?: status?.sources.orEmpty()
    LaunchedEffect(running, foreground) {
        if (running && foreground) request() else { status = null; catalog = null; task?.cancel() }
    }
    LaunchedEffect(foreground, running, visible, transfer.revision) {
        if (foreground && running && visible) {
            if (!loading) request()
            while (true) {
                kotlinx.coroutines.delay(6000)
                if (!loading && (draftOperation != null || status?.jobs?.any { it.active } == true)) request()
            }
        }
    }

    @Composable fun feedback() {
        if (loading) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InfiniteProgressIndicator(Modifier.size(16.dp)); Note("正在读取或提交…")
        }
        failure?.let { Text(it, fontSize = 13.sp, lineHeight = 20.sp, color = MiuixTheme.colorScheme.error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        message?.let { Note(it) }
        if (transfer.message.isNotBlank()) Text(transfer.message, fontSize = 13.sp, lineHeight = 20.sp,
            color = if (transfer.error) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.onSurfaceVariantSummary)
        if (picking) Note("请选择知识文件或保存位置。")
        if (running && !loading && (failure != null || status?.ready != true)) Action("重新读取", onClick = { request() })
        if (loading) Action("停止等待", onClick = { task?.cancel(); message = "已停止等待，请刷新核实实际结果。" })
        if (pendingAction != null && pendingData != null) {
            val pending = org.json.JSONObject(pendingData!!)
            Note("待核实操作：${pending.getString("operationId")}")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("核实原操作", onClick = { request("status", org.json.JSONObject().put("operationId", pending.getString("operationId"))) }, enabled = !loading && running)
                Action("重试原请求", onClick = { request(pendingAction, pending) }, enabled = !loading && running)
            }
            status?.operations?.firstOrNull { it.getString("operationId") == pending.getString("operationId") }?.let { operation ->
                Note("已登记原操作${if (operation.isNull("jobId")) "" else "，任务 ${operation.getString("jobId")}"}；请到任务页查看实际结果。")
            }
        }
    }

    val keyword = query.text.toString().trim()
    LaunchedEffect(keyword) { searchResults = null }
    fun searchDocuments() {
        if (!available || query.text.isBlank()) return
        val collection = selected
        val data = org.json.JSONObject().put("query", keyword).put("limit", 6).put("kind", "document")
        collections.firstOrNull { it.id == selected }?.let { data.put("withinRef", "kb:collection:${it.id}:r${it.revision}") }
        request("search", data) { result ->
            if (keyword != query.text.toString().trim() || selected != collection) return@request
            searchResults = KnowledgeStore.search(result)
            searchMode = if (result.getString("mode") == "hybrid") "关键词与语义检索" else "关键词检索"
            result.optString("degradedReason").takeIf { it.isNotBlank() }?.let { message = it }
        }
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (page == "list") {
            LibraryBar("资料目录", status?.let { "${it.raw.optJSONObject("counts")?.optInt("sources", sources.size) ?: sources.size} 份资料" }) {
                Action("添加", onClick = { page = "add" }, enabled = available, primary = true, icon = Lucide.Plus)
                LibraryIcon(Lucide.Settings2, "资料管理", { page = "manage" }, running && !loading)
            }
            LibrarySearch(query, "筛选标题，点箭头搜索正文", ::searchDocuments)
            if (collections.isNotEmpty()) LibraryFilters(listOf("" to "全部资料") + collections.map { it.id to it.title }, selected) {
                selected = it; searchResults = null
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Action("返回", onClick = { page = "list" }, enabled = !loading)
                Text(when (page) { "add" -> "添加资料"; "manage" -> "资料管理"; "collections" -> "集合管理";
                    "tasks" -> "处理任务"; "settings" -> "检索设置"; "detail" -> "资料详情"; "edit" -> "编辑资料"; else -> "查看原文" },
                    fontSize = 16.sp, fontWeight = FontWeight.Medium)
            }
        }
        BackHandler(visible && page != "list") { page = "list" }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(remember(page) { ScrollState(0) }), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            feedback()
            when (page) {
                "list" -> {
                    if (searchResults != null) Action("返回全部资料", onClick = { searchResults = null; query.setTextAndPlaceCursorAtEnd("") }, enabled = !loading)
                    if (hasDraft) Action("继续编辑草稿", onClick = { page = "edit" }, enabled = !loading)
                    val matches = searchResults
                    if (matches != null) {
                        Note("$searchMode · ${matches.size} 条结果")
                        matches.forEach { match ->
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(match.getString("title"), fontSize = 15.sp, fontWeight = FontWeight.Medium)
                                Note(match.getString("snippet"))
                                Note(if (match.getString("kind") == "memory") "来源：有效记忆" else "来源：本机资料")
                                val source = sources.firstOrNull { it.id == match.optString("sourceId") }
                                if (source != null) {
                                    Action("查看原文", onClick = { read(source) }, enabled = available && source.version == match.getLong("sourceVersion"))
                                    if (source.version != match.getLong("sourceVersion")) Note("资料已更新，请重新搜索。")
                                } else if (match.getString("kind") == "memory") Action("查看记忆原文", onClick = { readReference(match.getString("ref")) }, enabled = available)
                            }
                            Divider()
                        }
                        if (matches.isEmpty()) Note("没有匹配内容，可换一个关键词。")
                    } else {
                        val rows = sources.filter { it.state != "deleted" && (selected.isBlank() || it.collectionId == selected)
                            && it.title.contains(keyword, ignoreCase = true) }
                        if (rows.isEmpty() && keyword.isNotEmpty() && available) Note("未找到匹配标题，点搜索箭头可检索正文。")
                        else if (rows.isEmpty() && running && !loading && failure == null) LibraryEmpty(Lucide.BookOpen,
                            if (selected.isBlank()) "建立你的资料库" else "这个集合还没有资料",
                            "把常用文档放在这里，随时搜索和用于对话。") {
                            if (collections.isEmpty()) Action("创建第一个集合", onClick = { page = "collections" }, enabled = available, icon = Lucide.Plus)
                            else Action("导入资料", onClick = { page = "add" }, enabled = available, icon = Lucide.Upload)
                        }
                        rows.forEach { source ->
                            LibraryRow(Lucide.FileText, source.title,
                                "${collections.firstOrNull { it.id == source.collectionId }?.title ?: "未分类"} · ${source.format.uppercase()} · ${fileSize(source.bytes)}",
                                if (source.state == "unavailable") "原文不可用，可替换或删除" else null, available) { read(source) }
                            Divider()
                        }
                    }
                }
                "add" -> {
                    Note("选择集合后导入文件或粘贴文本。支持 Markdown 和 TXT，单份最多 2 MiB。")
                    MemoryChoice("目标集合", collections.map { it.id to it.title }, selected, available) { selected = it }
                    if (collections.isEmpty()) {
                        Note("先创建一个集合，用来归类资料。")
                        Action("创建集合", onClick = { page = "collections" }, enabled = available)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Action("导入文件", onClick = { file("import", org.json.JSONObject().put("collectionId", selected)) }, enabled = available && selected.isNotBlank(), primary = true, icon = Lucide.Upload)
                        Action("粘贴文本", onClick = { edit(null) }, enabled = available && selected.isNotBlank())
                    }
                    if (hasDraft) Action("继续编辑草稿", onClick = { page = "edit" }, enabled = !loading)
                }
                "manage" -> {
                    Panel(padding = 0) {
                        SettingsSwitch("用于对话", "原文保存在本机；关闭后仍可管理资料，长期记忆使用独立开关。",
                            status?.enabled ?: false, available, if (!running) "先启动 dsh" else if (status == null) "状态未知" else null) { enabled ->
                            status?.let { request("settings", KnowledgeStore.change(it.settingsRevision).put("settings", org.json.JSONObject().put("enabled", enabled))) }
                        }
                        Divider()
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Note(status?.let { "${it.raw.optJSONObject("counts")?.optInt("collections", it.collections.size) ?: it.collections.size} 个集合 · ${it.raw.optJSONObject("counts")?.optInt("sources", it.sources.size) ?: it.sources.size} 份资料" } ?: if (running) "知识状态尚未读取。" else "启动后可浏览、搜索与管理本机资料。")
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Action("刷新状态", onClick = { request() }, enabled = running && !loading)
                            }
                            Note("知识归档不含长期记忆、会话和模型密钥。")
                        }
                    }
                    LinkRow("集合管理", "创建、命名和整理资料集合", onClick = { page = "collections" })
                    Divider()
                    LinkRow("处理任务", "查看导入、重建和归档结果", onClick = { page = "tasks"; request() })
                    Divider()
                    LinkRow("检索设置", "配置语义检索和集合摘要", onClick = { page = "settings" })
                    Divider()
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Action("导出资料", onClick = { confirmation = "export" }, enabled = available, icon = Lucide.Save)
                        Action("恢复资料", onClick = { confirmation = "restore" }, enabled = available, icon = Lucide.RotateCcw)
                    }
                }

                "reference" -> reference?.let { value ->
                    Text(value.title, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    SelectionContainer { Text(value.text, fontSize = 14.sp, lineHeight = 22.sp) }
                    if (value.nextOffset != null) Action("继续阅读", onClick = { readReference(value.ref, true) }, enabled = available)
                }
                "detail" -> current?.let { source ->
                    Text(source.title, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                    Note("${source.bytes} 字节 · 版本 ${source.version} · 修订 ${source.revision}")
                    if (source.note.isNotBlank()) Note(source.note)
                    SelectionContainer { Text(original, fontSize = 14.sp, lineHeight = 22.sp) }
                    if (nextOffset != null) Action("继续阅读", onClick = { read(source, true) }, enabled = available)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Action("编辑资料", onClick = { edit(source) }, enabled = available && source.state == "active")
                        Action("替换正文文件", onClick = { file("update", org.json.JSONObject().put("sourceId", source.id).put("expectedRevision", source.revision)) }, enabled = available)
                        Action("删除资料", onClick = { confirmation = "remove" }, enabled = available, danger = true)
                    }
                    MemoryChoice("重建内容", listOf("keyword" to "关键词", "semantic" to "语义索引", "summary" to "集合摘要", "chunks" to "重新分块"), rebuildKind, available) { rebuildKind = it }
                    Action("重建", onClick = { confirmation = "rebuild" }, enabled = available)
                }
                "edit" -> {
                    AssistantField("标题", title, 160, loading || draftOperation != null, 2, codePoints = true)
                    MemoryChoice("所属集合", collections.map { it.id to "${it.title} · ${it.scopeText}" }, draftCollection, available && draftOperation == null) { draftCollection = it }
                    if (draftSource != null) AssistantField("备注", note, 2000, loading || draftOperation != null, 3, codePoints = true)
                    AssistantField("正文", body, KnowledgeStore.MAX_SOURCE.toInt(), loading || draftOperation != null, 12, "可直接粘贴 Markdown 或纯文本")
                    Note("正文最多 2 MiB。修订冲突或等待中断会保留当前编辑。")
                    if (draftOperation != null) Note("正在核实提交结果，发布前保留草稿。")
                    Action("保存资料", onClick = ::save, enabled = available && hasDraft && draftOperation == null, primary = true, icon = Lucide.Save)
                    Action("放弃草稿", onClick = { confirmation = "draftDiscard" }, enabled = !loading && draftOperation == null, danger = true)
                }
                "collections" -> {
                    collections.forEach { collection ->
                        Text("${collection.title} · ${collection.scopeText}", fontSize = 14.sp)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Action("编辑集合", onClick = { collectionEditing = collection; collectionTitle.setTextAndPlaceCursorAtEnd(collection.title); parentId = collection.parentId.orEmpty(); collectionWorkspace = collection.scope.getString("kind") == "workspace" }, enabled = available)
                            Action("删除空集合", onClick = { collectionEditing = collection; confirmation = "collectionRemove" }, enabled = available, danger = true)
                        }
                        Divider()
                    }
                    Text(if (collectionEditing == null) "新建集合" else "编辑 ${collectionEditing!!.title}", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    AssistantField("集合名称", collectionTitle, 160, loading, 2, codePoints = true)
                    MemoryChoice("上级集合", listOf("" to "根集合") + collections.filter { it.id != collectionEditing?.id }.map { it.id to it.title }, parentId, available) { parentId = it }
                    if (parentId.isBlank() && collectionEditing == null) MemoryChoice("适用范围", listOf("user" to "用户通用", "workspace" to "当前工作区"), if (collectionWorkspace) "workspace" else "user", available) { collectionWorkspace = it == "workspace" }
                    Note(if (parentId.isBlank()) "工作区范围由应用当前实际工作目录确定。" else "子集合继承上级范围，最多三层。")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Action("保存集合", onClick = {
                            val old = collectionEditing
                            val data = KnowledgeStore.change(old?.revision ?: status!!.catalogRevision).put("type", if (old == null) "create" else "update")
                                .put("title", collectionTitle.text.toString().trim()).put("parentId", parentId.takeIf { it.isNotBlank() } ?: org.json.JSONObject.NULL)
                            if (old != null) data.put("id", old.id)
                            else if (parentId.isBlank()) data.put("scope", org.json.JSONObject().put("kind", if (collectionWorkspace) "workspace" else "user").apply { if (collectionWorkspace) put("workspace", store.workspace) })
                            request("collection", data) { collectionEditing = null; collectionTitle.setTextAndPlaceCursorAtEnd(""); parentId = "" }
                        }, enabled = available && collectionTitle.text.isNotBlank(), primary = true)
                        if (collectionEditing != null) Action("改为新建", onClick = { collectionEditing = null; collectionTitle.setTextAndPlaceCursorAtEnd(""); parentId = "" }, enabled = !loading)
                    }
                }
                "tasks" -> {
                    AssistantField("操作或任务编号", taskQuery, 256, loading, 2, "可粘贴先前回执或错误提示中的编号")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("operationId" to "查询操作", "jobId" to "查询任务").forEach { (key, label) ->
                            Action(label, onClick = {
                                request("status", org.json.JSONObject().put(key, taskQuery.text.toString().trim())) { result ->
                                    foundJob = if (result.isNull("job")) null else KnowledgeStore.job(result.getJSONObject("job"))
                                    if (foundJob == null && !result.isNull("operation")) {
                                        val operation = result.getJSONObject("operation")
                                        message = "原操作已登记：${operation.optString("effect")}。"
                                    } else if (foundJob == null) message = "没有找到对应记录，请核对编号或重试期限。"
                                }
                            }, enabled = !loading && running && taskQuery.text.isNotBlank())
                        }
                    }
                    if (status?.raw?.optJSONObject("hasMore")?.optBoolean("jobs") == true) Note("当前只展示最近或活动任务；更早任务可按编号查询。")
                    val jobs = (listOfNotNull(foundJob) + status?.jobs.orEmpty()).distinctBy { it.id }
                    if (jobs.isEmpty()) Note("暂无知识任务。")
                    jobs.forEach { job ->
                        Text("${job.label} · ${job.stageText}", fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Note("${job.effectText}${if (job.progress.isBlank()) "" else " · ${job.progress}"}")
                        Note("任务 ${job.id}")
                        job.errorCode?.let { Note("$it：检查来源或模型配置后继续。") }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (job.state in setOf("waitingRetry", "failed")) Action("继续任务", onClick = { request("retry", KnowledgeStore.change().put("jobId", job.id)) }, enabled = available)
                            if (job.active || job.state == "waitingRetry") Action("取消未完成部分", onClick = { request("cancel", KnowledgeStore.change().put("jobId", job.id)) }, enabled = available, danger = true)
                            if (job.type == "export" && job.state == "succeeded") {
                                val result = job.result ?: status?.operations?.firstOrNull { it.optString("operationId") == job.operationId }?.optJSONObject("result")
                                if (result != null) Action("保存知识归档", onClick = { file("export", org.json.JSONObject().put("operationId", job.operationId).put("result", result)) }, enabled = available, icon = Lucide.Save)
                                else Action("保存知识归档", onClick = {
                                    request("status", org.json.JSONObject().put("jobId", job.id)) { value ->
                                        val finished = KnowledgeStore.job(value.getJSONObject("job"))
                                        require(finished.id == job.id && finished.state == "succeeded" && finished.operationId == job.operationId) { "知识归档尚未准备完成。" }
                                        val archive = finished.result ?: throw IllegalStateException("知识归档结果尚未返回，请稍后重试。")
                                        file("export", org.json.JSONObject().put("operationId", job.operationId).put("result", archive))
                                    }
                                }, enabled = available, icon = Lucide.Save)
                            }
                        }
                        Divider()
                    }
                    Note("离开知识库只停止等待和刷新；取消只停止尚未完成的部分，已经生效的操作不会回退。")
                }
                "settings" -> KnowledgeOptions(store, status, available) { revision, settings, done ->
                    request("settings", KnowledgeStore.change(revision).put("settings", settings), done)
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
    confirmation?.takeIf { visible }?.let { action ->
        MemoryDialog(when (action) { "draftDiscard" -> "放弃草稿"; "remove" -> "删除资料"; "collectionRemove" -> "删除空集合"; "rebuild" -> "确认重建"; "export" -> "导出知识库"; else -> "合并恢复知识库" }, { confirmation = null }) {
            Note(when (action) {
                "draftDiscard" -> "放弃尚未提交的编辑内容，正式资料不变。"
                "remove" -> "将删除“${current?.title}”。删除生效后不可撤销，文件清理状态请查看任务。"
                "collectionRemove" -> "仅删除空集合“${collectionEditing?.title}”；含资料或子集合时会拒绝。"
                "rebuild" -> when (rebuildKind) {
                    "chunks" -> "重新分块会创建新的资料版本，旧的片段引用将失效。"
                    "semantic" -> "将使用已配置的嵌入服务处理这份资料（${current?.bytes ?: 0} 字节）。使用云端服务时会发送正文。"
                    "summary" -> "将使用已配置的摘要服务处理当前集合的 ${sources.count { it.collectionId == current?.collectionId }} 份资料，云端服务会接收参与摘要的正文。"
                    else -> "从当前资料重新建立本机关键词索引，不改变原文版本。"
                }
                "export" -> "生成全部有效文档与集合的知识归档，完成后在任务页选择保存位置。不含记忆、会话和模型密钥。"
                else -> "选择本机知识归档后合并恢复，同范围同内容跳过、同名不同内容新增。归档中的工作区资料统一映射为用户通用，不覆盖现有资料。"
            })
            if (action == "rebuild" && rebuildKind in setOf("semantic", "summary")) {
                val config = if (rebuildKind == "semantic") status?.embedding else status?.summary
                Note("服务：${config?.optString("baseURL")?.takeIf { it.isNotBlank() } ?: config?.optString("provider")?.takeIf { it.isNotBlank() } ?: "尚未配置"}；模型：${config?.optString("model")?.takeIf { it.isNotBlank() } ?: "尚未配置"}")
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Action("取消", onClick = { confirmation = null })
                Action("确认", onClick = {
                    confirmation = null
                    when (action) {
                        "draftDiscard" -> { hasDraft = false; draftOperation = null; store.draft = null; page = "list" }
                        "remove" -> current?.let { request("remove", KnowledgeStore.change(it.revision).put("sourceId", it.id)) { page = "tasks" } }
                        "collectionRemove" -> collectionEditing?.let { request("collection", KnowledgeStore.change(it.revision).put("type", "remove").put("id", it.id)) { collectionEditing = null } }
                        "rebuild" -> current?.let {
                            val revision = if (rebuildKind == "summary") collections.firstOrNull { collection -> collection.id == it.collectionId }?.revision ?: return@let else it.revision
                            val data = KnowledgeStore.change(revision).put("kind", rebuildKind)
                            if (rebuildKind == "summary") data.put("collectionId", it.collectionId) else data.put("sourceId", it.id)
                            request("rebuild", data) { page = "tasks" }
                        }
                        "export" -> request("export", KnowledgeStore.change(status?.catalogRevision)) { page = "tasks" }
                        else -> file("restore", org.json.JSONObject())
                    }
                }, enabled = available, primary = action !in setOf("remove", "collectionRemove"), danger = action in setOf("remove", "collectionRemove"))
            }
        }
    }
}

@Composable
private fun KnowledgeOptions(store: KnowledgeStore, status: KnowledgeStore.Status?, enabled: Boolean,
                             save: (Long, org.json.JSONObject, (org.json.JSONObject) -> Unit) -> Unit) {
    val saved = remember(store) { store.optionsDraft }
    var loaded by remember { mutableStateOf(saved != null) }
    var revision by remember { mutableStateOf(saved?.optLong("revision") ?: 0L) }
    var baseEmbedding by remember { mutableStateOf(saved?.optString("embedding") ?: "{}") }
    var baseSummary by remember { mutableStateOf(saved?.optString("summary") ?: "{}") }
    var semantic by remember { mutableStateOf(saved?.optBoolean("semantic") ?: false) }
    var summaries by remember { mutableStateOf(saved?.optBoolean("summaries") ?: false) }
    var kinds by remember { mutableStateOf(saved?.optString("kinds") ?: "document") }
    var confirm by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    val provider = rememberTextFieldState(saved?.optString("provider").orEmpty())
    val model = rememberTextFieldState(saved?.optString("model").orEmpty())
    val dimensions = rememberTextFieldState(saved?.optString("dimensions").orEmpty())
    val summaryProvider = rememberTextFieldState(saved?.optString("summaryProvider").orEmpty())
    val summaryModel = rememberTextFieldState(saved?.optString("summaryModel").orEmpty())
    val retain = rememberUpdatedState {
        store.optionsDraft = if (!loaded) null else org.json.JSONObject().put("revision", revision)
            .put("embedding", baseEmbedding).put("summary", baseSummary).put("semantic", semantic).put("summaries", summaries)
            .put("kinds", kinds).put("provider", provider.text.toString()).put("model", model.text.toString())
            .put("dimensions", dimensions.text.toString()).put("summaryProvider", summaryProvider.text.toString()).put("summaryModel", summaryModel.text.toString())
    }
    DisposableEffect(store) { onDispose { retain.value.invoke() } }
    LaunchedEffect(status?.settingsRevision, loaded) {
        if (!loaded && status != null) {
            val embedding = status.embedding.optJSONObject("config") ?: status.embedding
            val summary = status.summary.optJSONObject("config") ?: status.summary
            semantic = embedding.optBoolean("enabled")
            summaries = summary.optBoolean("enabled")
            provider.setTextAndPlaceCursorAtEnd(embedding.optString("provider"))
            model.setTextAndPlaceCursorAtEnd(embedding.optString("model"))
            dimensions.setTextAndPlaceCursorAtEnd(if (embedding.has("dimensions")) embedding.opt("dimensions")?.toString().orEmpty() else "")
            summaryProvider.setTextAndPlaceCursorAtEnd(summary.optString("provider"))
            summaryModel.setTextAndPlaceCursorAtEnd(summary.optString("model"))
            val sourceKinds = embedding.optJSONArray("kinds") ?: embedding.optJSONArray("sourceKinds")
            kinds = if (sourceKinds?.length() == 2) "all" else sourceKinds?.optString(0) ?: "document"
            revision = status.settingsRevision
            baseEmbedding = embedding.toString()
            baseSummary = summary.toString()
            loaded = true
        }
    }
    Text("本机关键词", fontSize = 15.sp, fontWeight = FontWeight.Medium)
    Note("不需要嵌入服务。语义未配置、覆盖不完整或调用失败时使用关键词搜索。")
    Divider()
    SettingsSwitch("语义检索", "通过专用嵌入模型查找含义相近的内容。", semantic, enabled) { semantic = it }
    Reveal(semantic) {
        AssistantField("嵌入服务", provider, 256, !enabled, 2, "已配置服务的标识")
        AssistantField("嵌入模型", model, 256, !enabled, 2, "填写支持嵌入的模型名称")
        AssistantField("向量维度", dimensions, 5, !enabled, 1, "与嵌入模型实际输出一致")
        MemoryChoice("处理资料", listOf("document" to "文档", "memory" to "有效记忆", "all" to "文档与有效记忆"), kinds, enabled) { kinds = it }
    }
    Divider()
    SettingsSwitch("集合摘要", "按需生成集合概览，原文仍可直接搜索和阅读。", summaries, enabled) { summaries = it }
    Reveal(summaries) {
        AssistantField("摘要服务", summaryProvider, 256, !enabled, 2, "已配置服务的标识")
        AssistantField("摘要模型", summaryModel, 256, !enabled, 2)
    }
    Note("服务地址与密钥沿用聊天中的模型服务配置。聊天模型和嵌入模型用途不同，请确认服务支持所选模型。")
    if (semantic) Note("语义状态：${status?.embedding?.optString("state")?.takeIf { it.isNotBlank() } ?: "以搜索返回的实际覆盖为准"}")
    if (summaries) Note("摘要状态：${status?.summary?.optString("state")?.takeIf { it.isNotBlank() } ?: "保存配置后可手动重建集合摘要"}")
    failure?.let { Text(it, fontSize = 13.sp, color = MiuixTheme.colorScheme.error) }
    if (loaded && status != null && revision != status.settingsRevision) {
        Note("设置已在其他操作中变化，当前修改已保留。")
        Action("放弃修改并载入最新设置", onClick = { loaded = false }, enabled = enabled)
    }
    Action("保存知识设置", onClick = { confirm = true }, enabled = enabled && loaded, primary = true, icon = Lucide.Save)
    if (confirm) MemoryDialog("保存知识设置", { confirm = false }) {
        Note(if (semantic || summaries) "开启后，所选资料的正文会发送给对应模型服务，用于生成向量或摘要。服务配置会用于后续批处理；原文和结果仍保存在本机。"
            else "关闭语义与摘要加工，保留本机原文与关键词能力。")
        if (semantic) Note("嵌入服务：${provider.text}；模型：${model.text}；处理范围：${when (kinds) { "all" -> "文档与有效记忆"; "memory" -> "有效记忆"; else -> "文档" }}")
        if (summaries) Note("摘要服务：${summaryProvider.text}；模型：${summaryModel.text}")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Action("取消", onClick = { confirm = false })
            Action("确认保存", onClick = {
                try {
                    val embedding = org.json.JSONObject()
                    val previousEmbedding = org.json.JSONObject(baseEmbedding)
                    val previousSummary = org.json.JSONObject(baseSummary)
                    previousEmbedding.keys().asSequence().filter { it in KnowledgeStore.configurationFields("embedding") }.forEach { embedding.put(it, previousEmbedding.get(it)) }
                    embedding.put("enabled", semantic)
                    if (semantic) {
                        require(provider.text.isNotBlank() && model.text.isNotBlank()) { "请填写嵌入服务和模型。" }
                        val size = dimensions.text.toString().toIntOrNull()
                        require(size != null && size in 1..8192) { "向量维度须为 1 至 8192 的整数。" }
                        embedding.put("provider", provider.text.toString().trim()).put("model", model.text.toString().trim()).put("dimensions", size)
                            .put("kinds", org.json.JSONArray(if (kinds == "all") listOf("document", "memory") else listOf(kinds)))
                    }
                    val summary = org.json.JSONObject()
                    previousSummary.keys().asSequence().filter { it in KnowledgeStore.configurationFields("summary") }.forEach { summary.put(it, previousSummary.get(it)) }
                    summary.put("enabled", summaries)
                    if (summaries) {
                        require(summaryProvider.text.isNotBlank() && summaryModel.text.isNotBlank()) { "请填写摘要服务和模型。" }
                        summary.put("provider", summaryProvider.text.toString().trim()).put("model", summaryModel.text.toString().trim())
                    }
                    failure = null
                    confirm = false
                    val settings = org.json.JSONObject()
                    KnowledgeStore.settingsPatch(previousEmbedding, embedding, "embedding")?.let { settings.put("embedding", it) }
                    KnowledgeStore.settingsPatch(previousSummary, summary, "summary")?.let { settings.put("summary", it) }
                    require(settings.length() > 0) { "没有要保存的修改。" }
                    save(revision, settings) { result ->
                        revision = KnowledgeStore.number(result, "settingsRevision")
                        baseEmbedding = (result.optJSONObject("embedding") ?: embedding).toString()
                        baseSummary = (result.optJSONObject("summary") ?: summary).toString()
                        retain.value.invoke()
                    }
                } catch (error: Exception) { confirm = false; failure = error.message }
            }, enabled = enabled, primary = true)
        }
    }
}
