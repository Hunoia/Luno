package hunoia.luno.clipboard

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import hunoia.luno.config.model.ClipKind
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.ui.component.overlay.EdgeBarDragState
import hunoia.luno.ui.component.overlay.EdgeBarResolution
import hunoia.luno.ui.component.overlay.EdgeBarSlot

/** 剪贴板页长按工具条的内容动作（不含规则建议；规则建议是动态槽）。 */
enum class ClipboardToolAction {
    RECOGNIZE,
    COPY,
    SEARCH,
    SHARE,
    FLOAT,
    PIN,
    DELETE,
    ;

    val icon: ImageVector
        get() = when (this) {
            RECOGNIZE -> Icons.Default.TextFields
            COPY -> Icons.Default.ContentCopy
            SEARCH -> Icons.Default.Search
            SHARE -> Icons.Default.Share
            FLOAT -> Icons.Default.PushPin
            PIN -> Icons.Default.PushPin
            DELETE -> Icons.Default.Delete
        }
}

/**
 * 剪贴板页的长按浮卡状态：条目 + 窗口坐标 + 共享边缘工具条状态机。
 *
 * 与网格部件/识屏共用 [EdgeBarDragState]；本类只多记「拖的是哪条记录」。
 */
@Stable
class ClipboardDragState {
    var entry by mutableStateOf<ClipboardEntry?>(null)
        private set

    /** 幽灵卡位置（页面窗口坐标）。 */
    var windowPosition by mutableStateOf(Offset.Zero)
        private set

    val edge = EdgeBarDragState()

    var visibleSlots by mutableStateOf<List<EdgeBarSlot>>(emptyList())
        private set
    var overflowSlots by mutableStateOf<List<EdgeBarSlot>>(emptyList())
        private set

    val active: Boolean get() = entry != null

    fun begin(
        entry: ClipboardEntry,
        window: Offset,
        screen: Offset,
        visible: List<EdgeBarSlot>,
        overflow: List<EdgeBarSlot>,
    ) {
        this.entry = entry
        windowPosition = window
        visibleSlots = visible
        overflowSlots = overflow
        edge.begin(visible.size, overflow.size)
        edge.move(screen)
    }

    fun updateSlots(visible: List<EdgeBarSlot>, overflow: List<EdgeBarSlot>) {
        visibleSlots = visible
        overflowSlots = overflow
        if (edge.active && !edge.overflowOpen) edge.begin(visible.size, overflow.size)
    }

    fun move(window: Offset, screen: Offset) {
        if (entry == null) return
        windowPosition = window
        edge.move(screen)
    }

    fun resolve(screen: Offset): EdgeBarResolution = edge.resolve(screen)

    fun end() {
        entry = null
        visibleSlots = emptyList()
        overflowSlots = emptyList()
        edge.cancel()
    }
}

/** 按 4 + 更多 切分槽位；返回 visible/overflow。 */
fun splitClipboardSlots(
    all: List<EdgeBarSlot>,
    moreSlot: EdgeBarSlot,
): Pair<List<EdgeBarSlot>, List<EdgeBarSlot>> = if (all.size <= EdgeBarDragState.MaxSlots) {
    all to emptyList()
} else {
    (all.take(EdgeBarDragState.MaxSlots - 1) + moreSlot) to all.drop(EdgeBarDragState.MaxSlots - 1)
}
