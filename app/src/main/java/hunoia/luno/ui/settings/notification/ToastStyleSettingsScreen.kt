package hunoia.luno.ui.settings.notification

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.R
import hunoia.luno.config.model.NotificationIslandStyle
import hunoia.luno.config.model.ToastPromptStyle
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.ui.component.page.LunoPage
import kotlinx.coroutines.launch

/**
 * Toast 提示的岛 / 胶囊样式编辑页（独立于全局通知样式、可配置）。
 *
 * 仅作用于「动作执行等非页面操作」提示（手势 / 悬浮球 / 快捷方式触发，含识别规则「直接
 * 执行提示」按规则覆盖强制岛 / 胶囊）。呈现方式由全局 `toastPresentation` 或规则覆盖决定；
 * 一旦落成岛 / 胶囊，岛展开停留 / 外发光 / 保留通知栏 / 拖拽分享 / 胶囊长度读这里的配置。
 *
 * **即时反馈不变量不在此编辑**（呈现器固定）：岛展开、胶囊不展开（模式语义）、3s 自动收起、
 * 通道 HIGH 静音。岛超时也固定 3s，故不显示「岛超时」行（区别于长期通知的样式编辑页）。
 */
@Composable
fun ToastStyleSettingsScreen(
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val style = advanced.notificationDisplay.toastStyle

    fun write(transform: (ToastPromptStyle) -> ToastPromptStyle) {
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                val settings = current.notificationDisplay
                current.copy(
                    notificationDisplay = settings.copy(
                        toastStyle = transform(settings.toastStyle),
                    ),
                )
            }
        }
    }

    LunoPage(
        title = stringResource(R.string.toast_style_title),
        onBack = onBack,
    ) {
        list {
            section(
                title = stringResource(R.string.toast_style_island_group),
                subtitle = stringResource(R.string.toast_style_island_group_hint),
            ) {
                dropdownRow(
                    title = stringResource(R.string.notification_display_island_expand_seconds),
                    subtitle = stringResource(R.string.toast_style_expand_seconds_hint),
                    options = listOf(
                        stringResource(R.string.notification_display_island_expand_3s),
                        stringResource(R.string.notification_display_island_expand_5s),
                        stringResource(R.string.notification_display_island_expand_10s),
                    ),
                    selectedIndex = NotificationIslandStyle.EXPAND_SECONDS_OPTIONS
                        .indexOf(style.island.expandSeconds).coerceAtLeast(0),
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
                switchRow(
                    title = stringResource(R.string.notification_display_island_outer_glow),
                    subtitle = stringResource(R.string.notification_display_island_outer_glow_hint),
                    checked = style.island.outerGlow,
                    onCheckedChange = { checked ->
                        write { it.copy(island = it.island.copy(outerGlow = checked)) }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_display_island_keep_shade),
                    subtitle = stringResource(R.string.notification_display_island_keep_shade_hint),
                    checked = style.island.keepShadeNotification,
                    onCheckedChange = { checked ->
                        write { it.copy(island = it.island.copy(keepShadeNotification = checked)) }
                    },
                )
                switchRow(
                    title = stringResource(R.string.notification_display_island_drag_share),
                    subtitle = stringResource(R.string.notification_display_island_drag_share_hint),
                    checked = style.island.dragShare,
                    onCheckedChange = { checked ->
                        write { it.copy(island = it.island.copy(dragShare = checked)) }
                    },
                )
            }
            section(
                title = stringResource(R.string.toast_style_capsule_group),
                subtitle = stringResource(R.string.toast_style_capsule_group_hint),
            ) {
                dropdownRow(
                    title = stringResource(R.string.notification_style_capsule_chars),
                    subtitle = stringResource(R.string.toast_style_capsule_chars_hint),
                    options = ToastPromptStyleCapsuleOptions.map { chars ->
                        stringResource(R.string.notification_style_capsule_chars_value, chars)
                    },
                    selectedIndex = ToastPromptStyleCapsuleOptions
                        .indexOf(style.capsuleMaxChars).coerceAtLeast(0),
                    onSelect = { index ->
                        write { it.copy(capsuleMaxChars = ToastPromptStyleCapsuleOptions[index]) }
                    },
                )
            }
        }
    }
}

/** toast 胶囊长度可选档（字符）：即时反馈比状态栏常驻宽，不含「不截断」0 档。 */
private val ToastPromptStyleCapsuleOptions = listOf(12, 16, 20, 24, 28)
