package hunoia.luno.ui.component.sheet

import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * sheet 内嵌套拖拽（如底栏成员排序）的临时锁：
 * 手指按在拖拽手柄上时锁住卡片自身的垂直下拉，避免同一次手势既排序又拉动 sheet。
 * 不在 sheet 里时 CompositionLocal 为 null，页面内拖拽不受影响。
 */
@Stable
internal class SheetDragLock {
    var locked by mutableStateOf(false)
        private set

    fun lock() {
        locked = true
    }

    fun unlock() {
        locked = false
    }
}

internal val LocalSheetDragLock = compositionLocalOf<SheetDragLock?> { null }
