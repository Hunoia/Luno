package hunoia.luno.ui.settings.notification

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.R
import hunoia.luno.config.model.IslandCardIcon
import hunoia.luno.config.model.IslandTextSource
import hunoia.luno.config.model.NotificationDisplaySettings
import hunoia.luno.config.model.NotificationMode
import hunoia.luno.config.model.NotificationPreset
import hunoia.luno.config.model.NotificationStyle
import hunoia.luno.config.model.RecognitionOutput
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch

/**
 * 通知预设库：**样式的唯一存放处**。
 *
 * 全局、各通知类型（含 Toast）都只引用这里的预设 id；本页负责新建 / 进入编辑，
 * 编辑页负责改名 / 删除 / 改样式。默认预设恒存在（不可删除），用作回退基线。
 */
@Composable
fun NotificationPresetLibraryScreen(
    onBack: () -> Unit,
    onOpenEditor: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val action by TuneConfig.action.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAction())
    val display = advanced.notificationDisplay
    val ruleUsage = action.recognition.rules
        .mapNotNull { rule -> (rule.output as? RecognitionOutput.Notify)?.spec?.presetId }
        .groupingBy { it }
        .eachCount()
    val nextName = stringResource(
        R.string.notification_preset_new_name,
        display.presets.count {
            it.id != NotificationDisplaySettings.DEFAULT_PRESET_ID &&
                it.id != NotificationDisplaySettings.PROMPT_PRESET_ID
        } + 1,
    )

    fun createPreset() {
        val id = "p${System.currentTimeMillis()}"
        // 新预设从当前全局预设复制：用户改的是「相近的一份」，不是空白。
        val style = display.effectivePreset(display.globalPresetId).style
        val preset = NotificationPreset(
            id = id,
            name = nextName,
            style = style,
        )
        // 先落库再导航：编辑页按 id 取预设，id 还没写入时会回退默认预设，
        // 这时任何编辑都会写进默认（串档）。
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                current.copy(notificationDisplay = current.notificationDisplay.addPreset(preset))
            }
            onOpenEditor(id)
        }
    }

    LunoPage(
        title = stringResource(R.string.notification_preset_library_title),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = { createPreset() },
                    icon = LunoIcons.Add,
                    contentDescription = stringResource(R.string.notification_preset_library_add),
                )
            }
        },
    ) {
        column {
            section(
                title = stringResource(R.string.notification_preset_library_group),
                subtitle = stringResource(R.string.notification_preset_library_hint),
            ) {
                display.presets.forEach { preset ->
                    row(
                        title = preset.name,
                        subtitle = stringResource(
                            R.string.notification_preset_library_usage,
                            stringResource(preset.style.mode.labelRes),
                            presetLayoutSummary(preset.style),
                            usageCount(display, preset.id) + (ruleUsage[preset.id] ?: 0),
                        ),
                        onClick = { onOpenEditor(preset.id) },
                    )
                }
            }
        }
    }
}

/** 引用计数：全局 / 各类型（包含 Toast）各算一处；识别规则引用由调用方另加。 */
internal fun usageCount(display: NotificationDisplaySettings, id: String): Int = (if (display.globalPresetId == id) 1 else 0) +
    display.kindPresetIds.count { it.value == id }

/**
 * 列表行摘要：按模式只显示真正生效的部分。
 *
 * 标准不再显示岛卡版式，实时显示胶囊长度，超级岛才显示图标位置与文本行。
 */
@Composable
internal fun presetLayoutSummary(style: NotificationStyle): String = when (style.mode) {
    NotificationMode.STANDARD -> if (style.icon.isNullOrBlank()) {
        stringResource(R.string.notification_preset_summary_icon_default)
    } else {
        stringResource(R.string.notification_preset_summary_icon_custom)
    }

    NotificationMode.LIVE -> stringResource(
        R.string.notification_preset_summary_live,
        capsuleCharsLabel(style.capsuleMaxChars),
    )

    NotificationMode.ISLAND -> islandLayoutSummary(style)

    NotificationMode.TOAST -> stringResource(R.string.notification_preset_summary_toast)
}

@Composable
private fun islandLayoutSummary(style: NotificationStyle): String {
    val card = style.island.card
    val icon = stringResource(
        when (card.icon) {
            IslandCardIcon.LEFT -> R.string.notification_preset_layout_icon_left
            IslandCardIcon.RIGHT -> R.string.notification_preset_layout_icon_right
            IslandCardIcon.NONE -> R.string.notification_preset_layout_icon_none
        },
    )
    val lines = if (card.subtitleSource == IslandTextSource.NONE) {
        stringResource(R.string.notification_preset_layout_single)
    } else {
        stringResource(
            R.string.notification_preset_layout_lines,
            sourceShortLabel(card.titleSource),
            sourceShortLabel(card.subtitleSource),
        )
    }
    return stringResource(R.string.notification_preset_layout_summary, icon, lines)
}

@Composable
private fun capsuleCharsLabel(chars: Int?): String = when {
    chars == null -> stringResource(R.string.notification_style_capsule_chars_default)
    chars <= 0 -> stringResource(R.string.notification_style_capsule_chars_none)
    else -> stringResource(R.string.notification_style_capsule_chars_value, chars)
}

/** 文本来源的短标签（摘要里用，不是下拉项）。 */
@Composable
internal fun sourceShortLabel(source: IslandTextSource): String = stringResource(
    when (source) {
        IslandTextSource.CAPSULE -> R.string.island_card_source_capsule
        IslandTextSource.TITLE -> R.string.island_card_source_title
        IslandTextSource.TEXT -> R.string.island_card_source_text
        IslandTextSource.NONE -> R.string.island_card_source_none
    },
)
