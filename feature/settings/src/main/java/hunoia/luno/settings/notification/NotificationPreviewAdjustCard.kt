package hunoia.luno.settings.notification

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.notification.IslandCard
import hunoia.luno.config.model.notification.IslandCardIcon
import hunoia.luno.config.model.notification.IslandProgressMode
import hunoia.luno.config.model.notification.IslandProgressPlacement
import hunoia.luno.config.model.notification.IslandProgressStyle
import hunoia.luno.config.model.notification.NotificationStyle
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.settings.R
import hunoia.luno.ui.component.menu.PlaceholderMenuButton
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.NotificationPreviewHeaderIconSize

/**
 * 预览下方的快捷调整卡：只在点击预览热区后出现，内容字段都收在这里，
 * 不再在页面里堆一份常驻设置分区；再次点击同一热区收起。
 */
@Composable
internal fun NotificationPreviewAdjustCard(
    state: NotificationPresetEditorState,
    placeholders: List<NotificationPlaceholder>,
    field: IslandPreviewField,
) {
    val style = state.style
    val title = stringResource(
        R.string.notification_preview_adjust_title,
        stringResource(
            when (field) {
                IslandPreviewField.Capsule -> R.string.notification_preview_field_capsule
                IslandPreviewField.Title -> R.string.notification_preview_field_title
                IslandPreviewField.Subtitle -> R.string.notification_preview_field_subtitle
                IslandPreviewField.ShadeTitle -> R.string.notification_preview_field_shade_title
                IslandPreviewField.ShadeText -> R.string.notification_preview_field_shade_text
                IslandPreviewField.ToastText -> R.string.notification_preview_field_toast_text
                IslandPreviewField.Divider -> R.string.notification_preview_field_divider
                IslandPreviewField.Hint -> R.string.notification_preview_field_hint
                IslandPreviewField.Action -> R.string.notification_preview_field_action
                IslandPreviewField.Progress -> R.string.notification_preview_field_progress
                IslandPreviewField.Extras -> R.string.notification_preview_field_extras
                IslandPreviewField.Icon -> R.string.notification_preview_field_icon
            },
        ),
    )
    group(
        title = title,
        titleTrailing = {
            Icon(
                imageVector = field.icon.vector,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(NotificationPreviewHeaderIconSize),
            )
        },
    ) {
        when (field) {
            IslandPreviewField.Capsule -> {
                val capsuleTemplate = if (style.usesIsland) {
                    style.island.tickerTemplate
                } else {
                    style.live.shortCriticalTextTemplate
                }
                val capsuleKey = if (style.usesIsland) "ticker" else "live_critical"
                inputRow(
                    label = stringResource(R.string.notification_style_template_capsule),
                    value = capsuleTemplate,
                    onValueChange = { value ->
                        state.write {
                            if (style.usesIsland) {
                                it.copy(island = it.island.copy(tickerTemplate = value))
                            } else {
                                it.copy(live = it.live.copy(shortCriticalTextTemplate = value))
                            }
                        }
                    },
                    placeholder = stringResource(R.string.notification_style_template_capsule_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert(capsuleKey, it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest(capsuleKey),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                item { shape ->
                    CompactChoiceBlock(
                        shape = shape,
                        title = stringResource(R.string.notification_style_capsule_chars),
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
                                it.copy(capsuleMaxChars = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS[index])
                            }
                        },
                    )
                }
            }

            IslandPreviewField.Title -> {
                inputRow(
                    label = stringResource(R.string.island_card_title_template),
                    value = style.island.card.titleTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(titleTemplate = value)))
                        }
                    },
                    placeholder = stringResource(R.string.island_card_title_template_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("card_title", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("card_title"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                colorRow(
                    title = stringResource(R.string.island_card_title_color),
                    color = style.island.card.titleColor,
                    onClick = { state.colorTarget = NotificationColorTarget.CardTitle },
                    onReset = {
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(titleColor = null)))
                        }
                    },
                )
            }

            IslandPreviewField.Subtitle -> {
                inputRow(
                    label = stringResource(R.string.island_card_subtitle_template),
                    value = style.island.card.subtitleTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(subtitleTemplate = value)))
                        }
                    },
                    placeholder = stringResource(R.string.island_card_subtitle_template_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("card_subtitle", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("card_subtitle"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                colorRow(
                    title = stringResource(R.string.island_card_content_color),
                    color = style.island.card.contentColor,
                    onClick = { state.colorTarget = NotificationColorTarget.CardContent },
                    onReset = {
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(contentColor = null)))
                        }
                    },
                )
            }

            IslandPreviewField.ShadeTitle -> {
                inputRow(
                    label = stringResource(R.string.notification_shade_title_template),
                    value = style.shade.titleTemplate,
                    onValueChange = { value ->
                        state.write { it.copy(shade = it.shade.copy(titleTemplate = value)) }
                    },
                    placeholder = stringResource(R.string.notification_shade_title_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("shade_title", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("shade_title"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
            }

            IslandPreviewField.ShadeText -> {
                inputRow(
                    label = stringResource(R.string.notification_shade_text_template),
                    value = style.shade.textTemplate,
                    onValueChange = { value ->
                        state.write { it.copy(shade = it.shade.copy(textTemplate = value)) }
                    },
                    placeholder = stringResource(R.string.notification_shade_text_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("shade_text", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("shade_text"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
            }

            IslandPreviewField.ToastText -> {
                inputRow(
                    label = stringResource(R.string.notification_toast_text_template),
                    value = style.toastTextTemplate,
                    onValueChange = { value -> state.write { it.copy(toastTextTemplate = value) } },
                    placeholder = stringResource(R.string.notification_toast_text_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("toast_text", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("toast_text"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
            }

            IslandPreviewField.Divider -> {
                item { shape ->
                    CompactToggleBlock(
                        shape = shape,
                        items = listOf(
                            CompactToggle(
                                title = stringResource(R.string.island_card_divider),
                                checked = style.island.card.divider,
                                onCheckedChange = { checked ->
                                    state.write {
                                        it.copy(
                                            island = it.island.copy(card = it.island.card.copy(divider = checked)),
                                        )
                                    }
                                },
                            ),
                            CompactToggle(
                                title = stringResource(R.string.island_card_content_divider),
                                checked = style.island.card.contentDivider,
                                onCheckedChange = { checked ->
                                    state.write {
                                        it.copy(
                                            island = it.island.copy(
                                                card = it.island.card.copy(contentDivider = checked),
                                            ),
                                        )
                                    }
                                },
                            ),
                        ),
                    )
                }
            }

            IslandPreviewField.Hint -> {
                val card = style.island.card
                inputRow(
                    label = stringResource(R.string.island_card_hint),
                    value = card.hintTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(hintTemplate = value)))
                        }
                    },
                    placeholder = stringResource(R.string.island_card_hint_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("card_hint", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("card_hint"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                inputRow(
                    label = stringResource(R.string.island_card_hint_subtitle),
                    value = card.hintSubtitleTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(hintSubtitleTemplate = value)))
                        }
                    },
                    placeholder = stringResource(R.string.island_card_hint_subtitle_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("card_hint_subtitle", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("card_hint_subtitle"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                inputRow(
                    label = stringResource(R.string.island_card_hint_content),
                    value = card.hintContentTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(hintContentTemplate = value)))
                        }
                    },
                    placeholder = stringResource(R.string.island_card_hint_content_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("card_hint_content", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("card_hint_content"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                inputRow(
                    label = stringResource(R.string.island_card_hint_sub_content),
                    value = card.hintSubContentTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(hintSubContentTemplate = value)))
                        }
                    },
                    placeholder = stringResource(R.string.island_card_hint_sub_content_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("card_hint_sub_content", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("card_hint_sub_content"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                colorRow(
                    title = stringResource(R.string.island_card_hint_bg_color),
                    color = card.hintBgColor,
                    onClick = { state.colorTarget = NotificationColorTarget.HintBg },
                    onReset = {
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(hintBgColor = null)))
                        }
                    },
                )
                val hintSlotIndex = style.actionSlots().indexOfFirst {
                    it.visible && it.place == hunoia.luno.config.model.notification.NotificationActionPlace.HINT
                }
                if (hintSlotIndex >= 0) {
                    val hintSlot = style.actionSlots()[hintSlotIndex]
                    inputRow(
                        label = stringResource(R.string.notification_preview_hint_action_title),
                        value = hintSlot.titleTemplate,
                        onValueChange = { value ->
                            state.write { current ->
                                current.withSlot(hintSlotIndex) { it.copy(titleTemplate = value) }
                            }
                        },
                        placeholder = stringResource(R.string.notification_action_title_template_placeholder),
                        trailing = {
                            PlaceholderMenuButton(placeholders + actionTitlePlaceholder) {
                                state.requestInsert("quick_hint_action", it.templateToken)
                            }
                        },
                        insertRequest = state.insertRequest("quick_hint_action"),
                        onInsertRequestConsumed = state::consumeInsert,
                    )
                }
            }

            IslandPreviewField.Action -> {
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
                notificationPresetActionRows(
                    style = style,
                    onWrite = state::write,
                    onPickIcon = { state.iconTarget = it },
                )
            }

            IslandPreviewField.Progress -> {
                item { shape ->
                    CompactChoiceBlock(
                        shape = shape,
                        title = stringResource(R.string.notification_island_progress),
                        options = listOf(
                            stringResource(R.string.notification_island_progress_follow),
                            stringResource(R.string.notification_island_progress_fixed),
                            stringResource(R.string.notification_island_progress_off),
                        ),
                        selectedIndex = style.island.progress.mode.ordinal,
                        onSelect = { index ->
                            state.write {
                                it.copy(
                                    island = it.island.copy(
                                        progress = it.island.progress.copy(
                                            mode = IslandProgressMode.entries[index],
                                        ),
                                    ),
                                )
                            }
                        },
                    )
                }
                if (style.island.progress.mode == IslandProgressMode.FIXED) {
                    item { shape ->
                        CompactChoiceBlock(
                            shape = shape,
                            title = stringResource(R.string.notification_island_progress_percent),
                            options = IslandProgressStyle.FIXED_PERCENT_OPTIONS.map {
                                stringResource(R.string.notification_island_progress_percent_value, it)
                            },
                            selectedIndex = IslandProgressStyle.FIXED_PERCENT_OPTIONS
                                .indexOf(style.island.progress.fixedPercent).coerceAtLeast(0),
                            onSelect = { index ->
                                state.write {
                                    it.copy(
                                        island = it.island.copy(
                                            progress = it.island.progress.copy(
                                                fixedPercent = IslandProgressStyle.FIXED_PERCENT_OPTIONS[index],
                                            ),
                                        ),
                                    )
                                }
                            },
                        )
                    }
                }
                item { shape ->
                    CompactChoiceBlock(
                        shape = shape,
                        title = stringResource(R.string.notification_island_progress_placement),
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
                }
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
                    value = style.island.progress.frontTitleTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(
                                island = it.island.copy(
                                    progress = it.island.progress.copy(frontTitleTemplate = value),
                                ),
                            )
                        }
                    },
                    placeholder = stringResource(R.string.notification_island_progress_front_title_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders + progressPercentPlaceholder) {
                            state.requestInsert("progress_front", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("progress_front"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                inputRow(
                    label = stringResource(R.string.notification_island_progress_text_title),
                    value = style.island.progress.textTitleTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(
                                island = it.island.copy(
                                    progress = it.island.progress.copy(textTitleTemplate = value),
                                ),
                            )
                        }
                    },
                    placeholder = stringResource(R.string.notification_island_progress_text_title_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders + progressPercentPlaceholder) {
                            state.requestInsert("progress_title", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("progress_title"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                inputRow(
                    label = stringResource(R.string.notification_island_progress_content),
                    value = style.island.progress.contentTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(
                                island = it.island.copy(
                                    progress = it.island.progress.copy(contentTemplate = value),
                                ),
                            )
                        }
                    },
                    placeholder = stringResource(R.string.notification_island_progress_content_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders + progressPercentPlaceholder) {
                            state.requestInsert("progress_content", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("progress_content"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                item { shape ->
                    CompactToggleBlock(
                        shape = shape,
                        items = listOf(
                            CompactToggle(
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
                            ),
                            CompactToggle(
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
                            ),
                        ),
                    )
                }
                if (style.island.progress.mode == IslandProgressMode.FOLLOW) {
                    switchRow(
                        title = stringResource(R.string.notification_trial_progress),
                        checked = state.testPayload.progressEnabled,
                        onCheckedChange = { checked ->
                            state.updatePayload { it.copy(progressEnabled = checked) }
                        },
                    )
                    if (state.testPayload.progressEnabled) {
                        inputRow(
                            label = stringResource(R.string.notification_trial_progress_count),
                            value = state.testPayload.progressCount.toString(),
                            onValueChange = { value ->
                                value.toIntOrNull()?.let { count ->
                                    state.updatePayload { it.copy(progressCount = count.coerceAtLeast(0)) }
                                }
                            },
                        )
                        inputRow(
                            label = stringResource(R.string.notification_trial_progress_target),
                            value = state.testPayload.progressTarget.toString(),
                            onValueChange = { value ->
                                value.toIntOrNull()?.let { target ->
                                    state.updatePayload { it.copy(progressTarget = target.coerceAtLeast(1)) }
                                }
                            },
                        )
                    }
                }
            }

            IslandPreviewField.Extras -> {
                val card = style.island.card
                inputRow(
                    label = stringResource(R.string.island_card_sub_title),
                    value = card.subTitleTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(subTitleTemplate = value)))
                        }
                    },
                    placeholder = stringResource(R.string.island_card_sub_title_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("card_sub_title", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("card_sub_title"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                inputRow(
                    label = stringResource(R.string.island_card_extra_title),
                    value = card.extraTitleTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(extraTitleTemplate = value)))
                        }
                    },
                    placeholder = stringResource(R.string.island_card_extra_title_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("card_extra_title", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("card_extra_title"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                inputRow(
                    label = stringResource(R.string.island_card_special_title),
                    value = card.specialTitleTemplate,
                    onValueChange = { value ->
                        state.write {
                            it.copy(island = it.island.copy(card = it.island.card.copy(specialTitleTemplate = value)))
                        }
                    },
                    placeholder = stringResource(R.string.island_card_special_title_placeholder),
                    trailing = {
                        PlaceholderMenuButton(placeholders) {
                            state.requestInsert("card_special_title", it.templateToken)
                        }
                    },
                    insertRequest = state.insertRequest("card_special_title"),
                    onInsertRequestConsumed = state::consumeInsert,
                )
                item { shape ->
                    CompactToggleBlock(
                        shape = shape,
                        items = listOf(
                            CompactToggle(
                                title = stringResource(R.string.island_card_narrow_font),
                                checked = card.narrowFont,
                                onCheckedChange = { checked ->
                                    state.write {
                                        it.copy(
                                            island = it.island.copy(card = it.island.card.copy(narrowFont = checked)),
                                        )
                                    }
                                },
                            ),
                        ),
                    )
                }
            }

            IslandPreviewField.Icon -> {
                item { shape ->
                    CompactChoiceBlock(
                        shape = shape,
                        title = stringResource(R.string.island_card_icon),
                        options = IslandCard.ICON_OPTIONS.map { cardIconLabel(it) },
                        selectedIndex = IslandCard.ICON_OPTIONS.indexOf(style.island.card.icon).coerceAtLeast(0),
                        onSelect = { index ->
                            state.write {
                                it.copy(
                                    island = it.island.copy(
                                        card = it.island.card.copy(icon = IslandCard.ICON_OPTIONS[index]),
                                    ),
                                )
                            }
                        },
                    )
                }
                row(
                    title = stringResource(R.string.notification_style_icon_row),
                    subtitle = if (style.icon.isNullOrBlank()) {
                        stringResource(R.string.notification_style_icon_default)
                    } else {
                        stringResource(R.string.notification_style_icon_custom)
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
    }
}

@Composable
private fun cardIconLabel(icon: IslandCardIcon): String = stringResource(
    when (icon) {
        IslandCardIcon.LEFT -> R.string.island_card_icon_left
        IslandCardIcon.RIGHT -> R.string.island_card_icon_right
        IslandCardIcon.NONE -> R.string.island_card_icon_none
    },
)
