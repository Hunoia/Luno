package hunoia.luno.home.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.HomeTab
import hunoia.luno.core.extension.FeatureCatalog
import hunoia.luno.core.extension.SettingsEntry
import hunoia.luno.core.extension.SettingsGroup
import hunoia.luno.core.extension.SettingsSubtitle
import hunoia.luno.design.navigation.LocalNavController
import hunoia.luno.design.navigation.openPage
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.facade.LocalFacades
import hunoia.luno.facade.PrivilegedPermission
import hunoia.luno.home.R
import hunoia.luno.home.contentDescriptionRes
import hunoia.luno.home.toMainTab
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * 设置 tab：功能 / 效果 / 外链 / 动作 / 系统。
 *
 * 入口行来自各模块的 `SettingsContributor`（文案、图标、目标页都归自己），这里只按
 * 分组聚合渲染、点击 = `openPage(pageId)`。留在本页的只有真正带状态的控件：
 * 「只能从这里进入」的一级页、外链开关、字号调节。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSettingsTab(
    /** 主页功能区当前展示的卡片 id：同入口不重复出现，已在主页的卡在设置里隐藏。 */
    activeHomeCards: Set<String> = emptySet(),
    /**
     * 不在底栏、也没有越界路径的一级页：只剩这里一个入口，所以放在「功能」组顶部。
     *
     * 列表跟着编排走：给这页配好越界入口或放回底栏，这行自动消失。
     */
    pagesWithoutEntry: List<HomeTab> = emptyList(),
    /** 打开某个一级页（外壳切 tab）；设置页自己不出现在列表里。 */
    onOpenPage: (HomeTab) -> Unit = {},
) {
    val facades = LocalFacades.current
    val navController = LocalNavController.current
    val scope = rememberCoroutineScope()
    val advanced by TuneConfig.advanced.collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val context = LocalContext.current
    var showFontScale by remember { mutableStateOf(false) }
    var fontScale by remember { mutableFloatStateOf(facades.system.fontScale(context)) }
    var canWriteSystemSettings by remember {
        mutableStateOf(facades.system.canWriteSystemSettings(context))
    }
    var fontScalePermissionPending by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(resumeTick) {
        fontScale = facades.system.fontScale(context)
        canWriteSystemSettings = facades.system.canWriteSystemSettings(context)
        if (fontScalePermissionPending) {
            fontScalePermissionPending = false
            if (canWriteSystemSettings) showFontScale = true
        }
    }

    fun openFontScale() {
        if (canWriteSystemSettings) {
            showFontScale = true
            return
        }
        fontScalePermissionPending = true
        val intent = facades.system.privilegedPermissionIntent(
            context,
            PrivilegedPermission.WRITE_SYSTEM_SETTINGS,
        ) ?: run {
            fontScalePermissionPending = false
            return
        }
        runCatching { context.startActivity(intent) }
            .onFailure { fontScalePermissionPending = false }
    }

    fun commitFontScale(value: Float): Boolean {
        val ok = facades.system.setFontScale(context, value)
        if (ok) {
            fontScale = facades.system.fontScale(context)
        } else {
            showToast(R.string.font_scale_write_failed)
        }
        return ok
    }

    // 已在主页功能区展示的入口，设置里不再重复；从功能区移除后自动回来。
    val entries = remember(activeHomeCards) {
        FeatureCatalog.settings().filterNot { it.duplicateOfCard != null && it.duplicateOfCard in activeHomeCards }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LunoPageList(state = rememberLazyListState()) {
            section(
                key = "features",
                title = stringResource(R.string.action_settings_feature_group),
            ) {
                // 打不开的一级页（不在底栏、没有越界路径）：这里就是它唯一的入口，放在组顶部。
                // 设置页自己不出现在列表里——它住在自己里面，救不了自己。
                pagesWithoutEntry
                    .filterNot { it == HomeTab.Settings }
                    .forEach { tab ->
                        val main = tab.toMainTab()
                        row(
                            icon = main.icon,
                            title = stringResource(main.contentDescriptionRes),
                            subtitle = stringResource(R.string.page_entry_only_hint),
                            onClick = { onOpenPage(tab) },
                        )
                    }
                settingsRows(SettingsGroup.FEATURES, entries, navController::openPage)
            }
            section(
                key = "effects",
                title = stringResource(R.string.action_settings_effect_group),
            ) {
                settingsRows(SettingsGroup.EFFECTS, entries, navController::openPage)
            }
            section(
                key = "external_link",
                title = stringResource(R.string.action_settings_external_link_group),
            ) {
                switchRow(
                    title = stringResource(R.string.action_settings_external_link_title),
                    subtitle = stringResource(R.string.action_settings_external_link_hint),
                    checked = advanced.externalActionLink.enabled,
                    onCheckedChange = { checked ->
                        scope.launch { TuneConfig.updateAdvanced { it.copy(externalActionLink = it.externalActionLink.copy(enabled = checked)) } }
                    },
                )
                if (advanced.externalActionLink.enabled) {
                    switchRow(
                        title = stringResource(R.string.action_settings_external_link_inline_title),
                        subtitle = stringResource(R.string.action_settings_external_link_inline_hint),
                        checked = advanced.externalActionLink.inlineEnabled,
                        onCheckedChange = { checked ->
                            scope.launch { TuneConfig.updateAdvanced { it.copy(externalActionLink = it.externalActionLink.copy(inlineEnabled = checked)) } }
                        },
                    )
                }
                // 五个分组都要有出口：模块在任一组声明入口，这里不会悄悄吞掉。
                settingsRows(SettingsGroup.EXTERNAL_LINK, entries, navController::openPage)
            }
            section(
                key = "actions",
                title = stringResource(R.string.action_settings_action_group),
            ) {
                settingsRows(SettingsGroup.ACTIONS, entries, navController::openPage)
            }
            section(
                key = "system",
                title = stringResource(R.string.action_settings_system_group),
            ) {
                row(
                    icon = LunoIcons.TextFields,
                    title = stringResource(R.string.font_scale_entry),
                    subtitle = if (canWriteSystemSettings) {
                        stringResource(
                            R.string.font_scale_entry_summary,
                            (fontScale * 100f).roundToInt(),
                        )
                    } else {
                        stringResource(R.string.font_scale_need_permission)
                    },
                    onClick = ::openFontScale,
                )
                settingsRows(SettingsGroup.SYSTEM, entries, navController::openPage)
            }
        }

        if (showFontScale) {
            LunoSheet(
                onDismissRequest = { showFontScale = false },
                title = stringResource(R.string.font_scale_entry),
            ) {
                FontScaleControls(
                    current = fontScale,
                    onCommit = ::commitFontScale,
                )
            }
        }
    }
}

/** 一个分组里的全部入口行：文案 / 图标 / 副标题都取自声明方。 */
@Composable
private fun LunoGroupScope.settingsRows(
    group: SettingsGroup,
    entries: List<SettingsEntry>,
    onOpen: (String) -> Unit,
) {
    entries.filter { it.group == group }.forEach { entry ->
        SettingsRow(entry = entry, onOpen = onOpen)
    }
}

/**
 * 单行入口：副标题可能是静态资源，也可能是模块给的实时状态（计数 / 授权状态）。
 *
 * 两条分支各自独立组合，`liveSubtitle` 恒定时分支不会来回切换。
 */
@Composable
private fun LunoGroupScope.SettingsRow(
    entry: SettingsEntry,
    onOpen: (String) -> Unit,
) {
    val live = entry.liveSubtitle
    if (live == null) {
        row(
            key = entry.id,
            icon = LunoIcons.byId(entry.iconId),
            title = stringResource(entry.labelRes),
            subtitle = entry.subtitleRes?.let { stringResource(it) }.orEmpty(),
            onClick = { onOpen(entry.pageId) },
        )
    } else {
        val subtitle by live.collectAsStateWithLifecycle(initialValue = null)
        row(
            key = entry.id,
            icon = LunoIcons.byId(entry.iconId),
            title = stringResource(entry.labelRes),
            subtitle = subtitle?.resolve().orEmpty(),
            onClick = { onOpen(entry.pageId) },
        )
    }
}

@Composable
private fun SettingsSubtitle.resolve(): String = when (this) {
    is SettingsSubtitle.Text -> stringResource(res, *args.toTypedArray())
    is SettingsSubtitle.Plural -> pluralStringResource(res, count, count)
}
