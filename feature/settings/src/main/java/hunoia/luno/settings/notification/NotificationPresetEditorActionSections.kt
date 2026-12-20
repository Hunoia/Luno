@file:Suppress("NOTHING_TO_INLINE")

package hunoia.luno.settings.notification

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.notification.NotificationAggregationStyle
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.settings.R
import hunoia.luno.ui.component.menu.PlaceholderMenuButton
import hunoia.luno.ui.component.page.LunoPageListScope
import hunoia.luno.ui.component.row.LunoCardInput

@Composable
internal inline fun LunoPageListScope.presetActionsSection(
    state: NotificationPresetEditorState,
    placeholders: List<NotificationPlaceholder>,
) {
    val style = state.style
    section(
        title = stringResource(R.string.notification_actions_group),
        subtitle = stringResource(R.string.notification_actions_group_hint),
    ) {
        notificationActionSlotRows(
            style = style,
            onWrite = state::write,
            onPickIcon = { state.iconTarget = it },
            onPickColor = { state.colorTarget = it },
            placeholders = placeholders,
            templateInsert = state.templateInsert,
            onRequestInsert = state::requestInsert,
            onConsumeInsert = state::consumeInsert,
        )
        switchRow(
            title = stringResource(R.string.notification_actions_collapse_default),
            subtitle = stringResource(R.string.notification_actions_collapse_default_hint),
            checked = style.actions.defaultCollapseOnClick,
            onCheckedChange = { checked ->
                state.write { it.copy(actions = it.actions.copy(defaultCollapseOnClick = checked)) }
            },
        )
    }
}

@Composable
internal inline fun LunoPageListScope.presetPresetActionsSection(state: NotificationPresetEditorState) {
    val style = state.style
    section(
        title = stringResource(R.string.notification_preset_actions_group),
        subtitle = stringResource(R.string.notification_preset_actions_group_hint),
    ) {
        notificationPresetActionRows(
            style = style,
            onWrite = state::write,
            onPickIcon = { state.iconTarget = it },
        )
    }
}

@Composable
internal inline fun LunoPageListScope.presetAggregationSection(state: NotificationPresetEditorState) {
    val style = state.style
    section(title = stringResource(R.string.notification_aggregation_group)) {
        dropdownRow(
            title = stringResource(R.string.notification_aggregation_from),
            subtitle = stringResource(R.string.notification_aggregation_from_hint),
            options = NotificationAggregationStyle.FROM_OPTIONS.map {
                if (it == 0) {
                    stringResource(R.string.notification_aggregation_off)
                } else {
                    pluralStringResource(R.plurals.notification_aggregation_from_value, it, it)
                }
            },
            selectedIndex = NotificationAggregationStyle.FROM_OPTIONS
                .indexOf(style.aggregation.from).coerceAtLeast(0),
            onSelect = { index ->
                state.write {
                    it.copy(
                        aggregation = it.aggregation.copy(
                            from = NotificationAggregationStyle.FROM_OPTIONS[index],
                        ),
                    )
                }
            },
        )
        if (style.aggregation.from > 0) {
            item { shape ->
                LunoCardInput(
                    value = style.aggregation.summaryTitleTemplate,
                    onValueChange = { value ->
                        state.write { it.copy(aggregation = it.aggregation.copy(summaryTitleTemplate = value)) }
                    },
                    label = stringResource(R.string.notification_aggregation_title),
                    placeholder = stringResource(R.string.notification_aggregation_title_placeholder),
                    supportingText = stringResource(R.string.notification_aggregation_placeholder_hint),
                    singleLine = true,
                    shape = shape,
                    trailing = {
                        PlaceholderMenuButton(aggregationPlaceholders) {
                            state.requestInsert("aggregation_title", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("aggregation_title"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
            }
            item { shape ->
                LunoCardInput(
                    value = style.aggregation.summaryTextTemplate,
                    onValueChange = { value ->
                        state.write { it.copy(aggregation = it.aggregation.copy(summaryTextTemplate = value)) }
                    },
                    label = stringResource(R.string.notification_aggregation_text),
                    placeholder = stringResource(R.string.notification_aggregation_text_placeholder),
                    supportingText = stringResource(R.string.notification_aggregation_placeholder_hint),
                    singleLine = true,
                    shape = shape,
                    trailing = {
                        PlaceholderMenuButton(aggregationPlaceholders) {
                            state.requestInsert("aggregation_text", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("aggregation_text"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
            }
        }
    }
}
