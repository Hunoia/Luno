@file:Suppress("NOTHING_TO_INLINE")

package hunoia.luno.settings.notification

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.notification.IslandLogoAnim
import hunoia.luno.config.model.notification.IslandProgressMode
import hunoia.luno.config.model.notification.IslandProgressStyle
import hunoia.luno.config.model.notification.IslandPropertyMode
import hunoia.luno.config.model.notification.IslandReopenMode
import hunoia.luno.config.model.notification.NotificationIslandStyle
import hunoia.luno.core.domain.NotificationPlaceholder
import hunoia.luno.settings.R
import hunoia.luno.ui.component.menu.PlaceholderMenuButton
import hunoia.luno.ui.component.page.LunoPageListScope
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.NotificationPreviewAccentDotSize

@Composable
internal inline fun LunoPageListScope.presetIslandBasicSection(state: NotificationPresetEditorState) {
    val style = state.style
    section(title = stringResource(R.string.notification_display_island_group)) {
        item { shape ->
            CompactToggleBlock(
                shape = shape,
                items = listOf(
                    CompactToggle(
                        title = stringResource(R.string.notification_display_island_auto_expand),
                        checked = style.island.autoExpand,
                        onCheckedChange = { checked ->
                            state.write { it.copy(island = it.island.copy(autoExpand = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.notification_display_island_outer_glow),
                        checked = style.island.outerGlow,
                        onCheckedChange = { checked ->
                            state.write { it.copy(island = it.island.copy(outerGlow = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.notification_display_island_keep_shade),
                        checked = style.island.keepShadeNotification,
                        onCheckedChange = { checked ->
                            state.write {
                                it.copy(island = it.island.copy(keepShadeNotification = checked))
                            }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.notification_display_island_drag_share),
                        checked = style.island.dragShare,
                        onCheckedChange = { checked ->
                            state.write { it.copy(island = it.island.copy(dragShare = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.notification_island_filter_no_permission),
                        checked = style.island.filterWhenNoPermission,
                        onCheckedChange = { checked ->
                            state.write {
                                it.copy(island = it.island.copy(filterWhenNoPermission = checked))
                            }
                        },
                    ),
                ),
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_display_island_expand_seconds),
                options = listOf(
                    stringResource(R.string.notification_display_island_expand_3s),
                    stringResource(R.string.notification_display_island_expand_5s),
                    stringResource(R.string.notification_display_island_expand_10s),
                ),
                selectedIndex = NotificationIslandStyle.EXPAND_SECONDS_OPTIONS
                    .indexOf(style.island.expandSeconds).coerceAtLeast(0),
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            island = it.island.copy(
                                expandSeconds = NotificationIslandStyle.EXPAND_SECONDS_OPTIONS[index],
                            ),
                        )
                    }
                },
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_display_island_disconnect),
                options = NotificationIslandStyle.DISCONNECT_MS_OPTIONS.map {
                    stringResource(R.string.notification_display_island_disconnect_value, it)
                },
                selectedIndex = NotificationIslandStyle.DISCONNECT_MS_OPTIONS
                    .indexOf(style.island.disconnectMs).coerceAtLeast(0),
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            island = it.island.copy(
                                disconnectMs = NotificationIslandStyle.DISCONNECT_MS_OPTIONS[index],
                            ),
                        )
                    }
                },
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_island_priority),
                options = NotificationIslandStyle.ISLAND_PRIORITY_OPTIONS.map { it.toString() },
                selectedIndex = NotificationIslandStyle.ISLAND_PRIORITY_OPTIONS
                    .indexOf(style.island.islandPriority).coerceAtLeast(0),
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            island = it.island.copy(
                                islandPriority = NotificationIslandStyle.ISLAND_PRIORITY_OPTIONS[index],
                            ),
                        )
                    }
                },
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_island_reopen),
                options = IslandReopenMode.entries.map { reopenLabel(it) },
                selectedIndex = style.island.reopen.ordinal,
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(island = it.island.copy(reopen = IslandReopenMode.entries[index]))
                    }
                },
            )
        }
    }
}

@Composable
internal inline fun LunoPageListScope.presetIslandLayoutSection(
    state: NotificationPresetEditorState,
    placeholders: List<NotificationPlaceholder>,
) {
    val style = state.style
    section(title = stringResource(R.string.island_layout_group)) {
        islandLayoutRows(
            layout = style.island.layout,
            onLayoutChange = { layout ->
                state.write { it.copy(island = it.island.copy(layout = layout)) }
            },
            placeholders = placeholders,
            templateInsert = state.templateInsert,
            onRequestInsert = state::requestInsert,
            onConsumeInsert = state::consumeInsert,
            highlighted = state.previewCollapsed,
        )
    }
}

@Composable
internal inline fun LunoPageListScope.presetIslandSmallSection(
    state: NotificationPresetEditorState,
    placeholders: List<NotificationPlaceholder>,
) {
    val style = state.style
    section(title = stringResource(R.string.island_small_group)) {
        inputRow(
            label = stringResource(R.string.island_small_title),
            value = style.island.smallArea.textTemplate,
            onValueChange = { value ->
                state.write {
                    it.copy(island = it.island.copy(smallArea = it.island.smallArea.copy(textTemplate = value)))
                }
            },
            placeholder = stringResource(R.string.island_small_text_placeholder),
            trailing = {
                PlaceholderMenuButton(placeholders) {
                    state.requestInsert("small_text", it.templateToken)
                }
            },
            insertRequest = state.insertRequest("small_text"),
            onInsertRequestConsumed = state::consumeInsert,
        )
        item { shape ->
            CompactToggleBlock(
                shape = shape,
                items = listOf(
                    CompactToggle(
                        title = stringResource(R.string.island_small_icon),
                        checked = style.island.smallArea.showIcon,
                        onCheckedChange = { checked ->
                            state.write {
                                it.copy(
                                    island = it.island.copy(
                                        smallArea = it.island.smallArea.copy(showIcon = checked),
                                    ),
                                )
                            }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.island_logo_loop),
                        checked = style.island.logoAnim.loop,
                        onCheckedChange = { checked ->
                            state.write {
                                it.copy(
                                    island = it.island.copy(
                                        logoAnim = it.island.logoAnim.copy(loop = checked),
                                    ),
                                )
                            }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.island_logo_autoplay),
                        checked = style.island.logoAnim.autoplay,
                        onCheckedChange = { checked ->
                            state.write {
                                it.copy(
                                    island = it.island.copy(
                                        logoAnim = it.island.logoAnim.copy(autoplay = checked),
                                    ),
                                )
                            }
                        },
                    ),
                ),
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.island_logo_frames),
                options = IslandLogoAnim.FRAMES_OPTIONS.map { it.toString() },
                selectedIndex = IslandLogoAnim.FRAMES_OPTIONS
                    .indexOf(style.island.logoAnim.frames).coerceAtLeast(0),
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            island = it.island.copy(
                                logoAnim = it.island.logoAnim.copy(
                                    frames = IslandLogoAnim.FRAMES_OPTIONS[index],
                                ),
                            ),
                        )
                    }
                },
            )
        }
    }
}

@Composable
internal inline fun LunoPageListScope.presetIslandCardSection(
    state: NotificationPresetEditorState,
    placeholders: List<NotificationPlaceholder>,
) {
    val style = state.style
    section(title = stringResource(R.string.island_card_group)) {
        islandCardRows(
            card = style.island.card,
            enabled = true,
            onCardChange = { card ->
                state.write { it.copy(island = it.island.copy(card = card)) }
            },
            onPickColor = { state.colorTarget = it },
            highlight = state.previewField,
            placeholders = placeholders,
            templateInsert = state.templateInsert,
            onRequestInsert = state::requestInsert,
            onConsumeInsert = state::consumeInsert,
        )
        dropdownRow(
            title = stringResource(R.string.notification_island_progress),
            subtitle = stringResource(R.string.notification_island_progress_hint),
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
                            progress = it.island.progress.copy(mode = IslandProgressMode.entries[index]),
                        ),
                    )
                }
            },
        )
        if (style.island.progress.mode == IslandProgressMode.FIXED) {
            dropdownRow(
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
}

@Composable
internal inline fun LunoPageListScope.presetIslandColorSection(state: NotificationPresetEditorState) {
    val style = state.style
    section(title = stringResource(R.string.notification_display_color_group)) {
        row(
            title = stringResource(R.string.notification_island_accent),
            subtitle = style.accentColor?.let {
                stringResource(R.string.notification_island_accent_value, it)
            } ?: stringResource(R.string.notification_island_accent_follow),
            leading = {
                Box(
                    modifier = Modifier
                        .size(NotificationPreviewAccentDotSize)
                        .clip(CircleShape)
                        .background(
                            style.accentColor?.let { Color(it) }
                                ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                        ),
                )
            },
            onClick = { state.colorTarget = NotificationColorTarget.Accent },
        )
        if (style.accentColor != null) {
            row(
                title = stringResource(R.string.notification_island_accent_reset),
                icon = LunoIcons.Refresh,
                onClick = { state.write { it.copy(accentColor = null) } },
            )
        }
        row(
            title = stringResource(R.string.notification_island_background),
            subtitle = style.backgroundColor?.let {
                stringResource(R.string.notification_island_accent_value, it)
            } ?: stringResource(R.string.notification_island_background_follow),
            leading = {
                Box(
                    modifier = Modifier
                        .size(NotificationPreviewAccentDotSize)
                        .clip(CircleShape)
                        .background(
                            style.backgroundColor?.let { Color(it) }
                                ?: MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                        ),
                )
            },
            onClick = { state.colorTarget = NotificationColorTarget.Background },
        )
        if (style.backgroundColor != null) {
            row(
                title = stringResource(R.string.notification_island_background_reset),
                icon = LunoIcons.Refresh,
                onClick = { state.write { it.copy(backgroundColor = null) } },
            )
        }
    }
}

@Composable
internal inline fun LunoPageListScope.presetIslandExperimentsSection(
    state: NotificationPresetEditorState,
    placeholders: List<NotificationPlaceholder>,
) {
    val style = state.style
    section(title = stringResource(R.string.notification_island_experiments_group)) {
        item { shape ->
            LunoCardInput(
                value = style.island.aodTitleTemplate,
                onValueChange = { value ->
                    state.write { it.copy(island = it.island.copy(aodTitleTemplate = value)) }
                },
                label = stringResource(R.string.notification_island_aod_title),
                singleLine = true,
                shape = shape,
                trailing = {
                    PlaceholderMenuButton(placeholders) {
                        state.requestInsert("aod_title", it.templateToken)
                    }
                },
                insertRequest = state.insertRequest("aod_title"),
                onInsertRequestConsumed = state::consumeInsert,
            )
        }
        item { shape ->
            CompactToggleBlock(
                shape = shape,
                items = listOf(
                    CompactToggle(
                        title = stringResource(R.string.notification_island_aod_icon),
                        checked = style.island.aodIcon,
                        onCheckedChange = { checked ->
                            state.write { it.copy(island = it.island.copy(aodIcon = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.notification_island_ticker_icon),
                        checked = style.island.tickerIcon,
                        onCheckedChange = { checked ->
                            state.write { it.copy(island = it.island.copy(tickerIcon = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.notification_island_updatable),
                        checked = style.island.updatable,
                        onCheckedChange = { checked ->
                            state.write { it.copy(island = it.island.copy(updatable = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.island_behavior_order),
                        checked = style.island.islandOrder,
                        onCheckedChange = { checked ->
                            state.write { it.copy(island = it.island.copy(islandOrder = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.island_behavior_max_size),
                        checked = style.island.maxSize,
                        onCheckedChange = { checked ->
                            state.write { it.copy(island = it.island.copy(maxSize = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.island_behavior_dismiss),
                        checked = style.island.dismissIsland,
                        onCheckedChange = { checked ->
                            state.write { it.copy(island = it.island.copy(dismissIsland = checked)) }
                        },
                    ),
                    CompactToggle(
                        title = stringResource(R.string.island_behavior_close_anim),
                        checked = style.island.needCloseAnimation,
                        onCheckedChange = { checked ->
                            state.write { it.copy(island = it.island.copy(needCloseAnimation = checked)) }
                        },
                    ),
                ),
            )
        }
        item { shape ->
            LunoCardInput(
                value = style.island.tickerTemplate,
                onValueChange = { value ->
                    state.write { it.copy(island = it.island.copy(tickerTemplate = value)) }
                },
                label = stringResource(R.string.notification_island_ticker),
                placeholder = stringResource(R.string.notification_island_ticker_placeholder),
                singleLine = true,
                shape = shape,
                trailing = {
                    PlaceholderMenuButton(placeholders) {
                        state.requestInsert("ticker", it.templateToken)
                    }
                },
                insertRequest = state.insertRequest("ticker"),
                onInsertRequestConsumed = state::consumeInsert,
            )
        }
        item { shape ->
            CompactChoiceBlock(
                title = stringResource(R.string.notification_island_property),
                options = listOf(
                    stringResource(R.string.notification_island_property_auto),
                    stringResource(R.string.notification_island_property_info),
                    stringResource(R.string.notification_island_property_action),
                ),
                selectedIndex = style.island.islandProperty.ordinal,
                shape = shape,
                onSelect = { index ->
                    state.write {
                        it.copy(
                            island = it.island.copy(
                                islandProperty = IslandPropertyMode.entries[index],
                            ),
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun reopenLabel(mode: IslandReopenMode): String = stringResource(
    when (mode) {
        IslandReopenMode.CLOSE -> R.string.notification_island_reopen_close
        IslandReopenMode.OPEN -> R.string.notification_island_reopen_open
    },
)
