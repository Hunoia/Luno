package hunoia.luno.notification

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.capability.notify.DefaultNotificationPresenter
import hunoia.luno.capability.notify.LunoNotifier
import hunoia.luno.config.model.IslandCard
import hunoia.luno.config.model.IslandCardIcon
import hunoia.luno.config.model.IslandTextSource
import hunoia.luno.config.model.NotificationChannelImportance
import hunoia.luno.config.model.NotificationMode
import hunoia.luno.config.model.ToastPresentation
import hunoia.luno.core.AppContext
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.notification.NotificationProbeSender.IslandOptions
import hunoia.luno.notification.NotificationProbeSender.StandardOptions
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SideGestureTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 通知探针（**仅 debug 变体**）：验证标准 / 实时 / 超级岛 / Toast 的哪些参数真的生效。
 *
 * ```
 * adb shell am start -n hunoia.luno.debug/hunoia.luno.notification.NotificationProbeActivity
 * ```
 *
 * 页面不写用户配置；岛参数直接传给生产发布器，Toast 走真实的可配置呈现器。
 * 岛必须回桌面才显示，所以“发送”按钮会先切桌面、1 秒后再投递。
 */
class NotificationProbeActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            SideGestureTheme {
                NotificationProbeScreen(onBack = { finish() })
            }
        }
    }
}

private val PROBE_MODES = listOf(NotificationMode.STANDARD, NotificationMode.LIVE, NotificationMode.ISLAND)
private val PROBE_IMPORTANCES = listOf(
    NotificationChannelImportance.HIGH,
    NotificationChannelImportance.DEFAULT,
    NotificationChannelImportance.LOW,
)
private val PROBE_TOASTS = listOf(
    ToastPresentation.TOAST,
    ToastPresentation.STANDARD,
    ToastPresentation.LIVE,
    ToastPresentation.ISLAND,
    ToastPresentation.CAPSULE,
)
private val PROBE_EXPAND_SECONDS = listOf(3, 5, 10)
private val PROBE_TIMEOUT_SECONDS = listOf(0, 300, 1800, 3600)
private val PROBE_DISCONNECT_MS = listOf(100, 150, 200, 300)
private val PROBE_CARD_ICONS = IslandCard.ICON_OPTIONS
private val PROBE_TITLE_SOURCES = IslandCard.TITLE_SOURCE_OPTIONS
private val PROBE_SUBTITLE_SOURCES = IslandCard.SUBTITLE_SOURCE_OPTIONS

private data class ProbeColor(val label: String, val argb: Int?)

private val PROBE_BACKGROUNDS = listOf(
    ProbeColor("跟随系统", null),
    ProbeColor("深蓝 #1A2430", 0xFF1A2430.toInt()),
    ProbeColor("暖黑 #201810", 0xFF201810.toInt()),
    ProbeColor("深绿 #102A18", 0xFF102A18.toInt()),
)
private val PROBE_ACCENTS = listOf(
    ProbeColor("跟随调用方", null),
    ProbeColor("橙 #FF8A00", 0xFFFF8A00.toInt()),
    ProbeColor("蓝 #4C8DFF", 0xFF4C8DFF.toInt()),
    ProbeColor("绿 #3DDC84", 0xFF3DDC84.toInt()),
)

private fun modeLabel(mode: NotificationMode): String = when (mode) {
    NotificationMode.STANDARD -> "标准"
    NotificationMode.LIVE -> "实时"
    NotificationMode.ISLAND -> "岛（门面回退链）"
}

private fun importanceLabel(importance: NotificationChannelImportance): String = when (importance) {
    NotificationChannelImportance.HIGH -> "高（横幅）"
    NotificationChannelImportance.DEFAULT -> "默认"
    NotificationChannelImportance.LOW -> "低（静默）"
}

private fun toastLabel(presentation: ToastPresentation): String = when (presentation) {
    ToastPresentation.TOAST -> "系统 Toast"
    ToastPresentation.STANDARD -> "标准通知"
    ToastPresentation.LIVE -> "实时"
    ToastPresentation.ISLAND -> "超级岛"
    ToastPresentation.CAPSULE -> "胶囊岛"
}

private fun iconLabel(icon: IslandCardIcon): String = when (icon) {
    IslandCardIcon.LEFT -> "左（应用图标）"
    IslandCardIcon.RIGHT -> "右（功能图标）"
    IslandCardIcon.NONE -> "无（纯文本）"
}

private fun sourceLabel(source: IslandTextSource): String = when (source) {
    IslandTextSource.CAPSULE -> "胶囊摘要"
    IslandTextSource.TITLE -> "通知标题"
    IslandTextSource.TEXT -> "通知正文"
    IslandTextSource.NONE -> "无"
}

private fun cardLabel(card: IslandCard): String = "${iconLabel(card.icon)} · ${sourceLabel(card.titleSource)} / ${sourceLabel(card.subtitleSource)}" +
    (if (card.divider) " · 分割线" else "") +
    (if (card.hint.isNotBlank()) " · 提示" else "")

@Composable
private fun NotificationProbeScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val lines by NotificationProbeLog.lines.collectAsState()
    val presenter = remember { DefaultNotificationPresenter(context.applicationContext) }
    val notifier = remember { LunoNotifier.get(context.applicationContext) }
    var status by remember { mutableStateOf(NotificationProbeSender.probeStatus(context)) }
    var matrixJob by remember { mutableStateOf<Job?>(null) }

    var expandSecondsIndex by remember { mutableIntStateOf(1) }
    var timeoutSecondsIndex by remember { mutableIntStateOf(0) }
    var disconnectMsIndex by remember { mutableIntStateOf(0) }
    var backgroundColorIndex by remember { mutableIntStateOf(0) }
    var accentColorIndex by remember { mutableIntStateOf(0) }
    var actions by remember { mutableIntStateOf(0) }
    var islandAutoExpand by remember { mutableStateOf(true) }
    var islandKeepShade by remember { mutableStateOf(true) }
    var islandOuterGlow by remember { mutableStateOf(false) }
    var islandDragShare by remember { mutableStateOf(false) }
    var islandOngoing by remember { mutableStateOf(true) }
    var card by remember { mutableStateOf(IslandCard()) }

    var modeIndex by remember { mutableIntStateOf(0) }
    var importanceIndex by remember { mutableIntStateOf(0) }
    var channelSound by remember { mutableStateOf(true) }
    var channelVibration by remember { mutableStateOf(true) }
    var standardLongText by remember { mutableStateOf(false) }
    var standardProgress by remember { mutableStateOf(false) }
    var standardActions by remember { mutableIntStateOf(0) }
    var standardOngoing by remember { mutableStateOf(true) }
    var toastIndex by remember { mutableIntStateOf(0) }
    var rawJson by remember { mutableStateOf(NotificationProbeSender.rawSample) }

    val toastStyle = advanced.notificationDisplay.toastStyle()
    val toastSummary =
        "展开 ${toastStyle.island.expandSeconds}s · ${cardLabel(toastStyle.island.card)} · " +
            "胶囊 ${toastStyle.capsuleMaxChars} 字"

    fun currentIslandOptions(): IslandOptions = IslandOptions(
        label = "自定义",
        card = card,
        autoExpand = islandAutoExpand,
        expandSeconds = PROBE_EXPAND_SECONDS[expandSecondsIndex],
        keepShade = islandKeepShade,
        outerGlow = islandOuterGlow,
        dragShare = islandDragShare,
        timeoutSeconds = PROBE_TIMEOUT_SECONDS[timeoutSecondsIndex],
        disconnectMs = PROBE_DISCONNECT_MS[disconnectMsIndex],
        backgroundColor = PROBE_BACKGROUNDS[backgroundColorIndex].argb,
        accentColor = PROBE_ACCENTS[accentColorIndex].argb,
        actions = actions,
        ongoing = islandOngoing,
    )

    fun sendIsland(options: IslandOptions) {
        NotificationProbeSender.goHome(context)
        val scope = AppContext.applicationScope ?: return
        scope.launch {
            delay(1000)
            NotificationProbeSender.sendIsland(context.applicationContext, options, presenter)
        }
    }

    fun sendStandard() {
        val mode = PROBE_MODES[modeIndex]
        if (mode != NotificationMode.STANDARD) NotificationProbeSender.goHome(context)
        val scope = AppContext.applicationScope ?: return
        scope.launch {
            if (mode != NotificationMode.STANDARD) delay(1000)
            NotificationProbeSender.sendStandard(
                context.applicationContext,
                StandardOptions(
                    mode = mode,
                    importance = PROBE_IMPORTANCES[importanceIndex],
                    sound = channelSound,
                    vibration = channelVibration,
                    longText = standardLongText,
                    progress = standardProgress,
                    actions = standardActions,
                    ongoing = standardOngoing,
                    card = card,
                ),
                notifier,
            )
        }
    }

    fun sendToastIslandExpanded() {
        NotificationProbeSender.goHome(context)
        val scope = AppContext.applicationScope ?: return
        scope.launch {
            delay(1000)
            NotificationProbeSender.sendToastIslandExpanded(context.applicationContext, notifier)
        }
    }

    fun sendRawIsland() {
        val json = rawJson
        NotificationProbeSender.goHome(context)
        val scope = AppContext.applicationScope ?: return
        scope.launch {
            delay(1000)
            NotificationProbeSender.sendRawIsland(context.applicationContext, json)
        }
    }

    fun startMatrix() {
        matrixJob?.cancel()
        NotificationProbeSender.goHome(context)
        val scope = AppContext.applicationScope ?: return
        matrixJob = scope.launch {
            NotificationProbeSender.runMatrix(context.applicationContext, presenter)
        }
    }

    fun stopMatrix() {
        matrixJob?.cancel()
        matrixJob = null
        NotificationProbeSender.cancelIsland(context)
        NotificationProbeLog.add("已停止连播")
    }

    fun copyLog() {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(
            ClipData.newPlainText("NotificationProbe", lines.joinToString("\n")),
        )
        NotificationProbeLog.add("日志已复制（${lines.size} 行）")
    }

    LunoPage(title = "通知探针", onBack = onBack) {
        list {
            section(
                title = "环境",
                subtitle = "岛需要 Shizuku / XMSF 绕过可用；应用在前台时不建岛",
            ) {
                row(title = "设备", subtitle = "${status.model} · SDK ${status.sdk}")
                row(title = "超级岛能力", subtitle = status.island.name)
                row(
                    title = "Promoted 权限",
                    subtitle = if (status.promoted) "已授予" else "未授予 / 不支持",
                )
                row(
                    title = "通知总开关",
                    subtitle = if (status.notificationsEnabled) "开" else "关",
                )
                row(
                    title = "POST_NOTIFICATIONS",
                    subtitle = if (status.permissionGranted) "已授予" else "未授予",
                )
                row(
                    title = "刷新状态",
                    icon = LunoIcons.Refresh,
                    onClick = { status = NotificationProbeSender.probeStatus(context) },
                )
            }

            section(
                title = "超级岛 · 版式矩阵",
                subtitle = "点一行：切桌面 → 1 秒后投递；通知文案里带变体名",
            ) {
                NotificationProbeSender.variants.forEachIndexed { index, variant ->
                    row(
                        title = "${index + 1}. ${variant.label}",
                        onClick = { sendIsland(variant.options) },
                    )
                }
            }

            section(
                title = "超级岛 · 自定义",
                subtitle = "参数只存在页面状态，不写配置；当前 ${cardLabel(card)}",
            ) {
                dropdownRow(
                    title = "图标位置",
                    options = PROBE_CARD_ICONS.map(::iconLabel),
                    selectedIndex = PROBE_CARD_ICONS.indexOf(card.icon).coerceAtLeast(0),
                    onSelect = { card = card.copy(icon = PROBE_CARD_ICONS[it]) },
                )
                dropdownRow(
                    title = "主行来源",
                    options = PROBE_TITLE_SOURCES.map(::sourceLabel),
                    selectedIndex = PROBE_TITLE_SOURCES.indexOf(card.titleSource).coerceAtLeast(0),
                    onSelect = { card = card.copy(titleSource = PROBE_TITLE_SOURCES[it]) },
                )
                dropdownRow(
                    title = "副行来源",
                    options = PROBE_SUBTITLE_SOURCES.map(::sourceLabel),
                    selectedIndex = PROBE_SUBTITLE_SOURCES.indexOf(card.subtitleSource).coerceAtLeast(0),
                    onSelect = { card = card.copy(subtitleSource = PROBE_SUBTITLE_SOURCES[it]) },
                )
                switchRow(
                    title = "分割线",
                    checked = card.divider,
                    onCheckedChange = { card = card.copy(divider = it) },
                )
                inputRow(
                    label = "底部提示",
                    value = card.hint,
                    onValueChange = { card = card.copy(hint = it) },
                    placeholder = "如：点击结束",
                )
                switchRow(
                    title = "自动展开",
                    subtitle = "ongoing=false 时门面不会展开",
                    checked = islandAutoExpand,
                    onCheckedChange = { islandAutoExpand = it },
                )
                switchRow(
                    title = "保留通知栏",
                    checked = islandKeepShade,
                    onCheckedChange = { islandKeepShade = it },
                )
                switchRow(
                    title = "外发光",
                    checked = islandOuterGlow,
                    onCheckedChange = { islandOuterGlow = it },
                )
                switchRow(
                    title = "长按拖拽分享",
                    checked = islandDragShare,
                    onCheckedChange = { islandDragShare = it },
                )
                switchRow(
                    title = "常驻 ongoing",
                    checked = islandOngoing,
                    onCheckedChange = { islandOngoing = it },
                )
                dropdownRow(
                    title = "展开停留",
                    options = PROBE_EXPAND_SECONDS.map { "$it s" },
                    selectedIndex = expandSecondsIndex,
                    onSelect = { expandSecondsIndex = it },
                )
                dropdownRow(
                    title = "岛超时",
                    options = listOf("不限", "5 min", "30 min", "1 h"),
                    selectedIndex = timeoutSecondsIndex,
                    onSelect = { timeoutSecondsIndex = it },
                )
                dropdownRow(
                    title = "断网时间",
                    options = PROBE_DISCONNECT_MS.map { "$it ms" },
                    selectedIndex = disconnectMsIndex,
                    onSelect = { disconnectMsIndex = it },
                )
                dropdownRow(
                    title = "动作数",
                    options = listOf("0", "1", "2"),
                    selectedIndex = actions,
                    onSelect = { actions = it },
                )
                dropdownRow(
                    title = "背景色",
                    options = PROBE_BACKGROUNDS.map { it.label },
                    selectedIndex = backgroundColorIndex,
                    onSelect = { backgroundColorIndex = it },
                )
                dropdownRow(
                    title = "强调色",
                    options = PROBE_ACCENTS.map { it.label },
                    selectedIndex = accentColorIndex,
                    onSelect = { accentColorIndex = it },
                )
                row(
                    title = "发送自定义岛",
                    subtitle = "回桌面看效果；结果见页面底部",
                    onClick = { sendIsland(currentIslandOptions()) },
                )
            }

            section(
                title = "超级岛 · Raw 组件",
                subtitle = "直接投递 param_v2；验证 bigIslandArea.textInfo / imageTextInfo / 取件码数字 / 进度 / 大图等",
            ) {
                item { shape ->
                    LunoCardInput(
                        value = rawJson,
                        onValueChange = { rawJson = it },
                        label = "param_v2 JSON",
                        supportingText = "图片 key 用 miui.focus.pic_island_logo；发送前会切桌面",
                        singleLine = false,
                        minLines = 10,
                        shape = shape,
                    )
                }
                row(
                    title = "发送 Raw param_v2",
                    subtitle = "结果见底部日志；校验窗口约 340ms",
                    onClick = { sendRawIsland() },
                )
                row(
                    title = "恢复 Moting 样例",
                    onClick = { rawJson = NotificationProbeSender.rawSample },
                )
            }

            section(
                title = "标准 / 实时",
                subtitle = "走 LunoNotifier 完整门面：模板 / 通道 / 岛 → 实时 → 标准回退链",
            ) {
                dropdownRow(
                    title = "模式",
                    options = PROBE_MODES.map(::modeLabel),
                    selectedIndex = modeIndex,
                    onSelect = { modeIndex = it },
                )
                dropdownRow(
                    title = "重要级",
                    options = PROBE_IMPORTANCES.map(::importanceLabel),
                    selectedIndex = importanceIndex,
                    onSelect = { importanceIndex = it },
                )
                switchRow(
                    title = "提示音",
                    checked = channelSound,
                    onCheckedChange = { channelSound = it },
                )
                switchRow(
                    title = "震动",
                    checked = channelVibration,
                    onCheckedChange = { channelVibration = it },
                )
                switchRow(
                    title = "长文本",
                    subtitle = "正文与胶囊都拉长，验证截断 / BigText",
                    checked = standardLongText,
                    onCheckedChange = { standardLongText = it },
                )
                switchRow(
                    title = "进度 1/3",
                    subtitle = "只在标准模式应画进度条",
                    checked = standardProgress,
                    onCheckedChange = { standardProgress = it },
                )
                dropdownRow(
                    title = "动作数",
                    options = listOf("0", "1", "2"),
                    selectedIndex = standardActions,
                    onSelect = { standardActions = it },
                )
                switchRow(
                    title = "常驻",
                    checked = standardOngoing,
                    onCheckedChange = { standardOngoing = it },
                )
                row(
                    title = "发送",
                    subtitle = if (PROBE_MODES[modeIndex] == NotificationMode.STANDARD) {
                        "直接发，看通知栏 / 进度 / 按钮"
                    } else {
                        "先切桌面再发，看实时 / 岛"
                    },
                    onClick = { sendStandard() },
                )
            }

            section(
                title = "Toast",
                subtitle = "走 showActionToast → ConfigurableToastPresenter；读当前 Toast 样式",
            ) {
                dropdownRow(
                    title = "呈现方式",
                    options = PROBE_TOASTS.map(::toastLabel),
                    selectedIndex = toastIndex,
                    onSelect = { toastIndex = it },
                )
                row(
                    title = "发送 Toast",
                    subtitle = if (
                        PROBE_TOASTS[toastIndex] == ToastPresentation.ISLAND ||
                        PROBE_TOASTS[toastIndex] == ToastPresentation.CAPSULE
                    ) {
                        "先切桌面，1 秒后发送"
                    } else {
                        "直接发送"
                    },
                    onClick = { NotificationProbeSender.sendToast(context, PROBE_TOASTS[toastIndex]) },
                )
                row(
                    title = "发送展开岛（islandOngoing=true）",
                    subtitle = "验证 toast 岛能否真正展开；当前呈现器传 ongoing=false",
                    onClick = { sendToastIslandExpanded() },
                )
                row(title = "当前 Toast 样式", subtitle = toastSummary)
            }

            section(
                title = "运维",
                subtitle = "通道行为创建后不可变，探针每次重建 luno_probe_* 通道",
            ) {
                row(
                    title = "连播矩阵",
                    subtitle = "每 8 秒换一个变体；回桌面看，回页面可停",
                    onClick = { startMatrix() },
                )
                row(title = "停止连播", onClick = { stopMatrix() })
                row(
                    title = "清理探针通道",
                    onClick = { NotificationProbeSender.clearChannels(context) },
                )
                row(title = "清空日志", onClick = { NotificationProbeLog.clear() })
                row(title = "复制日志", onClick = { copyLog() })
            }

            block {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = PageGutter),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "结果（${lines.size}）",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    if (lines.isEmpty()) {
                        Text(
                            text = "还没有发送记录",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        SelectionContainer {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                lines.forEach { line ->
                                    Text(
                                        text = line,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
