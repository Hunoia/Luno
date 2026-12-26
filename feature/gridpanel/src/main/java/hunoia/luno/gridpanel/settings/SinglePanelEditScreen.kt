package hunoia.luno.gridpanel.settings

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.PanelKeyboardMode
import hunoia.luno.config.model.SinglePanel
import hunoia.luno.config.model.SinglePanelIds
import hunoia.luno.config.model.appearance.PanelAppearance
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.gridpanel.R
import hunoia.luno.gridpanel.SinglePanelCatalog
import hunoia.luno.gridpanel.domain.GridPanelCenter
import hunoia.luno.quickaccess.panel.QuickLauncherSettingsContent
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.group
import kotlinx.coroutines.launch

/**
 * 单功能面板设置：功能固定，不能改名 / 删除 / 切换功能。
 *
 * 只编辑该面板自己的外观（透明度 / 模糊 / 跟随触发点的边距）与该功能的设置；
 * 快速启动直接复用 [QuickLauncherSettingsContent]，不另写一套。
 */
@Composable
fun SinglePanelEditScreen(
    widgetId: String,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val landscape = LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    var loaded by remember { mutableStateOf(false) }
    var panel by remember(widgetId) { mutableStateOf<SinglePanel?>(null) }
    var globalAppearance by remember { mutableStateOf(PanelAppearance()) }
    LaunchedEffect(widgetId) {
        TuneConfig.action.collect { settings ->
            panel = SinglePanelCatalog.resolve(settings, widgetId)
            globalAppearance = settings.panelAppearance
            loaded = true
        }
    }

    val current = panel
    val title = SinglePanelCatalog.label(context, widgetId)
    if (current == null) {
        if (loaded) {
            LunoPage(
                title = title ?: stringResource(hunoia.luno.gridpanel.R.string.single_panel_function_missing),
                onBack = onBack,
            ) {
                column {
                    block {
                        EmptyState(message = stringResource(hunoia.luno.gridpanel.R.string.single_panel_function_missing))
                    }
                }
            }
        }
        return
    }

    fun update(transform: (SinglePanel) -> SinglePanel) {
        scope.launch {
            runCatching { GridPanelCenter.updateSinglePanel(widgetId, transform) }
        }
    }

    LunoPage(
        title = title ?: stringResource(hunoia.luno.gridpanel.R.string.single_panel_function_missing),
        onBack = onBack,
    ) {
        list(state = rememberLazyListState()) {
            lazy {
                item {
                    group {
                        switchRow(
                            title = stringResource(R.string.panel_keep_keyboard),
                            subtitle = stringResource(R.string.panel_keep_keyboard_hint),
                            checked = current.keyboardMode == PanelKeyboardMode.Keep,
                            onCheckedChange = { keep ->
                                update {
                                    it.copy(
                                        keyboardMode = if (keep) {
                                            PanelKeyboardMode.Keep
                                        } else {
                                            PanelKeyboardMode.Dismiss
                                        },
                                    )
                                }
                            },
                        )
                    }
                }
                item {
                    val ownAppearance = current.appearance
                    PanelAppearanceControls(
                        appearance = ownAppearance,
                        global = globalAppearance,
                        landscape = landscape,
                        onFollowGlobalChange = { follow ->
                            update { panel ->
                                panel.copy(
                                    appearance = if (follow) null else globalAppearance,
                                )
                            }
                        },
                        onCommit = { next -> update { it.copy(appearance = next) } },
                    )
                }

                if (widgetId == SinglePanelIds.QUICK_LAUNCH) {
                    item {
                        group(title = stringResource(hunoia.luno.gridpanel.R.string.single_panel_function)) {
                            item { _ ->
                                QuickLauncherSettingsContent()
                            }
                        }
                    }
                }
            }
        }
    }
}
