package hunoia.luno.clipboard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.imageLoader
import hunoia.luno.clipboard.ClipboardCenter
import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.ui.component.overlay.EdgeActionBarHost
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.MediumShape
import hunoia.luno.ui.theme.cardSurfaceColor
import kotlin.math.roundToInt

/** 浮卡宽 / 文本行数：跟手预览够读完概要即可，长文本仍以点按复制为准。 */
private val GhostCardWidth = 200.dp
private val GhostImageHeight = 120.dp

/**
 * 剪贴板页的长按浮卡 + 侧边工具条层：渲染幽灵卡与共享 [EdgeActionBarHost]。
 *
 * 页面浮层原点即窗口原点（Activity 全屏、edge-to-edge），因此 origin 传 `Offset.Zero`；
 * 手势坐标由卡片手势用 `localToScreen` 换成屏幕坐标后喂给状态机。
 */
@Composable
fun ClipboardDragLayer(
    state: ClipboardDragState,
    modifier: Modifier = Modifier,
) {
    val entry = state.entry ?: return
    Box(modifier.fillMaxSize()) {
        GhostCard(entry = entry, position = state.windowPosition)
        EdgeActionBarHost(
            state = state.edge,
            visibleSlots = state.visibleSlots,
            overflowSlots = state.overflowSlots,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun GhostCard(entry: ClipboardEntry, position: androidx.compose.ui.geometry.Offset) {
    val context = LocalContext.current
    val height = if (entry.kind == ClipKind.IMAGE) {
        GhostImageHeight
    } else {
        null
    }
    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (position.x - GhostCardWidth.toPx() / 2f).roundToInt(),
                    (position.y - 40.dp.toPx()).roundToInt(),
                )
            }
            .width(GhostCardWidth)
            .then(if (height != null) Modifier.height(height) else Modifier)
            .alpha(0.96f)
            .clip(MediumShape)
            .background(cardSurfaceColor()),
    ) {
        when (entry.kind) {
            ClipKind.TEXT -> Text(
                text = entry.text,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 6,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(CardInnerSpacing),
            )

            ClipKind.IMAGE -> {
                val file = remember(entry.imagePath) { ClipboardCenter.imageFile(entry.imagePath) }
                AsyncImage(
                    model = file,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    imageLoader = context.imageLoader,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        if (entry.pinned) {
            Text(
                text = "📌",
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
