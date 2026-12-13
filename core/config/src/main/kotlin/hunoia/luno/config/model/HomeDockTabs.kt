package hunoia.luno.config.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 主页底栏两组的页面编排。
 *
 * 每组 0–3 个一级页，同一页只能归属一组，两组合计至少 1 个。默认值就是原先写死的
 * 左组（主页 / 动作库 / 设置）与中组（习惯 / 待办 / 记录），旧配置与旧备份缺键时保持原行为。
 */
@Serializable
@Keep
data class HomeDockTabs(
    val left: List<HomeTab> = DEFAULT_LEFT,
    val right: List<HomeTab> = DEFAULT_RIGHT,
) {
    companion object {
        val DEFAULT_LEFT = listOf(HomeTab.Home, HomeTab.ActionLibrary, HomeTab.Settings)
        val DEFAULT_RIGHT = listOf(HomeTab.Ledger, HomeTab.Todos, HomeTab.Records)
    }
}

private const val MaxTabsPerGroup = 3

/**
 * 解析前兜底：每组截到 3 个、跨组去重（保留先出现的），两组都空时回默认分组。
 *
 * 配置可能来自手改、旧备份或降级安装，不能在数据类 `init` 里 `require`；读侧统一过这里。
 */
fun HomeDockTabs.sanitized(): HomeDockTabs {
    val seen = LinkedHashSet<HomeTab>()
    fun clean(tabs: List<HomeTab>): List<HomeTab> = tabs.take(MaxTabsPerGroup).filter { seen.add(it) }

    val left = clean(left)
    val right = clean(right)
    if (left.isEmpty() && right.isEmpty()) return HomeDockTabs()
    return HomeDockTabs(left = left, right = right)
}
