@file:Suppress("NOTHING_TO_INLINE")

package hunoia.luno.settings.notification

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.notification.IslandProgressPlacement
import hunoia.luno.config.model.notification.NotificationBadgeIconStyle
import hunoia.luno.config.model.notification.NotificationMode
import hunoia.luno.config.model.notification.NotificationShadeStyle
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.settings.R
import hunoia.luno.ui.component.menu.PlaceholderMenuButton
import hunoia.luno.ui.component.page.LunoPageListScope
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.RowIconSize

@Composable
internal inline fun LunoPageListScope.presetNameSection(
    state: NotificationPresetEditorState,
    usage: List<String>,
) {
    val style = state.style
    section(title = stringResource(R.string.notification_preset_name)) {
        inputRow(
            label = stringResource(R.string.notification_preset_name_label),
            value = state.draft.name,
            onValueChange = { state.rename(it) },
            placeholder = stringResource(R.string.notification_preset_name_placeholder),
        )
        row(
            title = stringResource(R.string.notification_preset_usage),
            subtitle = if (usage.isEmpty()) {
                stringResource(R.string.notification_preset_usage_none)
            } else {
                pluralStringResource(R.plurals.notification_preset_usage_value, usage.size, usage.size, usage.joinToString(" · "))
            },
        )
    }
}

@Composable
internal inline fun LunoPageListScope.presetModeSection(state: NotificationPresetEditorState) {
    val style = state.style
    section(title = stringResource(R.string.notification_display_mode_group)) {
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_display_mode_row),
                options = listOf(
                    stringResource(R.string.notification_display_mode_standard),
                    stringResource(R.string.notification_display_mode_live),
                    stringResource(R.string.notification_display_mode_island),
                    stringResource(R.string.notification_display_mode_toast),
                ),
                selectedIndex = style.mode.ordinal,
                shape = shape,
                onSelect = { index ->
                    state.write { it.copy(mode = NotificationMode.entries[index]) }
                },
            )
        }
        if (style.usesToast) {
            item { shape ->
                CompactChoiceBlock(
                    title = stringResource(R.string.notification_toast_seconds),
                    options = NotificationStyle.TOAST_SECONDS_OPTIONS.map {
                        stringResource(R.string.notification_toast_seconds_value, it)
                    },
                    selectedIndex = NotificationStyle.TOAST_SECONDS_OPTIONS
                        .indexOf(style.toastSeconds).coerceAtLeast(0),
                    shape = shape,
                    onSelect = { index ->
                        state.write {
                            it.copy(toastSeconds = NotificationStyle.TOAST_SECONDS_OPTIONS[index])
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal inline fun LunoPageListScope.presetIconSection(state: NotificationPresetEditorState) {
    val style = state.style
    section(title = stringResource(R.string.notification_style_icon_group)) {
        row(
            title = stringResource(R.string.notification_style_icon_row),
            subtitle = if (style.icon.isNullOrBlank()) {
                stringResource(R.string.notification_style_icon_default)
            } else {
                stringResource(R.string.notification_style_icon_custom)
            },
            leading = {
                NotificationIconBadge(
                    iconKey = style.icon,
                    iconPath = style.iconPath,
                    size = RowIconSize,
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            },
            onClick = { state.iconTarget = NotificationIconTarget.Preset },
        )
        if (!style.icon.isNullOrBlank()) {
            row(
                title = stringResource(R.string.notification_style_icon_reset),
                icon = LunoIcons.Refresh,
                onClick = { state.resetPresetIcon() },
            )
        }
    }
}

@Composable
internal inline fun LunoPageListScope.presetTemplateSection(
    state: NotificationPresetEditorState,
    placeholders: List<NotificationPlaceholder>,
) {
    val style = state.style
    section(
        title = stringResource(R.string.notification_style_template_group),
        subtitle = stringResource(R.string.notification_style_template_hint),
    ) {
        val titleMark = if (state.previewField == IslandPreviewField.Title) "▶ " else ""
        val textMark = if (state.previewField == IslandPreviewField.Subtitle) "▶ " else ""
        val capsuleMark = if (state.previewField == IslandPreviewField.Capsule) "▶ " else ""
        val noPlaceholdersNote = if (placeholders.isEmpty()) {
            stringResource(R.string.notification_style_template_no_placeholders)
        } else {
            ""
        }
        item { shape ->
            LunoCardInput(
                value = style.titleTemplate,
                onValueChange = { value -> state.write { it.copy(titleTemplate = value) } },
                label = stringResource(R.string.notification_style_template_title),
                placeholder = stringResource(R.string.notification_style_template_title_placeholder),
                supportingText = titleMark + noPlaceholdersNote,
                singleLine = true,
                shape = shape,
                trailing = {
                    PlaceholderMenuButton(placeholders) {
                        state.requestInsert("title", it.templateToken)
                    }
                },
                insertRequest = state.insertRequest("title"),
                onInsertRequestConsumed = state::consumeInsert,
            )
        }
        item { shape ->
            LunoCardInput(
                value = style.textTemplate,
                onValueChange = { value -> state.write { it.copy(textTemplate = value) } },
                label = stringResource(R.string.notification_style_template_text),
                placeholder = stringResource(R.string.notification_style_template_text_placeholder),
                supportingText = textMark + noPlaceholdersNote,
                singleLine = false,
                minLines = 2,
                shape = shape,
                trailing = {
                    PlaceholderMenuButton(placeholders) {
                        state.requestInsert("text", it.templateToken)
                    }
                },
                insertRequest = state.insertRequest("text"),
                onInsertRequestConsumed = state::consumeInsert,
            )
        }
        if (style.usesCapsule) {
            item { shape ->
                LunoCardInput(
                    value = style.capsuleTemplate,
                    onValueChange = { value -> state.write { it.copy(capsuleTemplate = value) } },
                    label = stringResource(R.string.notification_style_template_capsule),
                    placeholder = stringResource(R.string.notification_style_template_capsule_placeholder),
                    supportingText = capsuleMark + noPlaceholdersNote,
                    singleLine = true,
                    shape = shape,
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("capsule", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("capsule"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
            }
            dropdownRow(
                title = stringResource(R.string.notification_style_capsule_chars),
                subtitle = stringResource(R.string.notification_style_capsule_chars_hint),
                options = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS.map { chars ->
                    when {
                        chars == null -> stringResource(R.string.notification_style_capsule_chars_default)
                        chars <= 0 -> stringResource(R.string.notification_style_capsule_chars_none)
                        else -> pluralStringResource(R.plurals.notification_style_capsule_chars_value, chars, chars)
                    }
                },
                selectedIndex = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS
                    .indexOf(style.capsuleMaxChars).coerceAtLeast(0),
                onSelect = { index ->
                    state.write {
                        it.copy(
                            capsuleMaxChars = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS[index],
                        )
                    }
                },
            )
        }
    }
}

@Composable
internal inline fun LunoPageListScope.presetBehaviorSection(
    state: NotificationPresetEditorState,
    placeholders: List<NotificationPlaceholder>,
) {
    val style = state.style
    section(title = stringResource(R.string.notification_display_behavior_group)) {
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_display_timeout),
                options = NotificationStyle.TIMEOUT_SECONDS_OPTIONS.map {
                    when (it) {
                        0 -> stringResource(R.string.notification_display_timeout_none)
                        300 -> stringResource(R.string.notification_display_timeout_5m)
                        1800 -> stringResource(R.string.notification_display_timeout_30m)
                        else -> stringResource(R.string.notification_display_timeout_1h)
                    }
                },
                selectedIndex = NotificationStyle.TIMEOUT_SECONDS_OPTIONS
                    .indexOf(style.timeoutSeconds).coerceAtLeast(0),
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(timeoutSeconds = NotificationStyle.TIMEOUT_SECONDS_OPTIONS[index])
                    }
                },
            )
        }
        item { shape ->
            CompactToggleBlock(
                shape = shape,
                items = listOf(
                    CompactToggle(
                        title = stringResource(R.string.notification_shade_large_icon),
                        checked = style.shade.largeIcon,
                        onCheckedChange = { checked ->
                            state.write { it.copy(shade = it.shade.copy(largeIcon = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.notification_shade_colorized),
                        checked = style.shade.colorized,
                        onCheckedChange = { checked ->
                            state.write { it.copy(shade = it.shade.copy(colorized = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.notification_shade_local_only),
                        checked = style.shade.localOnly,
                        onCheckedChange = { checked ->
                            state.write { it.copy(shade = it.shade.copy(localOnly = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.notification_shade_timestamp),
                        checked = style.shade.showTimestamp,
                        onCheckedChange = { checked ->
                            state.write { it.copy(shade = it.shade.copy(showTimestamp = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.notification_shade_open_on_click),
                        checked = style.shade.openOnClick,
                        onCheckedChange = { checked ->
                            state.write { it.copy(shade = it.shade.copy(openOnClick = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.notification_shade_alert_once),
                        checked = style.shade.alertOnce,
                        onCheckedChange = { checked ->
                            state.write { it.copy(shade = it.shade.copy(alertOnce = checked)) }
                        },
                    ),
                ),
            )
        }
        row(
            title = stringResource(R.string.notification_shade_color),
            subtitle = style.shade.color?.let {
                stringResource(R.string.notification_shade_color_value, it)
            } ?: stringResource(R.string.notification_shade_color_follow),
            onClick = { state.colorTarget = NotificationColorTarget.Shade },
        )
        if (style.shade.color != null) {
            row(
                title = stringResource(R.string.notification_shade_color_reset),
                icon = LunoIcons.Refresh,
                onClick = { state.write { it.copy(shade = it.shade.copy(color = null)) } },
            )
        }
        item { shape ->
            LunoCardInput(
                value = style.shade.subTextTemplate,
                onValueChange = { value ->
                    state.write { it.copy(shade = it.shade.copy(subTextTemplate = value)) }
                },
                label = stringResource(R.string.notification_shade_sub_text),
                placeholder = stringResource(R.string.notification_shade_sub_text_placeholder),
                singleLine = true,
                shape = shape,
                trailing = {
                    PlaceholderMenuButton(placeholders) {
                        state.requestInsert("shade_sub_text", it.templateToken)
                    }
                },
                insertRequest = state.insertRequest("shade_sub_text"),
                onInsertRequestConsumed = state::consumeInsert,
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_shade_number),
                options = NotificationShadeStyle.NUMBER_OPTIONS.map { number ->
                    if (number == null) {
                        stringResource(R.string.notification_shade_number_none)
                    } else {
                        number.toString()
                    }
                },
                selectedIndex = NotificationShadeStyle.NUMBER_OPTIONS
                    .indexOf(style.shade.number).coerceAtLeast(0),
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            shade = it.shade.copy(
                                number = NotificationShadeStyle.NUMBER_OPTIONS[index],
                            ),
                        )
                    }
                },
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_shade_badge_icon),
                options = listOf(
                    stringResource(R.string.notification_shade_follow),
                    stringResource(R.string.notification_shade_badge_default),
                    stringResource(R.string.notification_shade_badge_small),
                    stringResource(R.string.notification_shade_badge_large),
                ),
                selectedIndex = when (style.shade.badgeIcon) {
                    null -> 0
                    NotificationBadgeIconStyle.DEFAULT -> 1
                    NotificationBadgeIconStyle.SMALL -> 2
                    NotificationBadgeIconStyle.LARGE -> 3
                },
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            shade = it.shade.copy(
                                badgeIcon = when (index) {
                                    1 -> NotificationBadgeIconStyle.DEFAULT
                                    2 -> NotificationBadgeIconStyle.SMALL
                                    3 -> NotificationBadgeIconStyle.LARGE
                                    else -> null
                                },
                            ),
                        )
                    }
                },
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_shade_visibility),
                options = listOf(
                    stringResource(R.string.notification_shade_follow),
                    stringResource(R.string.notification_shade_visibility_public),
                    stringResource(R.string.notification_shade_visibility_private),
                    stringResource(R.string.notification_shade_visibility_secret),
                ),
                selectedIndex = when (style.shade.visibility) {
                    null -> 0
                    hunoia.luno.core.domain.NotificationVisibility.PUBLIC -> 1
                    hunoia.luno.core.domain.NotificationVisibility.PRIVATE -> 2
                    hunoia.luno.core.domain.NotificationVisibility.SECRET -> 3
                },
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            shade = it.shade.copy(
                                visibility = when (index) {
                                    1 -> hunoia.luno.core.domain.NotificationVisibility.PUBLIC
                                    2 -> hunoia.luno.core.domain.NotificationVisibility.PRIVATE
                                    3 -> hunoia.luno.core.domain.NotificationVisibility.SECRET
                                    else -> null
                                },
                            ),
                        )
                    }
                },
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_shade_category),
                options = listOf(
                    stringResource(R.string.notification_shade_follow),
                    stringResource(R.string.notification_shade_category_reminder),
                    stringResource(R.string.notification_shade_category_error),
                    stringResource(R.string.notification_shade_category_status),
                    stringResource(R.string.notification_shade_category_progress),
                    stringResource(R.string.notification_shade_category_service),
                    stringResource(R.string.notification_shade_category_message),
                ),
                selectedIndex = when (style.shade.category) {
                    null -> 0
                    hunoia.luno.core.domain.NotificationCategory.REMINDER -> 1
                    hunoia.luno.core.domain.NotificationCategory.ERROR -> 2
                    hunoia.luno.core.domain.NotificationCategory.STATUS -> 3
                    hunoia.luno.core.domain.NotificationCategory.PROGRESS -> 4
                    hunoia.luno.core.domain.NotificationCategory.SERVICE -> 5
                    hunoia.luno.core.domain.NotificationCategory.MESSAGE -> 6
                },
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            shade = it.shade.copy(
                                category = when (index) {
                                    1 -> hunoia.luno.core.domain.NotificationCategory.REMINDER
                                    2 -> hunoia.luno.core.domain.NotificationCategory.ERROR
                                    3 -> hunoia.luno.core.domain.NotificationCategory.STATUS
                                    4 -> hunoia.luno.core.domain.NotificationCategory.PROGRESS
                                    5 -> hunoia.luno.core.domain.NotificationCategory.SERVICE
                                    6 -> hunoia.luno.core.domain.NotificationCategory.MESSAGE
                                    else -> null
                                },
                            ),
                        )
                    }
                },
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_shade_silent),
                options = listOf(
                    stringResource(R.string.notification_shade_follow),
                    stringResource(R.string.notification_shade_silent_on),
                    stringResource(R.string.notification_shade_silent_off),
                ),
                selectedIndex = when (style.shade.silent) {
                    null -> 0
                    true -> 1
                    false -> 2
                },
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            shade = it.shade.copy(
                                silent = when (index) {
                                    1 -> true
                                    2 -> false
                                    else -> null
                                },
                            ),
                        )
                    }
                },
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_display_progress_dismiss),
                options = NotificationStyle.PROGRESS_DISMISS_SECONDS_OPTIONS.map {
                    if (it == 0) {
                        stringResource(R.string.notification_display_progress_dismiss_none)
                    } else {
                        stringResource(R.string.notification_display_progress_dismiss_value, it)
                    }
                },
                selectedIndex = NotificationStyle.PROGRESS_DISMISS_SECONDS_OPTIONS
                    .indexOf(style.progressDismissSeconds).coerceAtLeast(0),
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            progressDismissSeconds = NotificationStyle.PROGRESS_DISMISS_SECONDS_OPTIONS[index],
                        )
                    }
                },
            )
        }
    }
}

@Composable
internal inline fun LunoPageListScope.presetProgressSection(state: NotificationPresetEditorState) {
    val style = state.style
    section(title = stringResource(R.string.notification_display_progress_group)) {
        dropdownRow(
            title = stringResource(R.string.notification_display_progress_dismiss),
            subtitle = stringResource(R.string.notification_display_progress_dismiss_hint),
            options = NotificationStyle.PROGRESS_DISMISS_SECONDS_OPTIONS.map {
                if (it == 0) {
                    stringResource(R.string.notification_display_progress_dismiss_none)
                } else {
                    stringResource(R.string.notification_display_progress_dismiss_value, it)
                }
            },
            selectedIndex = NotificationStyle.PROGRESS_DISMISS_SECONDS_OPTIONS
                .indexOf(style.progressDismissSeconds).coerceAtLeast(0),
            onSelect = { index ->
                state.write {
                    it.copy(
                        progressDismissSeconds =
                        NotificationStyle.PROGRESS_DISMISS_SECONDS_OPTIONS[index],
                    )
                }
            },
        )
        if (style.usesIsland) {
            dropdownRow(
                title = stringResource(R.string.notification_island_progress_placement),
                subtitle = stringResource(R.string.notification_island_progress_placement_hint),
                options = listOf(
                    stringResource(R.string.notification_island_progress_placement_top),
                    stringResource(R.string.notification_island_progress_placement_big_area),
                ),
                selectedIndex = style.island.progress.placement.ordinal,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            island = it.island.copy(
                                progress = it.island.progress.copy(
                                    placement = IslandProgressPlacement.entries[index],
                                ),
                            ),
                        )
                    }
                },
            )
            if (style.island.progress.placement == IslandProgressPlacement.BIG_AREA) {
                colorRow(
                    title = stringResource(R.string.notification_island_progress_reach_color),
                    color = style.island.progress.reachColor,
                    onClick = { state.colorTarget = NotificationColorTarget.ProgressReach },
                    onReset = {
                        state.write {
                            it.copy(
                                island = it.island.copy(
                                    progress = it.island.progress.copy(reachColor = null),
                                ),
                            )
                        }
                    },
                )
                colorRow(
                    title = stringResource(R.string.notification_island_progress_unreach_color),
                    color = style.island.progress.unreachColor,
                    onClick = { state.colorTarget = NotificationColorTarget.ProgressUnreach },
                    onReset = {
                        state.write {
                            it.copy(
                                island = it.island.copy(
                                    progress = it.island.progress.copy(unreachColor = null),
                                ),
                            )
                        }
                    },
                )
                inputRow(
                    label = stringResource(R.string.notification_island_progress_front_title),
                    value = style.island.progress.frontTitle,
                    onValueChange = { value ->
                        state.write {
                            it.copy(
                                island = it.island.copy(
                                    progress = it.island.progress.copy(frontTitle = value),
                                ),
                            )
                        }
                    },
                    placeholder = stringResource(R.string.notification_island_progress_front_title_placeholder),
                )
                inputRow(
                    label = stringResource(R.string.notification_island_progress_text_title),
                    value = style.island.progress.textTitle,
                    onValueChange = { value ->
                        state.write {
                            it.copy(
                                island = it.island.copy(
                                    progress = it.island.progress.copy(textTitle = value),
                                ),
                            )
                        }
                    },
                    placeholder = stringResource(R.string.notification_island_progress_text_title_placeholder),
                )
                inputRow(
                    label = stringResource(R.string.notification_island_progress_content),
                    value = style.island.progress.content,
                    onValueChange = { value ->
                        state.write {
                            it.copy(
                                island = it.island.copy(
                                    progress = it.island.progress.copy(content = value),
                                ),
                            )
                        }
                    },
                    placeholder = stringResource(R.string.notification_island_progress_content_placeholder),
                )
                switchRow(
                    title = stringResource(R.string.notification_island_progress_narrow_font),
                    checked = style.island.progress.narrowFont,
                    onCheckedChange = { checked ->
                        state.write {
                            it.copy(
                                island = it.island.copy(
                                    progress = it.island.progress.copy(narrowFont = checked),
                                ),
                            )
                        }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_island_progress_highlight),
                    checked = style.island.progress.highlightColor,
                    onCheckedChange = { checked ->
                        state.write {
                            it.copy(
                                island = it.island.copy(
                                    progress = it.island.progress.copy(highlightColor = checked),
                                ),
                            )
                        }
                    },
                )
            }
        }
    }
}

@Composable
internal inline fun LunoPageListScope.presetLiveSection(
    state: NotificationPresetEditorState,
    placeholders: List<NotificationPlaceholder>,
) {
    val style = state.style
    section(title = stringResource(R.string.notification_live_group)) {
        item { shape ->
            LunoCardInput(
                value = style.live.shortCriticalTextTemplate,
                onValueChange = { value ->
                    state.write { it.copy(live = it.live.copy(shortCriticalTextTemplate = value)) }
                },
                label = stringResource(R.string.notification_live_critical_text),
                singleLine = true,
                shape = shape,
                trailing = {
                    PlaceholderMenuButton(placeholders) {
                        state.requestInsert("live_critical", it.templateToken)
                    }
                },
                insertRequest = state.insertRequest("live_critical"),
                onInsertRequestConsumed = state::consumeInsert,
            )
        }
        switchRow(
            title = stringResource(R.string.notification_live_chronometer),
            checked = style.live.chronometer,
            onCheckedChange = { checked ->
                state.write { it.copy(live = it.live.copy(chronometer = checked)) }
            },
        )
        if (style.live.chronometer) {
            switchRow(
                title = stringResource(R.string.notification_live_countdown),
                checked = style.live.countDown,
                onCheckedChange = { checked ->
                    state.write { it.copy(live = it.live.copy(countDown = checked)) }
                },
            )
        }
    }
}
