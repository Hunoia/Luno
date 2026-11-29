package hunoia.luno.ui.settings.notification

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.R
import hunoia.luno.actions.icon.IconPalette
import hunoia.luno.actions.library.IconPickerSheet
import hunoia.luno.config.model.NotificationChannelImportance
import hunoia.luno.config.model.NotificationIslandStyle
import hunoia.luno.config.model.NotificationKind
import hunoia.luno.config.model.NotificationMode
import hunoia.luno.config.model.NotificationStyle
import hunoia.luno.config.model.NotificationStyleOverride
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.IconRasterizer
import hunoia.luno.ui.component.LunoIcons
import hunoia.luno.ui.component.TextIconGlyph
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.LunoCardInput
import hunoia.luno.ui.theme.RowIconSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 通知样式编辑页（全局一份 / 按类型覆盖一份）。
 *
 * [kind] = null → 编辑全局样式；非 null → 编辑该类型的覆盖项。[覆盖项] 是稀疏的：
 * 顶部「跟随全局」打开时整块删掉（继承全局）；关掉时把当前生效值落成显式覆盖，
 * 之后每个控件都直接写覆盖值 —— 不做字段级半继承，避免「改一项、其余被 null 吃掉」。
 */
@Composable
fun NotificationStyleSettingsScreen(
    kind: NotificationKind?,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val display = advanced.notificationDisplay
    val style = if (kind == null) display.global else display.styleFor(kind)
    val following = kind != null && !display.overrides.containsKey(kind)
    var showIconPicker by remember { mutableStateOf(false) }

    fun write(transform: (NotificationStyle) -> NotificationStyle) {
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                val settings = current.notificationDisplay
                if (kind == null) {
                    current.copy(notificationDisplay = settings.copy(global = transform(settings.global)))
                } else {
                    val next = transform(settings.styleFor(kind))
                    current.copy(
                        notificationDisplay = settings.copy(
                            overrides = settings.overrides + (kind to next.toOverride()),
                        ),
                    )
                }
            }
        }
    }

    fun setFollowing(follow: Boolean) {
        if (kind == null) return
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                val settings = current.notificationDisplay
                val next = if (follow) {
                    settings.copy(overrides = settings.overrides - kind)
                } else {
                    val materialized = settings.styleFor(kind).toOverride()
                    settings.copy(overrides = settings.overrides + (kind to materialized))
                }
                current.copy(notificationDisplay = next)
            }
        }
    }

    fun pickIcon(key: String?) {
        val previousPath = style.iconPath
        if (key == null) {
            write { it.copy(icon = null, iconPath = null) }
            NotificationIconFiles.delete(previousPath)
            return
        }
        scope.launch {
            val path = withContext(Dispatchers.IO) {
                val bitmap = IconPalette.byKey(key)
                    ?.let { IconRasterizer.vector(it) }
                    ?: IconRasterizer.text(key)
                NotificationIconFiles.save(context, bitmap, key)
            }
            write { it.copy(icon = key, iconPath = path) }
            if (previousPath != null && previousPath != path) NotificationIconFiles.delete(previousPath)
        }
    }

    LunoPage(
        title = if (kind == null) {
            stringResource(R.string.notification_style_global_title)
        } else {
            stringResource(R.string.notification_style_kind_title, notificationKindLabel(kind))
        },
        onBack = onBack,
        dialogs = {
            if (showIconPicker) {
                IconPickerSheet(
                    onDismissRequest = { showIconPicker = false },
                    onPick = { key ->
                        showIconPicker = false
                        pickIcon(key)
                    },
                    currentKey = style.icon,
                    defaultIcon = LunoIcons.Mark,
                )
            }
        },
    ) {
        list {
            if (kind != null) {
                section {
                    switchRow(
                        title = stringResource(R.string.notification_style_follow_global),
                        subtitle = stringResource(R.string.notification_style_follow_hint),
                        checked = following,
                        onCheckedChange = { setFollowing(it) },
                    )
                }
            }
            section(title = stringResource(R.string.notification_display_mode_group)) {
                dropdownRow(
                    title = stringResource(R.string.notification_display_mode_row),
                    subtitle = stringResource(R.string.notification_display_mode_hint),
                    options = listOf(
                        stringResource(R.string.notification_display_mode_standard),
                        stringResource(R.string.notification_display_mode_live),
                        stringResource(R.string.notification_display_mode_island),
                    ),
                    selectedIndex = style.mode.ordinal,
                    enabled = !following,
                    onSelect = { index -> write { it.copy(mode = NotificationMode.entries[index]) } },
                )
            }
            section(title = stringResource(R.string.notification_display_island_group)) {
                switchRow(
                    title = stringResource(R.string.notification_display_island_auto_expand),
                    subtitle = stringResource(R.string.notification_display_island_auto_expand_hint),
                    checked = style.island.autoExpand,
                    enabled = !following,
                    onCheckedChange = { checked ->
                        write { it.copy(island = it.island.copy(autoExpand = checked)) }
                    },
                )
                dropdownRow(
                    title = stringResource(R.string.notification_display_island_expand_seconds),
                    subtitle = stringResource(R.string.notification_display_island_expand_seconds_hint),
                    options = listOf(
                        stringResource(R.string.notification_display_island_expand_3s),
                        stringResource(R.string.notification_display_island_expand_5s),
                        stringResource(R.string.notification_display_island_expand_10s),
                    ),
                    selectedIndex = NotificationIslandStyle.EXPAND_SECONDS_OPTIONS
                        .indexOf(style.island.expandSeconds).coerceAtLeast(0),
                    enabled = !following,
                    onSelect = { index ->
                        write {
                            it.copy(
                                island = it.island.copy(
                                    expandSeconds = NotificationIslandStyle.EXPAND_SECONDS_OPTIONS[index],
                                ),
                            )
                        }
                    },
                )
                dropdownRow(
                    title = stringResource(R.string.notification_display_island_disconnect),
                    subtitle = stringResource(R.string.notification_display_island_disconnect_hint),
                    options = NotificationIslandStyle.DISCONNECT_MS_OPTIONS.map {
                        stringResource(R.string.notification_display_island_disconnect_value, it)
                    },
                    selectedIndex = NotificationIslandStyle.DISCONNECT_MS_OPTIONS
                        .indexOf(style.island.disconnectMs).coerceAtLeast(0),
                    enabled = !following,
                    onSelect = { index ->
                        write {
                            it.copy(
                                island = it.island.copy(
                                    disconnectMs = NotificationIslandStyle.DISCONNECT_MS_OPTIONS[index],
                                ),
                            )
                        }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_display_island_outer_glow),
                    subtitle = stringResource(R.string.notification_display_island_outer_glow_hint),
                    checked = style.island.outerGlow,
                    enabled = !following,
                    onCheckedChange = { checked ->
                        write { it.copy(island = it.island.copy(outerGlow = checked)) }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_display_island_keep_shade),
                    subtitle = stringResource(R.string.notification_display_island_keep_shade_hint),
                    checked = style.island.keepShadeNotification,
                    enabled = !following,
                    onCheckedChange = { checked ->
                        write { it.copy(island = it.island.copy(keepShadeNotification = checked)) }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_display_island_drag_share),
                    subtitle = stringResource(R.string.notification_display_island_drag_share_hint),
                    checked = style.island.dragShare,
                    enabled = !following,
                    onCheckedChange = { checked ->
                        write { it.copy(island = it.island.copy(dragShare = checked)) }
                    },
                )
                dropdownRow(
                    title = stringResource(R.string.notification_display_island_timeout),
                    subtitle = stringResource(R.string.notification_display_island_timeout_hint),
                    options = listOf(
                        stringResource(R.string.notification_display_island_timeout_none),
                        stringResource(R.string.notification_display_island_timeout_5m),
                        stringResource(R.string.notification_display_island_timeout_30m),
                        stringResource(R.string.notification_display_island_timeout_1h),
                    ),
                    selectedIndex = NotificationIslandStyle.TIMEOUT_SECONDS_OPTIONS
                        .indexOf(style.island.timeoutSeconds).coerceAtLeast(0),
                    enabled = !following,
                    onSelect = { index ->
                        write {
                            it.copy(
                                island = it.island.copy(
                                    timeoutSeconds = NotificationIslandStyle.TIMEOUT_SECONDS_OPTIONS[index],
                                ),
                            )
                        }
                    },
                )
            }
            section(
                title = stringResource(R.string.notification_style_channel_group),
                subtitle = stringResource(R.string.notification_style_channel_hint),
            ) {
                dropdownRow(
                    title = stringResource(R.string.notification_style_channel_importance),
                    options = listOf(
                        stringResource(R.string.notification_style_importance_default),
                        stringResource(R.string.notification_style_importance_high),
                        stringResource(R.string.notification_style_importance_normal),
                        stringResource(R.string.notification_style_importance_low),
                    ),
                    selectedIndex = when (style.channel.importance) {
                        null -> 0
                        NotificationChannelImportance.HIGH -> 1
                        NotificationChannelImportance.DEFAULT -> 2
                        NotificationChannelImportance.LOW -> 3
                    },
                    enabled = !following,
                    onSelect = { index ->
                        val importance = when (index) {
                            1 -> NotificationChannelImportance.HIGH
                            2 -> NotificationChannelImportance.DEFAULT
                            3 -> NotificationChannelImportance.LOW
                            else -> null
                        }
                        write { it.copy(channel = it.channel.copy(importance = importance)) }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_style_channel_sound),
                    checked = style.channel.sound != false,
                    enabled = !following,
                    onCheckedChange = { checked ->
                        write { it.copy(channel = it.channel.copy(sound = checked)) }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_style_channel_vibration),
                    checked = style.channel.vibration != false,
                    enabled = !following,
                    onCheckedChange = { checked ->
                        write { it.copy(channel = it.channel.copy(vibration = checked)) }
                    },
                )
            }
            section(title = stringResource(R.string.notification_style_icon_group)) {
                row(
                    title = stringResource(R.string.notification_style_icon_row),
                    subtitle = if (style.icon.isNullOrBlank()) {
                        stringResource(R.string.notification_style_icon_default)
                    } else {
                        stringResource(R.string.notification_style_icon_custom)
                    },
                    enabled = !following,
                    leading = {
                        val vector = style.icon?.let { IconPalette.byKey(it) }
                        when {
                            vector != null -> Icon(
                                imageVector = vector,
                                contentDescription = null,
                                modifier = Modifier.size(RowIconSize),
                            )

                            !style.icon.isNullOrBlank() -> TextIconGlyph(
                                text = style.icon.orEmpty(),
                                size = RowIconSize,
                            )

                            else -> Icon(
                                imageVector = LunoIcons.Mark,
                                contentDescription = null,
                                modifier = Modifier.size(RowIconSize),
                            )
                        }
                    },
                    onClick = { showIconPicker = true },
                )
                if (!style.icon.isNullOrBlank()) {
                    row(
                        title = stringResource(R.string.notification_style_icon_reset),
                        icon = Icons.Default.Refresh,
                        enabled = !following,
                        onClick = { pickIcon(null) },
                    )
                }
            }
            section(
                title = stringResource(R.string.notification_style_template_group),
                subtitle = stringResource(R.string.notification_style_template_hint),
            ) {
                item { shape ->
                    LunoCardInput(
                        value = style.titleTemplate,
                        onValueChange = { value -> write { it.copy(titleTemplate = value) } },
                        label = stringResource(R.string.notification_style_template_title),
                        placeholder = stringResource(R.string.notification_style_template_title_placeholder),
                        supportingText = stringResource(R.string.notification_style_placeholders),
                        singleLine = true,
                        shape = shape,
                    )
                }
                item { shape ->
                    LunoCardInput(
                        value = style.textTemplate,
                        onValueChange = { value -> write { it.copy(textTemplate = value) } },
                        label = stringResource(R.string.notification_style_template_text),
                        placeholder = stringResource(R.string.notification_style_template_text_placeholder),
                        supportingText = stringResource(R.string.notification_style_placeholders),
                        singleLine = false,
                        minLines = 2,
                        shape = shape,
                    )
                }
                item { shape ->
                    LunoCardInput(
                        value = style.capsuleTemplate,
                        onValueChange = { value -> write { it.copy(capsuleTemplate = value) } },
                        label = stringResource(R.string.notification_style_template_capsule),
                        placeholder = stringResource(R.string.notification_style_template_capsule_placeholder),
                        supportingText = stringResource(R.string.notification_style_placeholders),
                        singleLine = true,
                        shape = shape,
                    )
                }
                dropdownRow(
                    title = stringResource(R.string.notification_style_capsule_chars),
                    subtitle = stringResource(R.string.notification_style_capsule_chars_hint),
                    options = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS.map {
                        if (it <= 0) {
                            stringResource(R.string.notification_style_capsule_chars_none)
                        } else {
                            stringResource(R.string.notification_display_progress_dismiss_value, it)
                        }
                    },
                    selectedIndex = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS
                        .indexOf(style.capsuleMaxChars).coerceAtLeast(0),
                    enabled = !following,
                    onSelect = { index ->
                        write {
                            it.copy(capsuleMaxChars = NotificationStyle.CAPSULE_MAX_CHARS_OPTIONS[index])
                        }
                    },
                )
            }
        }
    }
}

/** 把「生效样式」落成显式覆盖（每项都写，不留字段级继承）。 */
private fun NotificationStyle.toOverride(): NotificationStyleOverride = NotificationStyleOverride(
    mode = mode,
    island = island,
    channel = channel,
    icon = icon,
    iconPath = iconPath,
    titleTemplate = titleTemplate,
    textTemplate = textTemplate,
    capsuleTemplate = capsuleTemplate,
    capsuleMaxChars = capsuleMaxChars,
)
