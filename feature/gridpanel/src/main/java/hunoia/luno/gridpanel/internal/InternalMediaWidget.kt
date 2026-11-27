package hunoia.luno.gridpanel.internal

import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.imageLoader
import hunoia.luno.bridge.system.AppIcons
import hunoia.luno.bridge.system.NotificationAccess
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.core.domain.AppLaunchAction
import hunoia.luno.core.domain.DispatchOrigin
import hunoia.luno.gridpanel.LastMediaApp
import hunoia.luno.gridpanel.LocalGridPanelClose
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.geometry.ItemCorner
import hunoia.luno.gridpanel.ui.gridPanelOnCardColor
import hunoia.luno.runtime.surface.SurfaceDispatch
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.pressCombinedClickable
import hunoia.luno.ui.icon.rememberAppDrawable
import hunoia.luno.ui.icon.rememberAppLabel
import hunoia.luno.ui.theme.containerShape
import kotlinx.coroutines.delay
import hunoia.luno.core.LunoLog as Log

private const val TAG = "InternalMedia"

/** 动作点击后等 App 重建 action 的窗口：图标换了 = 生效。 */
private const val ActionAckMs = 2_000L

/** 一个活跃媒体会话的渲染快照。 */
private class SessionUiState {
    var callbackRef: MediaController.Callback? = null
    var title by mutableStateOf("")
    var artist by mutableStateOf("")
    var artwork by mutableStateOf<Any?>(null)
    var playing by mutableStateOf(false)

    /** App 暴露的自定义动作；播放状态每次变化整体替换。 */
    var actions by mutableStateOf<List<MediaAction>>(emptyList())
}

/** 已发送、等 App 回写的一次动作点击。 */
private data class PendingAction(
    val action: String,
    /** 发送前的图标 id：变了就说明 App 重建了 action。 */
    val iconId: Int,
    val seq: Int,
)

/**
 * 媒体控制：单会话 now-playing 面板，默认 4×2。
 *
 * 布局只有一套：封面在左、歌名/歌手在右、底部通栏动作行
 * （App 的第一个动作 + 上一首/播放暂停/下一首 + App 的第二个动作），
 * 缩小时整体等比缩小。动作行的两个自定义动作完全按 App 给的顺序取前两个，
 * 过滤车机专用（`ucar.*`）与传输键重复项，和系统媒体面板的口径一致：
 * 图标直接画 App 给的 drawable，状态不推断。
 *
 * 多会话时只渲染当前会话（正在播放优先），右上角浮一个切台按钮循环切换。
 * 数据源 MediaSessionManager 需通知访问权限；无权限整格变「点此授权」，
 * 面板可见期间 registerCallback 实时回显、离组注销。
 */
@Composable
fun MediaControlCell(
    modifier: Modifier = Modifier,
    spanX: Int = 4,
    spanY: Int = 2,
    /** 编辑态=false：封面/文字/按键全禁，事件让给层根的拖拽/缩放。 */
    enabled: Boolean = true,
) {
    val context = LocalContext.current
    var granted by remember(rememberResumeTick()) {
        mutableStateOf(NotificationAccess.isGranted(context))
    }
    var sessions by remember {
        mutableStateOf<List<Pair<MediaController, SessionUiState>>>(emptyList())
    }
    // 用户手动切过的会话（按包名钉住）；null = 自动跟「正在播放优先」的第一个。
    var selectedPackage by remember { mutableStateOf<String?>(null) }
    // 上次播放应用由进程级 LastMediaApp 常驻监听维护，跨面板关闭存活；这里只读（Compose 订阅）。
    LastMediaApp.ensureListening(context)

    DisposableEffect(granted) {
        if (!granted) return@DisposableEffect onDispose { }
        val manager = context.getSystemService(MediaSessionManager::class.java)
        val listenerComponent = NotificationAccess.listenerComponent(context)

        val entries = LinkedHashMap<String, Pair<MediaController, SessionUiState>>()

        fun applyMetadata(state: SessionUiState, metadata: MediaMetadata?) {
            state.title = metadata?.getText(MediaMetadata.METADATA_KEY_TITLE)?.toString().orEmpty()
            state.artist = metadata?.getText(MediaMetadata.METADATA_KEY_ARTIST)?.toString().orEmpty()
            state.artwork = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        }

        fun applyPlayback(state: SessionUiState, pb: PlaybackState?) {
            state.playing = pb?.state == PlaybackState.STATE_PLAYING
            // custom action 的图标由 App 按状态重建；原样保留 extras 供 sendCustomAction 透传。
            state.actions = pb?.customActions.orEmpty().map { action ->
                MediaAction(
                    action = action.action.orEmpty(),
                    name = action.name?.toString().orEmpty(),
                    iconId = action.icon,
                    carPriority = action.extras?.containsKey(UCAR_PRIORITY_KEY) == true,
                    extras = action.extras,
                )
            }
        }

        fun rebind() {
            // 本地播放优先、正在播放优先：蓝牙/投屏会话常驻但不播，别抢前排。
            val picked = runCatching {
                Log.i(TAG, "getActiveSessions, granted=$granted")
                manager.getActiveSessions(listenerComponent)
            }.onFailure { Log.w(TAG, "getActiveSessions failed", it) }
                .getOrNull().orEmpty()
                // 只保留「真的在播/播过」的会话（谓词与 LastMediaApp 共用）。
                .filter { LastMediaApp.isActiveSession(it) }
                .sortedWith(
                    compareByDescending<MediaController> {
                        it.playbackState?.state == PlaybackState.STATE_PLAYING
                    },
                )
            Log.i(TAG, "sessions=${picked.size} pkgs=${picked.map { it.packageName }}")
            // media.session.MediaController 不暴露 sessionId（那是 MediaSession 的）。
            // 用包名 + 实例身份做 key：同一进程内稳定，重绑后旧 key 自然被 retainAll 清掉。
            fun keyOf(c: MediaController) = "${c.packageName}@${System.identityHashCode(c)}"
            val alive = picked.map { keyOf(it) }.toHashSet()
            // 会话消失时先注销 callback：entries 被 retainAll 清掉后，onDispose 再也找不到它，
            // 每换一次播放器就会泄漏一份 callback + SessionUiState。
            entries.filterKeys { it !in alive }.values.forEach { (controller, state) ->
                state.callbackRef?.let { controller.unregisterCallback(it) }
            }
            entries.keys.retainAll(alive)
            for (controller in picked) {
                val key = keyOf(controller)
                val existing = entries[key]
                if (existing != null) continue
                val state = SessionUiState()
                val callback = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) = applyMetadata(state, metadata)
                    override fun onPlaybackStateChanged(pb: PlaybackState?) = applyPlayback(state, pb)
                }
                state.callbackRef = callback
                controller.registerCallback(callback)
                applyMetadata(state, controller.metadata)
                applyPlayback(state, controller.playbackState)
                entries[key] = controller to state
            }
            sessions = entries.values.toList()
            // 面板开着时立即记一次（双保险；常驻监听在面板关闭时兜底）。
            picked.firstOrNull()?.let { LastMediaApp.note(it) }
        }

        rebind()
        val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { _ -> rebind() }
        runCatching {
            manager.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent)
        }.onFailure { Log.w(TAG, "addOnActiveSessionsChangedListener failed", it) }
        onDispose {
            runCatching { manager.removeOnActiveSessionsChangedListener(sessionsListener) }
            for ((controller, state) in entries.values) {
                state.callbackRef?.let { controller.unregisterCallback(it) }
            }
            entries.clear()
        }
    }

    val vertical = rememberVerticalSpan(spanX, spanY)

    if (!granted) {
        GrantHintCell(
            icon = Icons.Default.MusicNote,
            text = stringResource(R.string.grid_panel_media_need_permission),
            vertical = vertical,
            enabled = enabled,
            onClick = {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            },
            modifier = modifier,
        )
        return
    }

    if (sessions.isEmpty()) {
        if (LastMediaApp.packageName.isNotBlank()) {
            LastPlayedAppCell(
                packageName = LastMediaApp.packageName,
                enabled = enabled,
                modifier = modifier,
            )
        } else {
            GrantHintCell(
                icon = Icons.Default.MusicNote,
                text = stringResource(R.string.grid_panel_media_no_session),
                vertical = vertical,
                enabled = false,
                onClick = {},
                modifier = modifier.alpha(0.45f),
            )
        }
        return
    }

    val current = sessions.firstOrNull { it.first.packageName == selectedPackage } ?: sessions.first()
    val currentIndex = sessions.indexOfFirst { it.first.packageName == current.first.packageName }
    val next = if (sessions.size > 1) sessions[(currentIndex + 1) % sessions.size].first else null

    MediaPanel(
        controller = current.first,
        state = current.second,
        actions = panelActions(current.second.actions),
        nextSession = next,
        enabled = enabled,
        onSwitch = next?.let { c -> { selectedPackage = c.packageName } },
        modifier = modifier,
    )
}

/** 车机动作的 extras 标记（网易云 `ucar.media.*`）；手机面板不展示这类按钮。 */
private const val UCAR_PRIORITY_KEY = "ucar.media.bundle.PRIORITY"

/**
 * 单会话面板本体。动作行顺序：App 动作 1、上一首、播放/暂停、下一首、App 动作 2。
 */
@Composable
private fun MediaPanel(
    controller: MediaController,
    state: SessionUiState,
    actions: List<MediaAction>,
    nextSession: MediaController?,
    enabled: Boolean,
    onSwitch: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val closePanel = LocalGridPanelClose.current
    var pending by remember(controller) { mutableStateOf<PendingAction?>(null) }
    var seq by remember(controller) { mutableIntStateOf(0) }

    // 回执：同一个 action 的图标变了 → App 已重建动作（等价于动作生效）。
    LaunchedEffect(state.actions) {
        val p = pending ?: return@LaunchedEffect
        val now = state.actions.firstOrNull { it.action == p.action }
        if (now == null || now.iconId != p.iconId) pending = null
    }
    // 超时仍没变化：只提示，不声称失败（App 可能静默执行、也可能没实现）。
    LaunchedEffect(pending) {
        val p = pending ?: return@LaunchedEffect
        delay(ActionAckMs)
        if (pending?.seq != p.seq) return@LaunchedEffect
        val now = state.actions.firstOrNull { it.action == p.action }
        if (now == null || now.iconId == p.iconId) {
            showToast(R.string.grid_panel_media_action_stale)
        }
        pending = null
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clip(containerShape(ItemCorner))
            .padding(WidgetInnerPadding),
    ) {
        val metrics = mediaPanelMetrics(maxWidth, maxHeight, keyCount = 3 + actions.size)
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(PanelGap),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                horizontalArrangement = Arrangement.spacedBy(PanelGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SessionArtworkBox(
                    bitmap = state.artwork,
                    modifier = Modifier.size(metrics.artSize),
                    onClick = if (enabled) {
                        { if (launchPackage(context, controller.packageName)) closePanel() }
                    } else {
                        null
                    },
                    onLongClick = if (enabled) {
                        { dispatchMiniWindow(context, controller.packageName, closePanel) }
                    } else {
                        null
                    },
                )
                SessionTexts(
                    controller = controller,
                    state = state,
                    metrics = metrics,
                    // 右上角切台按钮会盖住内容：宽布局给文字让出尾部，2×2 没有余量就让它叠着。
                    endInset = if (nextSession != null && !metrics.compact) 28.dp else 0.dp,
                    enabled = enabled,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )
            }
            // 密集键行：关掉 M3 的 48dp 最小交互尺寸，否则 5 键在窄格会被撑开/挤爆。
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 0.dp) {
                MediaActionRow(
                    controller = controller,
                    state = state,
                    actions = actions,
                    metrics = metrics,
                    enabled = enabled,
                    onAction = { action ->
                        seq += 1
                        pending = PendingAction(action.action, action.iconId, seq)
                        runCatching {
                            controller.transportControls.sendCustomAction(action.action, action.extras)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(metrics.keySize),
                )
            }
        }
        if (nextSession != null && onSwitch != null) {
            SessionSwitchButton(
                nextPackage = nextSession.packageName,
                enabled = enabled,
                onClick = onSwitch,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

/** 封面框：底衬 + 圆角 +（可选）点击拉起 app。封面缺失时退化成音符占位。 */
@Composable
private fun SessionArtworkBox(
    bitmap: Any?,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .clip(containerShape(ItemCorner * 0.6f))
            // 封面缺失时的占位底衬：0.09 淡到几乎看不见，音符图标形同悬空；
            // 提到 0.18 才是一块「托得住」的底板。
            .background(gridPanelOnCardColor.copy(alpha = 0.18f))
            .then(
                when {
                    onClick != null && onLongClick != null ->
                        Modifier.pressCombinedClickable(onClick = onClick, onLongClick = onLongClick)

                    onClick != null -> Modifier.pressClickable(onClick = onClick)

                    else -> Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            AsyncImage(
                model = bitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                imageLoader = LocalContext.current.imageLoader,
            )
        } else {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = gridPanelOnCardColor,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** 歌名 + 歌手，合计不超过两行：标题占两行时歌手自动让位。整块点按打开应用。 */
@Composable
private fun SessionTexts(
    controller: MediaController,
    state: SessionUiState,
    metrics: MediaPanelMetrics,
    endInset: Dp,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val closePanel = LocalGridPanelClose.current
    val onCard = gridPanelOnCardColor
    // onTextLayout 量出标题真实行数：短标题才留歌手，长标题把那一行让给标题。
    var titleLines by remember(state.title, metrics.titleLines) { mutableIntStateOf(1) }
    Column(
        modifier = modifier
            .padding(end = endInset)
            .then(
                if (enabled) {
                    Modifier.pressClickable(
                        onClickLabel = stringResource(R.string.grid_panel_media_open_app),
                        onClick = {
                            if (launchPackage(context, controller.packageName)) closePanel()
                        },
                    )
                } else {
                    Modifier
                },
            ),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(
            text = state.title.ifBlank { controller.packageName },
            style = if (metrics.compact) {
                MaterialTheme.typography.bodySmall
            } else {
                MaterialTheme.typography.bodyMedium
            },
            color = onCard,
            maxLines = metrics.titleLines,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { titleLines = it.lineCount },
        )
        if (state.artist.isNotBlank() && metrics.artistFits && titleLines == 1) {
            Text(
                text = state.artist,
                style = MaterialTheme.typography.labelSmall,
                color = onCard.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * 底部动作行：App 动作 1、上一首、播放/暂停、下一首、App 动作 2。
 * 没有第二个动作时只渲染 4 个键，键尺寸按实际键数分配。
 */
@Composable
private fun MediaActionRow(
    controller: MediaController,
    state: SessionUiState,
    actions: List<MediaAction>,
    metrics: MediaPanelMetrics,
    enabled: Boolean,
    onAction: (MediaAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val onCard = gridPanelOnCardColor
    val transport = controller.transportControls
    Row(
        modifier = modifier,
        // 5 键时正好铺满；少于 5 键时均匀留白，不挤到两端。
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.getOrNull(0)?.let { action ->
            AppActionKey(
                packageName = controller.packageName,
                action = action,
                keySize = metrics.keySize,
                enabled = enabled,
                tint = onCard,
            ) { onAction(action) }
        }
        TransportKey(
            icon = Icons.Default.SkipPrevious,
            labelRes = R.string.grid_panel_media_previous,
            keySize = metrics.keySize,
            enabled = enabled,
            tint = onCard,
        ) { transport.skipToPrevious() }
        TransportKey(
            icon = if (state.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
            labelRes = R.string.grid_panel_media_play_pause,
            keySize = metrics.keySize,
            enabled = enabled,
            tint = onCard,
        ) { if (state.playing) transport.pause() else transport.play() }
        TransportKey(
            icon = Icons.Default.SkipNext,
            labelRes = R.string.grid_panel_media_next,
            keySize = metrics.keySize,
            enabled = enabled,
            tint = onCard,
        ) { transport.skipToNext() }
        actions.getOrNull(1)?.let { action ->
            AppActionKey(
                packageName = controller.packageName,
                action = action,
                keySize = metrics.keySize,
                enabled = enabled,
                tint = onCard,
            ) { onAction(action) }
        }
    }
}

@Composable
private fun TransportKey(
    icon: ImageVector,
    labelRes: Int,
    keySize: Dp,
    enabled: Boolean,
    tint: Color,
    onClick: () -> Unit,
) {
    PressIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(keySize),
    ) {
        // icon-only 按钮必须带可访问名（ui-guidelines §8/§10）。
        Icon(
            imageVector = icon,
            contentDescription = stringResource(labelRes),
            tint = tint,
            modifier = Modifier.size(keySize * KeyIconScale),
        )
    }
}

@Composable
private fun AppActionKey(
    packageName: String,
    action: MediaAction,
    keySize: Dp,
    enabled: Boolean,
    tint: Color,
    onClick: () -> Unit,
) {
    val kind = mediaActionKind(action)
    val label = actionLabel(kind, action.name)
    PressIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(keySize),
    ) {
        AppActionGlyph(
            packageName = packageName,
            iconId = action.iconId,
            glyphSize = keySize * KeyIconScale,
            tint = tint,
            fallback = fallbackIcon(kind),
            label = label,
        )
    }
}

/**
 * 直接画 App 给的 action 图标（和系统媒体面板同款）：状态就是图标本身，不推断。
 * 取不到（iconId=0 / 资源读取失败）时退回本地图标。
 */
@Composable
private fun AppActionGlyph(
    packageName: String,
    iconId: Int,
    glyphSize: Dp,
    tint: Color,
    fallback: ImageVector,
    label: String,
) {
    val context = LocalContext.current
    val drawable = remember(context, packageName, iconId) {
        if (iconId == 0) {
            null
        } else {
            runCatching {
                context.packageManager
                    .getResourcesForApplication(packageName)
                    .getDrawable(iconId, null)
                    ?.mutate()
            }.getOrNull()
        }
    }
    if (drawable == null) {
        Icon(
            imageVector = fallback,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(glyphSize),
        )
        return
    }
    val tintArgb = tint.toArgb()
    Canvas(
        modifier = Modifier
            .size(glyphSize)
            .semantics { contentDescription = label },
    ) {
        drawable.setTint(tintArgb)
        drawable.setBounds(0, 0, size.width.toInt(), size.height.toInt())
        drawable.draw(drawContext.canvas.nativeCanvas)
    }
}

@Composable
private fun actionLabel(kind: MediaActionKind, rawName: String): String = when (kind) {
    MediaActionKind.Favorite -> stringResource(R.string.grid_panel_media_favorite)
    MediaActionKind.Lyrics -> stringResource(R.string.grid_panel_media_lyrics)
    MediaActionKind.Shuffle -> stringResource(R.string.grid_panel_media_shuffle)
    MediaActionKind.Repeat -> stringResource(R.string.grid_panel_media_repeat)
    MediaActionKind.Other -> rawName.ifBlank { stringResource(R.string.grid_panel_media_action) }
}

private fun fallbackIcon(kind: MediaActionKind): ImageVector = when (kind) {
    MediaActionKind.Favorite -> Icons.Default.FavoriteBorder
    MediaActionKind.Lyrics, MediaActionKind.Other -> Icons.Default.MusicNote
    MediaActionKind.Shuffle -> Icons.Default.Shuffle
    MediaActionKind.Repeat -> Icons.Default.Repeat
}

/** 多会话切台：右上角小圆片，显示下一个会话的应用图标，点按循环。 */
@Composable
private fun SessionSwitchButton(
    nextPackage: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val onCard = gridPanelOnCardColor
    val appIcon = rememberAppDrawable("app/$nextPackage") {
        AppIcons.drawable(context, nextPackage)
    }
    val appLabel = rememberAppLabel("label/$nextPackage", nextPackage) {
        runCatching {
            context.packageManager.getApplicationInfo(nextPackage, 0)
                .let { context.packageManager.getApplicationLabel(it).toString() }
        }.getOrNull()
    }
    val label = stringResource(R.string.grid_panel_media_switch, appLabel)
    Box(
        modifier = modifier
            .padding(2.dp)
            .size(24.dp)
            .clip(CircleShape)
            .background(onCard.copy(alpha = 0.18f))
            .semantics { contentDescription = label }
            .then(
                if (enabled) {
                    Modifier.pressClickable {
                        onClick()
                    }
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (appIcon != null) {
            AsyncImage(
                model = appIcon,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                imageLoader = context.imageLoader,
            )
        } else {
            Icon(
                imageVector = Icons.Default.SwapHoriz,
                contentDescription = null,
                tint = onCard,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

/**
 * 「点此授权」提示态。竖向格只有一格宽，横排放不下文案 —— 按部件方向切 Column。
 * 媒体（通知访问）与亮度（WRITE_SETTINGS）共用。
 */
@Composable
internal fun GrantHintCell(
    icon: ImageVector,
    text: String,
    vertical: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val onCard = gridPanelOnCardColor
    val label: @Composable () -> Unit = {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = onCard,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = if (vertical) TextAlign.Center else TextAlign.Start,
        )
    }
    val badge: @Composable () -> Unit = {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = onCard.copy(alpha = 0.7f),
            modifier = Modifier.size(22.dp),
        )
    }
    val base = modifier
        .fillMaxSize()
        .clip(containerShape(ItemCorner))
        .then(if (enabled) Modifier.pressClickable(onClick = onClick) else Modifier)
    if (vertical) {
        Column(
            modifier = base.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            badge()
            label()
        }
    } else {
        Row(
            modifier = base.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            badge()
            label()
        }
    }
}

private fun launchPackage(context: Context, packageName: String): Boolean {
    if (packageName.isBlank()) return false
    return runCatching {
        context.packageManager.getLaunchIntentForPackage(packageName)?.let {
            it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(it)
            true
        } ?: false
    }.getOrDefault(false)
}

/** 小窗打开应用：走进程级 Dispatcher（正确处理 freeform / 分身）；成功后回调 [onLaunched]（关面板）。 */
private fun dispatchMiniWindow(context: Context, packageName: String, onLaunched: () -> Unit) {
    if (packageName.isBlank()) return
    SurfaceDispatch.dispatch(
        action = AppLaunchAction.stored(packageName = packageName, miniWindow = true),
        origin = DispatchOrigin.PANEL,
    ) { launched -> if (launched) onLaunched() }
}

/** 无会话时显示上次播放的应用：图标 + 名称，点按全屏跳转、长按小窗。 */
@Composable
private fun LastPlayedAppCell(
    packageName: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val closePanel = LocalGridPanelClose.current
    val onCard = gridPanelOnCardColor
    val icon = rememberAppDrawable("app/$packageName") {
        AppIcons.drawable(context, packageName)
    }
    val label = rememberAppLabel("label/$packageName", packageName) {
        runCatching {
            context.packageManager.getApplicationInfo(packageName, 0)
                .let { context.packageManager.getApplicationLabel(it).toString() }
        }.getOrNull()
    }
    val base = modifier
        .fillMaxSize()
        .clip(containerShape(ItemCorner))
        .then(
            if (enabled) {
                Modifier.pressCombinedClickable(
                    onClick = {
                        SurfaceDispatch.dispatch(
                            action = AppLaunchAction.stored(packageName = packageName),
                            origin = DispatchOrigin.PANEL,
                        ) { launched -> if (launched) closePanel() }
                    },
                    onLongClick = { dispatchMiniWindow(context, packageName, closePanel) },
                )
            } else {
                Modifier
            },
        )
    Column(
        modifier = base.padding(WidgetInnerPadding),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (icon != null) {
            AsyncImage(
                model = icon,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                imageLoader = context.imageLoader,
            )
        } else {
            Icon(
                imageVector = Icons.Default.MusicNote,
                contentDescription = null,
                tint = onCard.copy(alpha = 0.7f),
                modifier = Modifier.size(30.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = onCard.copy(alpha = 0.7f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
