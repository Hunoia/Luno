package hunoia.luno.gridpanel.internal

import android.os.Bundle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 一条 App 暴露的自定义媒体动作快照（`PlaybackState.CustomAction` 的只读投影）。
 *
 * 这些动作是播放器自己的按钮语义，和系统媒体面板渲染的是同一份数据：
 * 面板也没有额外的「收藏状态」通道，它只画 App 给的图标。
 */
internal data class MediaAction(
    val action: String,
    val name: String,
    /** App 包内的 drawable 资源 id；0 = 没给图标。 */
    val iconId: Int,
    /** 车机专用动作（`ucar.*` 或带 `ucar.media.bundle.PRIORITY`）：手机面板不展示。 */
    val carPriority: Boolean,
    /** 发送时原样透传给 `sendCustomAction`。 */
    val extras: Bundle? = null,
)

/** 动作语义，只用于本地的可访问名与取不到图标时的回退图标。 */
internal enum class MediaActionKind { Favorite, Lyrics, Shuffle, Repeat, Other }

/** 与三键重复的动作名（部分播放器把传输键也塞进 custom action）。 */
private val TransportNames = setOf(
    "pre", "prev", "previous", "play", "pause", "toggle", "play-pause", "playpause",
    "previoustrack", "nexttrack", "next",
)

private fun MediaAction.isTransportDuplicate(): Boolean {
    val name = name.trim().lowercase()
    if (name in TransportNames) return true
    val tail = action.substringAfterLast('.').lowercase()
    return tail in TransportNames
}

/**
 * 面板动作行只放动作列表里的前 [limit] 个非车机、非传输重复项。
 *
 * 顺序完全按 App 给的顺序（和系统面板一致），不做「收藏保底」：
 * 网易云 → like / lyric；NeriPlayer → 收藏 / 开启悬浮歌词。
 */
internal fun panelActions(actions: List<MediaAction>, limit: Int = 2): List<MediaAction> = actions.asSequence()
    .filterNot { it.carPriority || it.action.startsWith("ucar.", ignoreCase = true) }
    .filterNot { it.isTransportDuplicate() }
    .take(limit)
    .toList()

/** 关键词只用来选本地文案/回退图标，不参与动作筛选顺序。 */
internal fun mediaActionKind(action: MediaAction): MediaActionKind {
    val hay = "${action.action} ${action.name}".lowercase()
    val name = action.name
    return when {
        hay.contains("lyric") || name.contains("歌词") -> MediaActionKind.Lyrics

        hay.contains("favorite") || hay.contains("favourite") || hay.contains("like") ||
            hay.contains("star") || hay.contains("heart") ||
            name.contains("收藏") || name.contains("喜欢") || name.contains("红心") ->
            MediaActionKind.Favorite

        hay.contains("shuffle") || hay.contains("random") || name.contains("随机") ->
            MediaActionKind.Shuffle

        hay.contains("repeat") || hay.contains("cycle") || hay.contains("loop") ||
            name.contains("循环") -> MediaActionKind.Repeat

        else -> MediaActionKind.Other
    }
}

/**
 * 媒体面板的一套排版参数，全部由内区尺寸推出。
 *
 * 只有一套布局（封面左 + 文字 + 底部通栏动作行）：4×2 是设计基准，
 * 缩到 2×2 时等比缩小，键会到 ~19dp —— 密排自绘网格 + 相邻命中区不重叠 +
 * 系统媒体面板本身是替代入口，按 ui-guidelines §6 允许降级。
 *
 * @property keySize 动作行每键边长（也是行高）
 * @property artSize 封面边长
 * @property titleLines 标题行数上限
 * @property artistFits 文字列是否放得下歌手行
 * @property compact 小尺寸（2×2 等）：标题降一档字号，否则一屏只剩两三个字
 */
internal data class MediaPanelMetrics(
    val keySize: Dp,
    val artSize: Dp,
    val titleLines: Int,
    val artistFits: Boolean,
    val compact: Boolean,
)

/** 图标占按键的比例：按钮透明，图标是唯一可见部分。 */
internal const val KeyIconScale = 0.78f

/** 动作行与封面/文字行之间的间距。 */
internal val PanelGap = 6.dp

/** 键尺寸上限：再大就抢封面。 */
private val KeySizeMax = 40.dp

/** 单行文字高（标题 / 歌手）。 */
private val PanelLineTitle = 22.dp
private val PanelLineArtist = 16.dp

internal fun mediaPanelMetrics(width: Dp, height: Dp, keyCount: Int): MediaPanelMetrics {
    val count = keyCount.coerceAtLeast(1)
    val slot = width / count
    val keySize = minOf(slot, KeySizeMax, height * 0.40f).coerceAtLeast(1.dp)
    val rowHeight = (height - keySize - PanelGap).coerceAtLeast(1.dp)
    val artSize = minOf(rowHeight, width * 0.42f).coerceAtLeast(1.dp)
    return MediaPanelMetrics(
        keySize = keySize,
        artSize = artSize,
        titleLines = if (rowHeight >= PanelLineTitle * 2) 2 else 1,
        artistFits = rowHeight >= PanelLineTitle + PanelLineArtist,
        compact = width < 140.dp,
    )
}
