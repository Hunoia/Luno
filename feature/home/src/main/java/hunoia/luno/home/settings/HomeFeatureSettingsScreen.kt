package hunoia.luno.home.settings

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.HomeFeatureBar
import hunoia.luno.config.model.sanitized
import hunoia.luno.core.extension.FeatureCatalog
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.home.R
import hunoia.luno.ui.component.DragReorderHandle
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.dragReorderPlacement
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.rememberDragReorderState
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.launch

/**
 * 主页「功能」区编排：选择要展示的功能卡片、拖拽排序、移除、恢复默认。
 *
 * 候选池来自各模块的 `HomeContributor`（`FeatureCatalog.homeCards()`），配置里只存卡片 id；
 * 已声明但未展示的卡就是候选。只改 [HomeFeatureBar]，主页下次组合直接按新配置渲染。
 * 允许清空（= 隐藏整区），移除没有「至少一个」的下限。
 */
@Composable
fun HomeFeatureSettingsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(
        initialValue = TuneConfig.latestAdvanced(),
    )
    val current = advanced.homeFeatureBar.sanitized()

    // 基于 DataStore 最新值做变换：连续点两个「加入」时后一次不会覆盖前一次。
    fun update(transform: (HomeFeatureBar) -> HomeFeatureBar) {
        scope.launch {
            TuneConfig.updateAdvanced { settings ->
                val next = transform(settings.homeFeatureBar.sanitized()).sanitized()
                settings.copy(homeFeatureBar = next)
            }
        }
    }

    val reorder = rememberDragReorderState(
        current = { current.items },
        onCommit = { next -> update { it.copy(items = next) } },
    )
    LaunchedEffect(current.items) { reorder.syncWithCurrent() }
    // 拖动中渲染草稿顺序；松手后草稿仍保留，等 DataStore 回流再 syncWithCurrent。
    val items = reorder.items

    val declared = FeatureCatalog.homeCards()
    val byId = declared.associateBy { it.id }
    // 模块下线后配置里会留下不再存在的卡片 id：进页面时清掉，别让它占着上限位。
    LaunchedEffect(Unit) {
        val stale = current.items.filterNot { it in byId }
        if (stale.isNotEmpty()) update { bar -> bar.copy(items = bar.items.filterNot { it in stale }) }
    }
    val assigned = current.items.toSet()
    val candidates = declared.filterNot { it.id in assigned }
    // 渲染 / 候选都按注册表过滤：清退前的这一帧也不会画空行。
    val shown = items.mapNotNull { byId[it] }

    LunoPage(
        title = stringResource(R.string.home_feature_bar_title),
        onBack = onBack,
    ) {
        list {
            section(title = stringResource(R.string.home_feature_enabled)) {
                if (shown.isEmpty()) {
                    row(
                        title = stringResource(R.string.home_feature_empty),
                        enabled = false,
                    )
                } else {
                    shown.forEachIndexed { index, card ->
                        // key 跟位置走（不绑卡片）：拖动实时换位只换内容，持有点击手势的
                        // 节点不挪窝，长按排序才不会在第一次换位时被打断（同底栏编排）。
                        customRow { shape ->
                            LunoSettingsRow(
                                title = stringResource(card.titleRes),
                                subtitle = stringResource(card.subtitleRes),
                                icon = LunoIcons.byId(card.iconId),
                                modifier = Modifier.dragReorderPlacement(reorder, index),
                                trailing = {
                                    Row {
                                        PressIconButton(
                                            onClick = {
                                                update { bar -> bar.copy(items = bar.items - card.id) }
                                            },
                                        ) {
                                            Icon(
                                                imageVector = LunoIcons.Close.vector,
                                                contentDescription = stringResource(R.string.home_feature_remove),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(RowIconSize),
                                            )
                                        }
                                        DragReorderHandle(
                                            reorder,
                                            index,
                                            stringResource(R.string.home_feature_reorder),
                                            "feature",
                                            current.items,
                                        )
                                    }
                                },
                                shape = shape,
                            )
                        }
                    }
                }
            }

            if (candidates.isNotEmpty()) {
                section(title = stringResource(R.string.home_feature_candidates)) {
                    candidates.forEach { card ->
                        row(
                            title = stringResource(card.titleRes),
                            subtitle = stringResource(card.subtitleRes),
                            icon = LunoIcons.byId(card.iconId),
                            trailing = {
                                PressTextButton(
                                    onClick = {
                                        update { bar -> bar.copy(items = bar.items + card.id) }
                                    },
                                ) {
                                    Text(stringResource(R.string.home_feature_add))
                                }
                            },
                        )
                    }
                }
            }

            section {
                row(
                    title = stringResource(R.string.home_feature_reset),
                    onClick = { update { HomeFeatureBar() } },
                )
            }
        }
    }
}
