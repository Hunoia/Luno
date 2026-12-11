package hunoia.luno.quickaccess.panel

import android.os.SystemClock
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import hunoia.luno.quickaccess.query.SearchResult

/** 菜单被外部点击收起后，同一锚点在此时长内的再次打开视为「同一次点击」。 */
private const val MenuReopenSuppressMs = 400L

/** 当前打开的浮层菜单：结果菜单与历史菜单互斥，同一时刻最多一个。 */
internal sealed interface OpenMenu {
    data class Result(val result: SearchResult) : OpenMenu

    data class History(val text: String) : OpenMenu
}

/**
 * 搜索面板的菜单槽位：一个状态装两种菜单，互斥天然成立。
 *
 * 菜单 popup 非 focusable（见 `ResultActionMenu`）：点外部时 down 先收菜单、up 再触发锚点
 * 按钮的 onClick，表现为「点三点永远重开、关不掉」。所以 [dismiss] 记下锚点键，窗口期内
 * 同一键的打开请求被吞掉，三点即成开关。Back / 键盘收缩 / 退场由持有者统一收口。
 */
@Stable
internal class QuickSearchMenuState(
    private val nowMillis: () -> Long = SystemClock::uptimeMillis,
) {
    var open: OpenMenu? by mutableStateOf(null)
        private set

    val result: SearchResult? get() = (open as? OpenMenu.Result)?.result
    val history: String? get() = (open as? OpenMenu.History)?.text
    val isOpen: Boolean get() = open != null

    private var dismissed: Pair<String, Long>? = null

    fun openResult(result: SearchResult) = openUnlessJustDismissed(OpenMenu.Result(result), result.key)

    fun openHistory(text: String) = openUnlessJustDismissed(OpenMenu.History(text), historyKey(text))

    /** 用户收起菜单（点外部 / 返回 / 键盘收缩）：记锚点，吞掉同一次点击的重开。 */
    fun dismiss() {
        open?.let { dismissed = keyOf(it) to nowMillis() }
        open = null
    }

    /** 执行动作 / 退场：不记账，不需要抑制重开。 */
    fun clear() {
        open = null
    }

    private fun openUnlessJustDismissed(
        target: OpenMenu,
        key: String,
    ) {
        val last = dismissed
        dismissed = null
        val suppress =
            last != null && last.first == key &&
                nowMillis() - last.second < MenuReopenSuppressMs
        if (!suppress) open = target
    }

    private fun keyOf(menu: OpenMenu): String = when (menu) {
        is OpenMenu.Result -> menu.result.key
        is OpenMenu.History -> historyKey(menu.text)
    }

    private fun historyKey(text: String): String = "h#$text"
}
