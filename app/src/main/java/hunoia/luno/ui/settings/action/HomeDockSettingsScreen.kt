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
import hunoia.luno.config.model.HomeDockTabs
import hunoia.luno.config.model.HomeTab
import hunoia.luno.config.model.sanitized
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.DragReorderHandle
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.PressTextButton
import hunoia.luno.ui.component.dragReorderPlacement
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.rememberDragReorderState
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.home.contentDescriptionRes
import hunoia.luno.ui.home.toMainTab
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.launch

/**
 * 主页底栏编排：左组 / 中组各 0–3 个一级页，组内拖拽排序，未分配池按「左组 / 中组」加入。
 *
 * 只改 `AdvancedSettings.homeDockTabs`，主页下次组合直接用新 plan；这里不缓存运行态。
 */
@Composable
fun HomeDockSettingsScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(
        initialValue = TuneConfig.latestAdvanced(),
    )
    val current = advanced.homeDockTabs.sanitized()

    // 基于 DataStore 里的最新值做变换：连续点两个「加入」时，后一次不会覆盖前一次。
    fun update(transform: (HomeDockTabs) -> HomeDockTabs) {
        scope.launch {
            TuneConfig.updateAdvanced { settings ->
                val next = transform(settings.homeDockTabs.sanitized()).sanitized()
                settings.copy(homeDockTabs = next)
            }
        }
    }

    val leftReorder = rememberDragReorderState(
        current = { current.left },
        onCommit = { next -> update { it.copy(left = next) } },
    )
    val rightReorder = rememberDragReorderState(
        current = { current.right },
        onCommit = { next -> update { it.copy(right = next) } },
    )
    LaunchedEffect(current.left) { leftReorder.syncWithCurrent() }
    LaunchedEffect(current.right) { rightReorder.syncWithCurrent() }
    // 拖动中渲染草稿顺序；松手后草稿仍然保留，等 DataStore 回流再 syncWithCurrent。
    val leftItems = leftReorder.items
    val rightItems = rightReorder.items

    val assigned = (current.left + current.right).toSet()
    val unassigned = HomeTab.entries.filterNot { it in assigned }
    val total = current.left.size + current.right.size
    val canRemove = total > 1

    LunoPage(
        title = stringResource(R.string.dock_arrangement_title),
        onBack = onBack,
    ) {
        list {
            section(
                title = stringResource(R.string.dock_group_left),
                subtitle = stringResource(R.string.dock_max_three),
            ) {
                if (leftItems.isEmpty()) {
                    row(
                        title = stringResource(R.string.dock_group_empty),
                        enabled = false,
                    )
                } else {
                    leftItems.forEachIndexed { index, homeTab ->
                        val tab = homeTab.toMainTab()
                        // 行按位置标识（不传条目 id 作 key）：拖动实时换位只换内容，持有点击
                        // 手势的节点不挪窝，长按排序才不会在第一次换位时被打断——与动作面板
                        // 编辑页 / 面板底栏同一套写法。
                        customRow { shape ->
                            LunoSettingsRow(
                                title = stringResource(tab.contentDescriptionRes),
                                subtitle = if (homeTab == advanced.homeTab) {
                                    stringResource(R.string.dock_default_badge)
                                } else {
                                    ""
                                },
                                icon = tab.icon,
                                modifier = Modifier.dragReorderPlacement(leftReorder, index),
                                trailing = {
                                    Row {
                                        PressIconButton(
                                            onClick = {
                                                update { tabs ->
                                                    if (tabs.left.size + tabs.right.size <= 1) {
                                                        tabs
                                                    } else {
                                                        tabs.copy(left = tabs.left - homeTab)
                                                    }
                                                }
                                            },
                                            enabled = canRemove,
                                        ) {
                                            Icon(
                                                imageVector = LunoIcons.Close.vector,
                                                contentDescription = stringResource(R.string.dock_remove),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(RowIconSize),
                                            )
                                        }
                                        DragReorderHandle(
                                            leftReorder,
                                            index,
                                            stringResource(R.string.dock_reorder),
                                            "left",
                                            current.left,
                                        )
                                    }
                                },
                                shape = shape,
                            )
                        }
                    }
                }
            }

            section(
                title = stringResource(R.string.dock_group_right),
                subtitle = stringResource(R.string.dock_max_three),
            ) {
                if (rightItems.isEmpty()) {
                    row(
                        title = stringResource(R.string.dock_group_empty),
                        enabled = false,
                    )
                } else {
                    rightItems.forEachIndexed { index, homeTab ->
                        val tab = homeTab.toMainTab()
                        // 同上：key 必须跟位置走，不能绑条目 id。
                        customRow { shape ->
                            LunoSettingsRow(
                                title = stringResource(tab.contentDescriptionRes),
                                subtitle = if (homeTab == advanced.homeTab) {
                                    stringResource(R.string.dock_default_badge)
                                } else {
                                    ""
                                },
                                icon = tab.icon,
                                modifier = Modifier.dragReorderPlacement(rightReorder, index),
                                trailing = {
                                    Row {
                                        PressIconButton(
                                            onClick = {
                                                update { tabs ->
                                                    if (tabs.left.size + tabs.right.size <= 1) {
                                                        tabs
                                                    } else {
                                                        tabs.copy(right = tabs.right - homeTab)
                                                    }
                                                }
                                            },
                                            enabled = canRemove,
                                        ) {
                                            Icon(
                                                imageVector = LunoIcons.Close.vector,
                                                contentDescription = stringResource(R.string.dock_remove),
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(RowIconSize),
                                            )
                                        }
                                        DragReorderHandle(
                                            rightReorder,
                                            index,
                                            stringResource(R.string.dock_reorder),
                                            "right",
                                            current.right,
                                        )
                                    }
                                },
                                shape = shape,
                            )
                        }
                    }
                }
            }

            if (unassigned.isNotEmpty()) {
                section(
                    title = stringResource(R.string.dock_unassigned),
                    subtitle = if (total <= 1) {
                        stringResource(R.string.dock_at_least_one)
                    } else {
                        stringResource(R.string.dock_unassigned_hint)
                    },
                ) {
                    unassigned.forEach { homeTab ->
                        val tab = homeTab.toMainTab()
                        row(
                            title = stringResource(tab.contentDescriptionRes),
                            subtitle = if (homeTab == advanced.homeTab) {
                                stringResource(R.string.dock_unassigned_home_hint)
                            } else {
                                ""
                            },
                            icon = tab.icon,
                            trailing = {
                                Row {
                                    PressTextButton(
                                        onClick = {
                                            update { tabs ->
                                                if (tabs.left.size >= 3) {
                                                    tabs
                                                } else {
                                                    tabs.copy(left = tabs.left + homeTab)
                                                }
                                            }
                                        },
                                        enabled = current.left.size < 3,
                                    ) {
                                        Text(stringResource(R.string.dock_add_to_left))
                                    }
                                    PressTextButton(
                                        onClick = {
                                            update { tabs ->
                                                if (tabs.right.size >= 3) {
                                                    tabs
                                                } else {
                                                    tabs.copy(right = tabs.right + homeTab)
                                                }
                                            }
                                        },
                                        enabled = current.right.size < 3,
                                    ) {
                                        Text(stringResource(R.string.dock_add_to_right))
                                    }
                                }
                            },
                        )
                    }
                }
            }

            section {
                row(
                    title = stringResource(R.string.dock_reset_default),
                    onClick = { update { HomeDockTabs() } },
                )
            }
        }
    }
}
