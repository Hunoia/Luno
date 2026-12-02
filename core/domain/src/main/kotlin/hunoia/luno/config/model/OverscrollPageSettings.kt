package hunoia.luno.config.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 某一级页的「边缘继续滑」规则。
 *
 * `null` = 该方向不接管。目标复用 [HomeTab]（与默认主页、底栏编排同一套落盘枚举），
 * 只表达「打开哪个一级页」，不携带触发条件 —— 阈值与手势判定在 UI 层（ui-guidelines §3.2）。
 */
@Serializable
@Keep
data class OverscrollPageRule(
    /** 规则所属的一级页（触发源）。 */
    val page: HomeTab = HomeTab.Home,
    /** 在这一页滑到顶部后继续下滑打开的一级页。 */
    val top: HomeTab? = null,
    /** 在这一页滑到底部后继续上滑打开的一级页。 */
    val bottom: HomeTab? = null,
)

/**
 * 边缘继续滑打开页面：**每个一级页各配一对**目标，不是全局一对。
 *
 * 用 `List` 而不是 `Map<HomeTab, …>`：与 [HomeDockTabs] 同一套写法，也不踩 JSON 枚举键的坑。
 * 空列表 = 全部不接管，旧配置与旧备份缺键时行为完全不变。
 */
@Serializable
@Keep
data class OverscrollPageSettings(
    val rules: List<OverscrollPageRule> = emptyList(),
)

/** 取某一级页的规则；没配过就是「两个方向都不接管」。 */
fun OverscrollPageSettings.ruleFor(page: HomeTab): OverscrollPageRule =
    rules.firstOrNull { it.page == page } ?: OverscrollPageRule(page = page)

/**
 * 解析前兜底：按 [OverscrollPageRule.page] 去重（先出现者胜），自指规则（目标就是本页）
 * 清成 `null`，两个方向都为空的规则丢弃。
 *
 * 配置可能来自手改、旧备份或降级安装，不能在数据类 `init` 里 `require`；读侧统一过这里。
 */
fun OverscrollPageSettings.sanitized(): OverscrollPageSettings {
    val seen = LinkedHashSet<HomeTab>()
    val cleaned = rules.mapNotNull { rule ->
        if (!seen.add(rule.page)) return@mapNotNull null
        val top = rule.top?.takeIf { it != rule.page }
        val bottom = rule.bottom?.takeIf { it != rule.page }
        if (top == null && bottom == null) {
            null
        } else {
            rule.copy(top = top, bottom = bottom)
        }
    }
    return OverscrollPageSettings(rules = cleaned)
}
