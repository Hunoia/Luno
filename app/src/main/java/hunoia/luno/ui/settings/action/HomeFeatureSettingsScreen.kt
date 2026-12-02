package hunoia.luno.ui.settings.action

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
import hunoia.luno.R
import hunoia.luno.config.model.HomeFeature
import hunoia.luno.config.model.HomeFeatureBar
import hunoia.luno.config.model.sanitized
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.DragReorderHandle
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.dragReorderPlacement
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.rememberDragReorderState
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.home.spec
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.launch

/**
 * 主页「特色功能」区编排：选择要展示的功能卡片、拖拽排序、移除、恢复默认。
 *
 * 只改 [HomeFeatureBar]，主页下次组合直接按新配置渲染；这里不缓存运行态。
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

    val assigned = current.items.toSet()
    val candidates = HomeFeature.entries.filterNot { it in assigned }

    LunoPage(
        title = stringResource(R.string.home_feature_bar_title),
        onBack = onBack,
    ) {
        list {
            section(title = stringResource(R.string.home_feature_enabled)) {
                if (items.isEmpty()) {
                    row(
                        title = stringResource(R.string.home_feature_empty),
                        enabled = false,
                    )
                } else {
                    items.forEachIndexed { index, feature ->
                        val spec = feature.spec()
                        // key 跟位置走（不绑 feature）：拖动实时换位只换内容，持有点击手势的
                        // 节点不挪窝，长按排序才不会在第一次换位时被打断（同底栏编排）。
                        customRow { shape ->
                            LunoSettingsRow(
                                title = stringResource(spec.titleRes),
                                subtitle = stringResource(spec.subtitleRes),
                                icon = spec.icon,
                                modifier = Modifier.dragReorderPlacement(reorder, index),
                                trailing = {
                                    Row {
                                        PressIconButton(
                                            onClick = {
                                                update { bar -> bar.copy(items = bar.items - feature) }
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
                    candidates.forEach { feature ->
                        val spec = feature.spec()
                        row(
                            title = stringResource(spec.titleRes),
                            subtitle = stringResource(spec.subtitleRes),
                            icon = spec.icon,
                            trailing = {
                                PressTextButton(
                                    onClick = {
                                        update { bar -> bar.copy(items = bar.items + feature) }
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
