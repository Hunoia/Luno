package hunoia.luno.ui.component.menu

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/**
 * 下拉 / 长按菜单的打开态与按压会话（ui-guidelines §4.4.1）。
 *
 * 触发器（行 / 图标按钮）在**按下**时打开，并把后续 MOVE / UP 转发进来；菜单层的
 * 第二次按下也走同一条命中逻辑。两侧都只认**窗口坐标**——菜单不再另开窗口
 * （`LunoMenuHost` 在窗口根，见 §4.4.1），所以没有坐标系转换：按下点是触发器在窗口里的
 * 位置，行矩形是条目在窗口里的位置，直接比较即可。
 */
@Stable
class LunoMenuState internal constructor() {
    /** 菜单是否已打开（打开动画期间仍为 true）。 */
    var isOpen by mutableStateOf(false)
        private set

    /** 按压点（窗口坐标）；打开后不再变化，退场动画期间保留。 */
    internal var anchor by mutableStateOf<Offset?>(null)
        private set

    /** 当前手指命中的条目 id；null = 没有命中（松手不提交）。 */
    internal var pressedId by mutableStateOf<Int?>(null)
        private set

    /** 条目 id → 窗口坐标下的矩形。 */
    internal val rows = mutableStateMapOf<Int, Rect>()

    /**
     * 条目 id → 是否高亮（按下块 ∪ 选中块）。
     *
     * 合并圆角要用「相邻那一条是否也高亮」判定（[menuCornerMerge]），而选中态是条目自己的
     * 参数、只有它自己知道，所以在这里存一份。条目在 `SideEffect` 里写入。
     */
    internal val highlighted = mutableStateMapOf<Int, Boolean>()

    /** 条目 id → 提交动作与「选中后是否保持打开」。 */
    private val items = mutableMapOf<Int, MenuItem>()

    private var nextItemId = 0

    fun openAt(anchor: Offset?) {
        this.anchor = anchor
        pressedId = null
        isOpen = true
    }

    fun dismiss() {
        isOpen = false
        pressedId = null
    }

    internal fun allocateItemId(): Int = nextItemId++

    internal fun registerItem(
        id: Int,
        boundsInWindow: Rect,
        enabled: () -> Boolean,
        keepsOpen: () -> Boolean,
        onClick: () -> Unit,
    ) {
        rows[id] = boundsInWindow
        items[id] = MenuItem(enabled, keepsOpen, onClick)
    }

    internal fun unregisterItem(id: Int) {
        rows.remove(id)
        items.remove(id)
        highlighted.remove(id)
    }

    internal fun setHighlighted(id: Int, value: Boolean) {
        if (value) {
            highlighted[id] = true
        } else {
            highlighted.remove(id)
        }
    }

    /** 该条目块要和哪一侧的相邻高亮块合并（改成直角）。 */
    internal fun cornerMergeFor(id: Int): MenuCornerMerge {
        val self = rows[id] ?: return MenuCornerMerge(top = false, bottom = false)
        return menuCornerMerge(self, rows, id) { highlighted[it] == true }
    }

    /**
     * 提交 [id]：禁用条目不回调、菜单保持打开；[MenuItem.keepsOpen] 的条目（连续切换）
     * 回调后仍保持打开，其余关闭。
     */
    internal fun commit(id: Int) {
        val item = items[id] ?: return
        if (!item.enabled()) {
            return
        }
        item.onClick()
        if (!item.keepsOpen()) {
            dismiss()
        }
    }

    /** 手指移到 [point]（窗口坐标）：更新命中行。 */
    internal fun press(point: Offset) {
        pressedId = resolveMenuRow(rows, point)
    }

    /** 松手并返回命中的条目；命中不到 = null（菜单保持打开）。 */
    internal fun release(point: Offset): Int? {
        val id = resolveMenuRow(rows, point)
        pressedId = null
        return id
    }

    internal fun cancelPress() {
        pressedId = null
    }

    private class MenuItem(
        val enabled: () -> Boolean,
        val keepsOpen: () -> Boolean,
        val onClick: () -> Unit,
    )
}

/** 菜单内容作用域：目前只承载状态，条目通过 [LocalLunoMenuScope] 登记命中矩形。 */
@Stable
class LunoMenuScope internal constructor(
    internal val state: LunoMenuState,
)

internal val LocalLunoMenuScope = staticCompositionLocalOf<LunoMenuScope?> { null }

/** 记住一份菜单状态：行 / 按钮与菜单宿主共享同一个实例。 */
@Composable
fun rememberLunoMenuState(): LunoMenuState = remember { LunoMenuState() }
