package hunoia.luno.floatball.settings.alert

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.alert.AlertLayerCategory
import hunoia.luno.config.model.alert.AlertLibraryExport
import hunoia.luno.config.model.alert.AlertPreset
import hunoia.luno.core.domain.JsonSerializer
import hunoia.luno.ui.component.LunoActionBar
import hunoia.luno.ui.component.LunoActionBarItem
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.LunoMenuButton
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.MarkColorSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import hunoia.luno.floatball.R as FloatBallR

/**
 * 预设库（设置根目录的总管理入口）。
 *
 * - 我的预设：点行编辑；删除在预设编辑页的顶栏菜单里。
 * - 导入 / 导出收进顶栏菜单；新建走右下 FAB。
 * - 预设只服务到达提示 / 动作动效 / 触钮动效 / 外部效果调用；锁屏动画自包含，不进这里。
 */
@Composable
fun AlertPresetLibraryScreen(
    onBack: () -> Unit,
    onEditPreset: (String) -> Unit,
) {
    val editor = rememberAlertEditor()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    var busy by remember { mutableStateOf(false) }
    val menuState = rememberLunoMenuState()
    val library = editor.library
    var categoryFilter by remember { mutableStateOf<AlertLayerCategory?>(null) }
    val mine = library.userPresets()
        .filter { categoryFilter == null || categoryFilter in it.categories() }
    val singles = mine.filter { it.resolvedKind == hunoia.luno.config.model.alert.AlertPresetKind.Single }
    val combos = mine.filter { it.resolvedKind == hunoia.luno.config.model.alert.AlertPresetKind.Combo }

    fun createPreset() {
        if (busy) return
        busy = true
        val name = uniquePresetName(
            resources.getString(FloatBallR.string.float_ball_preset_default_name),
            library.presets.map { it.name },
        )
        val preset = newUserPreset(name)
        scope.launch {
            editor.commitLibrary { it.copy(presets = it.presets + preset) }
            busy = false
            onEditPreset(preset.id)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val payload = JsonSerializer.globalJson.encodeToString(
                library.toExport(System.currentTimeMillis()),
            )
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use {
                        it.write(payload.toByteArray(Charsets.UTF_8))
                    } ?: error("no stream")
                }.isSuccess
            }
            busy = false
            showAlertSettingsToast(
                context,
                resources.getString(
                    if (ok) {
                        FloatBallR.string.float_ball_preset_export_done
                    } else {
                        FloatBallR.string.float_ball_preset_export_failed
                    },
                ),
            )
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val decoded = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        val bytes = stream.readBytes()
                        if (bytes.size > AlertLibraryImportMaxBytes) error("file too large")
                        JsonSerializer.globalJson.decodeFromString<AlertLibraryExport>(
                            bytes.toString(Charsets.UTF_8),
                        )
                    }
                }.getOrNull()
            }
            val merged = decoded?.let { library.mergeImport(it) }
            if (decoded == null || merged == null) {
                busy = false
                showAlertSettingsToast(context, resources.getString(FloatBallR.string.float_ball_preset_import_failed))
                return@launch
            }
            val added = merged.presets.size - library.presets.size
            editor.commitLibrary { merged }
            busy = false
            showAlertSettingsToast(context, resources.getQuantityString(FloatBallR.plurals.float_ball_preset_import_done, added, added))
        }
    }

    LunoPage(
        title = stringResource(FloatBallR.string.float_ball_preset_library_title),
        onBack = onBack,
        bottomBar = { hazeState ->
            LunoActionBar(hazeState) {
                LunoActionBarItem(
                    onClick = ::createPreset,
                    icon = LunoIcons.Add,
                    contentDescription = stringResource(FloatBallR.string.float_ball_preset_new),
                )
            }
        },
        actions = {
            LunoMenuButton(state = menuState) {
                Icon(
                    imageVector = LunoIcons.MoreVert.vector,
                    contentDescription = stringResource(FloatBallR.string.float_ball_alert_more),
                )
            }
            LunoDropdownMenu(state = menuState) {
                LunoDropdownMenuItem(
                    text = stringResource(FloatBallR.string.float_ball_preset_export),
                    leadingIcon = { Icon(LunoIcons.FileDownload.vector, contentDescription = null) },
                    enabled = !busy,
                    onClick = {
                        exportLauncher.launch(
                            "luno-alert-effects-${System.currentTimeMillis()}.json",
                        )
                    },
                )
                LunoDropdownMenuItem(
                    text = stringResource(FloatBallR.string.float_ball_preset_import),
                    leadingIcon = { Icon(LunoIcons.FileOpen.vector, contentDescription = null) },
                    enabled = !busy,
                    onClick = {
                        // 部分文件管理器把 .json 报成 octet-stream，只认 json 会选不到文件。
                        importLauncher.launch(
                            arrayOf(
                                "application/json",
                                "text/plain",
                                "application/octet-stream",
                            ),
                        )
                    },
                )
            }
        },
    ) {
        list {
            lazy {
                item(key = "filter") {
                    AlertCategoryFilter(
                        selected = categoryFilter,
                        onSelect = { categoryFilter = it },
                    )
                }
                item(key = "singles") {
                    group(
                        title = stringResource(FloatBallR.string.float_ball_preset_group_single),
                        subtitle = stringResource(FloatBallR.string.float_ball_preset_group_single_hint),
                        badgeText = "${singles.size}",
                    ) {
                        if (singles.isEmpty()) {
                            row(
                                title = stringResource(FloatBallR.string.float_ball_preset_empty),
                                subtitle = stringResource(FloatBallR.string.float_ball_preset_empty_hint),
                            )
                        }
                        singles.forEach { preset ->
                            row(
                                title = preset.displayName(),
                                subtitle = "${preset.layerSummary()}  ${preset.categorySummary()}",
                                leading = { PresetSwatch(library.swatchFor(preset)) },
                                enabled = !busy,
                                onClick = { onEditPreset(preset.id) },
                            )
                        }
                    }
                }
                if (combos.isNotEmpty()) {
                    item(key = "combos") {
                        group(
                            title = stringResource(FloatBallR.string.float_ball_preset_group_combo),
                            subtitle = stringResource(FloatBallR.string.float_ball_preset_group_combo_hint),
                            badgeText = "${combos.size}",
                        ) {
                            combos.forEach { preset ->
                                row(
                                    title = preset.displayName(),
                                    subtitle = "${preset.layerSummary()}  ${preset.categorySummary()}",
                                    leading = { PresetSwatch(library.swatchFor(preset)) },
                                    enabled = !busy,
                                    onClick = { onEditPreset(preset.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 预设卡片左侧的小色块（调色板首色）；没有颜色时用主题主色。 */
@Composable
private fun PresetSwatch(colors: List<androidx.compose.ui.graphics.Color>) {
    Box(
        modifier = Modifier
            .size(MarkColorSize)
            .background(
                color = colors.firstOrNull() ?: MaterialTheme.colorScheme.primary,
                shape = CircleShape,
            ),
    )
}

/** 预设卡片色点：预设级调色板 → 层颜色 → 主题主色。 */
@Composable
private fun hunoia.luno.config.model.alert.AlertLibrary.swatchFor(
    preset: AlertPreset,
): List<androidx.compose.ui.graphics.Color> = preset.swatchColors(this, MaterialTheme.colorScheme.primary)

/** 卡片副标题的类别串（不依赖 Composable 上下文时用）。 */
@Composable
internal fun AlertPreset.categorySummary(): String {
    val parts = categories().map { stringResource(it.titleRes()) }
    return parts.joinToString(" · ")
}
