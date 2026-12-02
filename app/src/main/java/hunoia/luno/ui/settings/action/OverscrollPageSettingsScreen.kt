package hunoia.luno.ui.settings.action

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.R
import hunoia.luno.config.model.HomeTab
import hunoia.luno.config.model.OverscrollPageRule
import hunoia.luno.config.model.ruleFor
import hunoia.luno.config.model.unreachableRequiredTabs
import hunoia.luno.config.model.withRule
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.home.contentDescriptionRes
import hunoia.luno.ui.home.toMainTab
import kotlinx.coroutines.launch

/**
 * 边缘继续滑打开页面：**每个一级页各配一对**上下目标。
 *
 * 十二个下拉（6 页 × 2 方向）塞进外观页会把那一屏拉得很长，所以单独成页：一页一段，
 * 段内两行。写回统一走 `withRule`（覆盖同页旧规则 + `sanitized()`），页面不自己维护去重逻辑。
 *
 * **必达页约束**：主页 / 设置不能因为改入口而变得打不开。选中某选项后会让必达页不可达的，
 * 该项直接置灰；存量非法编排则整体放行（否则用户没法把缺的入口补回来），只在顶部挂警告。
 */
@Composable
fun OverscrollPageSettingsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(
        initialValue = TuneConfig.latestAdvanced(),
    )
    val dock = advanced.homeDockTabs
    val settings = advanced.overscrollPage
    val unreachable = unreachableRequiredTabs(dock, settings)
    // joinToString 不是 inline，Composable 取字符串必须先在组合期算好。
    val unreachableLabels = unreachable.map { stringResource(it.toMainTab().contentDescriptionRes) }

    // 目标 = 「无」+ 六个一级页；存 HomeTab?，index 0 = null。
    val targets = listOf(null) + HomeTab.entries
    val targetLabels = targets.map { tab ->
        tab?.let { stringResource(it.toMainTab().contentDescriptionRes) }
            ?: stringResource(R.string.overscroll_page_none)
    }

    fun update(page: HomeTab, transform: (OverscrollPageRule) -> OverscrollPageRule) {
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                val next = current.overscrollPage.withRule(
                    transform(current.overscrollPage.ruleFor(page)),
                    current.homeDockTabs,
                ) ?: return@updateAdvanced current
                current.copy(overscrollPage = next)
            }
        }
    }

    /** 把候选目标套到某一方向上，用于试算「选它之后还合法吗」。 */
    fun candidate(rule: OverscrollPageRule, page: HomeTab, top: Boolean, index: Int): OverscrollPageRule =
        if (top) rule.copy(page = page, top = targets[index]) else rule.copy(page = page, bottom = targets[index])

    /**
     * 选这一项会不会让必达页失去入口。存量已非法时一律放行——此时任何修改都可能是
     * 修复动作，全灰掉反而锁死。
     */
    fun selectable(page: HomeTab, rule: OverscrollPageRule, top: Boolean, index: Int): Boolean {
        if (unreachable.isNotEmpty()) return true
        return settings.withRule(candidate(rule, page, top, index), dock) != null
    }

    LunoPage(
        title = stringResource(R.string.overscroll_page_title),
        onBack = onBack,
    ) {
        list {
            if (unreachable.isNotEmpty()) {
                section {
                    row(
                        title = stringResource(R.string.overscroll_page_unreachable),
                        subtitle = unreachableLabels.joinToString(" · "),
                        enabled = false,
                    )
                }
            }

            HomeTab.entries.forEach { page ->
                val rule = settings.ruleFor(page)
                // 有选项被锁时把副标题换成原因，免得用户以为菜单点坏了。
                val locked = unreachable.isEmpty() && targets.indices.any { index ->
                    !selectable(page, rule, top = true, index) ||
                        !selectable(page, rule, top = false, index)
                }
                val subtitle = if (locked) {
                    stringResource(R.string.overscroll_page_locked)
                } else {
                    stringResource(R.string.overscroll_page_hint)
                }
                section(title = stringResource(page.toMainTab().contentDescriptionRes)) {
                    dropdownRow(
                        title = stringResource(R.string.overscroll_page_top),
                        subtitle = subtitle,
                        options = targetLabels,
                        selectedIndex = targets.indexOf(rule.top),
                        optionEnabled = { index -> selectable(page, rule, top = true, index) },
                        onSelect = { index -> update(page) { it.copy(top = targets[index]) } },
                    )
                    dropdownRow(
                        title = stringResource(R.string.overscroll_page_bottom),
                        subtitle = subtitle,
                        options = targetLabels,
                        selectedIndex = targets.indexOf(rule.bottom),
                        optionEnabled = { index -> selectable(page, rule, top = false, index) },
                        onSelect = { index -> update(page) { it.copy(bottom = targets[index]) } },
                    )
                }
            }
        }
    }
}
