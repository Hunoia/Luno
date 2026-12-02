package hunoia.luno.ui.settings.action

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.R
import hunoia.luno.config.model.HomeTab
import hunoia.luno.config.model.OverscrollPageRule
import hunoia.luno.config.model.OverscrollPageSettings
import hunoia.luno.config.model.ruleFor
import hunoia.luno.config.model.sanitized
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.home.contentDescriptionRes
import hunoia.luno.ui.home.toMainTab
import hunoia.luno.ui.home.toHomeTab
import kotlinx.coroutines.launch

/**
 * 边缘继续滑打开页面：**每个一级页各配一对**上下目标。
 *
 * 十二个下拉（6 页 × 2 方向）塞进外观页会把那一屏拉得很长，所以单独成页：一页一段，
 * 段内两行。写回统一走 `sanitized()`（按页去重、自指清空），页面不自己维护去重逻辑。
 */
@Composable
fun OverscrollPageSettingsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(
        initialValue = TuneConfig.latestAdvanced(),
    )
    val settings = advanced.overscrollPage

    // 目标 = 「无」+ 六个一级页；存 HomeTab?，index 0 = null。
    val targets = listOf(null) + HomeTab.entries
    val targetLabels = targets.map { tab ->
        tab?.let { stringResource(it.toMainTab().contentDescriptionRes) }
            ?: stringResource(R.string.overscroll_page_none)
    }

    fun update(page: HomeTab, transform: (OverscrollPageRule) -> OverscrollPageRule) {
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                val next = current.overscrollPage.rules
                    .filterNot { it.page == page }
                    .let { others ->
                        others + transform(current.overscrollPage.ruleFor(page))
                    }
                current.copy(
                    overscrollPage = OverscrollPageSettings(rules = next).sanitized(),
                )
            }
        }
    }

    LunoPage(
        title = stringResource(R.string.overscroll_page_title),
        onBack = onBack,
    ) {
        list {
            HomeTab.entries.forEach { page ->
                val rule = settings.ruleFor(page)
                section(title = stringResource(page.toMainTab().contentDescriptionRes)) {
                    dropdownRow(
                        title = stringResource(R.string.overscroll_page_top),
                        subtitle = stringResource(R.string.overscroll_page_hint),
                        options = targetLabels,
                        selectedIndex = targets.indexOf(rule.top),
                        onSelect = { index -> update(page) { it.copy(top = targets[index]) } },
                    )
                    dropdownRow(
                        title = stringResource(R.string.overscroll_page_bottom),
                        subtitle = stringResource(R.string.overscroll_page_hint),
                        options = targetLabels,
                        selectedIndex = targets.indexOf(rule.bottom),
                        onSelect = { index -> update(page) { it.copy(bottom = targets[index]) } },
                    )
                }
            }
        }
    }
}
