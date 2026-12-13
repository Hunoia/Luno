package hunoia.luno.gridpanel.settings.panel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.PanelDockDefaults
import hunoia.luno.config.model.PanelDockSettings
import hunoia.luno.config.model.data.ActionSettings
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.gridpanel.PanelDockCatalog
import hunoia.luno.gridpanel.PanelDockEntry
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.ui.PanelDockGlyph
import hunoia.luno.ui.component.DragReorderHandle
import hunoia.luno.ui.component.dragReorderPlacement
import hunoia.luno.ui.component.feedback.LunoIconButton
import hunoia.luno.ui.component.rememberDragReorderState
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.RowLeadingGap
import hunoia.luno.ui.theme.SheetContentTopPadding
import kotlinx.coroutines.launch

/**
 * 面板底栏配置：总开关 + 有序成员 + 可添加项。
 *
 * 成员存的是**面板引用 id**（网格面板 UUID / `single:<widgetId>`），名字与图标实时解析，
 * 所以重命名面板不用改这里，删面板由 `PanelCleaner` 一并摘成员。
 * 顺序就是 tab 顺序；上限 [PanelDockDefaults.MaxMembers]（底栏是固定宽 tab 的胶囊，不滚动）。
 */
@Composable
fun PanelDockSheet(
    settings: ActionSettings,
    onDismissRequest: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val dock = settings.panelDock
    val members = remember(settings) { PanelDockCatalog.entries(context, settings) }
    val candidates = remember(settings) { PanelDockCatalog.candidates(context, settings) }
    val remaining = candidates.filterNot { candidate -> dock.members.contains(candidate.id) }
    val scrollState = rememberScrollState()

    fun update(transform: (PanelDockSettings) -> PanelDockSettings) {
        scope.launch {
            TuneConfig.updateAction { current -> current.copy(panelDock = transform(current.panelDock)) }
        }
    }

    // 顺序即 tab 顺序：拖动手柄只改本地草稿，松手且顺序变化才落盘。
    val reorder = rememberDragReorderState(
        current = { dock.members },
        onCommit = { order -> update { it.copy(members = order) } },
    )
    LaunchedEffect(dock.members) { reorder.syncWithCurrent() }
    val membersById = remember(members) { members.associateBy { it.id } }
    val orderedMembers = reorder.items.mapNotNull { membersById[it] }

    LunoSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.panel_dock),
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(scrollState)
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(ListSpacing),
        ) {
            group {
                switchRow(
                    title = stringResource(R.string.panel_dock_enabled),
                    subtitle = stringResource(R.string.panel_dock_enabled_hint),
                    checked = dock.enabled,
                    onCheckedChange = { enabled -> update { it.copy(enabled = enabled) } },
                )
            }
            group(
                title = stringResource(
                    R.string.panel_dock_members,
                    members.size,
                    PanelDockDefaults.MaxMembers,
                ),
            ) {
                if (members.isEmpty()) {
                    row(
                        title = stringResource(R.string.panel_dock_members_empty),
                    )
                }
                orderedMembers.forEachIndexed { index, entry ->
                    // 行按位置标识（不传条目 id 作 key）：拖动实时换位只换内容，持有点击
                    // 手势的节点不挪窝，长按排序才不会在第一次换位时被打断——与动作面板
                    // 编辑页同一套写法。
                    customRow { shape ->
                        LunoSettingsRow(
                            title = entry.label,
                            leading = dockLeading(entry),
                            modifier = Modifier.dragReorderPlacement(reorder, index),
                            shape = shape,
                            trailing = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    LunoIconButton(
                                        icon = LunoIcons.Close,
                                        contentDescription = stringResource(R.string.panel_dock_remove),
                                        onClick = { update { it.withoutMember(entry.id) } },
                                    )
                                    // 拖拽手柄放最右：长按进入拖动，只改本地顺序，松手落盘。
                                    // 手势 key 用落盘配置（拖动期间不变）：提交/增删才重建
                                    // pointerInput，换位过程不重启手势。
                                    DragReorderHandle(
                                        reorder,
                                        index,
                                        stringResource(R.string.panel_dock_drag),
                                        dock.members,
                                    )
                                }
                            },
                        )
                    }
                }
            }
            group(title = stringResource(R.string.panel_dock_candidates)) {
                if (remaining.isEmpty()) {
                    row(
                        title = if (dock.canAddMore) {
                            stringResource(R.string.panel_dock_candidates_empty)
                        } else {
                            pluralStringResource(R.plurals.panel_dock_full, PanelDockDefaults.MaxMembers, PanelDockDefaults.MaxMembers)
                        },
                    )
                }
                remaining.forEach { entry ->
                    row(
                        title = entry.label,
                        leading = dockLeading(entry),
                        enabled = dock.canAddMore,
                        onClick = { update { it.withMember(entry.id) } },
                    )
                }
            }
        }
    }
}

/** 设置页行首图标：复用底栏同一份图标渲染，不另写一套。 */
private fun dockLeading(entry: PanelDockEntry): @Composable () -> Unit = {
    Row(verticalAlignment = Alignment.CenterVertically) {
        PanelDockGlyph(
            icon = entry.icon,
            size = RowIconSize,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.width(RowLeadingGap))
    }
}
