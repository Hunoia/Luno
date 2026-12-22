package hunoia.luno.settings.action

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.bridge.system.AppIconPacks
import hunoia.luno.config.model.appearance.AppIconPackSettings
import hunoia.luno.core.domain.AppInfo
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.quickaccess.query.catalog.AlphabeticalSection
import hunoia.luno.quickaccess.query.catalog.AppCatalog
import hunoia.luno.quickaccess.query.catalog.AppDrawerSections
import hunoia.luno.settings.R
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.component.pressClickable
import hunoia.luno.ui.component.row.LunoInputRow
import hunoia.luno.ui.component.row.LunoSectionTitle
import hunoia.luno.ui.component.row.LunoSettingsRow
import hunoia.luno.ui.component.row.chunkedGroup
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.component.sheet.SheetBottomSearch
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.rememberAppDrawable
import hunoia.luno.ui.icon.rememberAppIconBitmap
import hunoia.luno.ui.icon.toIconBitmap
import hunoia.luno.ui.theme.AppIconDecodeSize
import hunoia.luno.ui.theme.CanvasStrokeWidth
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.PageMatchIconSize
import hunoia.luno.ui.theme.RowIconSize
import hunoia.luno.ui.theme.SheetContentBottomPadding
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.SheetListMaxHeight
import hunoia.luno.ui.theme.SmallShape
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 应用图标包：全局选一个已安装的图标包直接替换 App 图标，单个 App 可再覆盖。
 *
 * 只读系统里已安装的图标包（ADW / Nova / GO 等兼容格式），不导入本地文件。
 * 覆盖按包名生效，存「哪个包的哪个 drawable」；包卸载后回退全局包，再回退系统图标。
 */
@Composable
fun AppIconPackSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val iconPx = with(density) { AppIconDecodeSize.roundToPx() }
    val advanced by TuneConfig.advanced
        .collectAsStateWithLifecycle(initialValue = TuneConfig.latestAdvanced())
    val settings = advanced.ui.appIconPack

    var packs by remember { mutableStateOf<List<AppIconPacks.PackInfo>>(emptyList()) }
    var apps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var editing by remember { mutableStateOf<AppInfo?>(null) }
    var picking by remember { mutableStateOf<AppInfo?>(null) }

    fun update(transform: (AppIconPackSettings) -> AppIconPackSettings) {
        scope.launch {
            TuneConfig.updateAdvanced { current ->
                current.copy(ui = current.ui.copy(appIconPack = transform(current.ui.appIconPack)))
            }
        }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            packs = AppIconPacks.installed(context)
            apps =
                runCatching { AppCatalog.query(context, includeDisabled = false, systemVisibility = hunoia.luno.search.SearchCenter.latestShowSystemApps()).apps }
                    .getOrDefault(emptyList())
                    .sortedBy { it.label.lowercase() }
        }
    }

    var query by remember { mutableStateOf("") }
    val sections =
        remember(apps, query) {
            val keyword = query.trim()
            val filtered =
                if (keyword.isEmpty()) {
                    apps
                } else {
                    apps.filter {
                        it.label.contains(keyword, ignoreCase = true) ||
                            it.packageName.contains(keyword, ignoreCase = true)
                    }
                }
            AppDrawerSections.alphabeticalSectionsOf(filtered) { it.label }
        }
    val globalPackLabel =
        packs.firstOrNull { it.packageName == settings.packPackage }?.label
            ?: settings.packPackage

    AppIconPackListPage(
        onBack = onBack,
        packs = packs,
        settings = settings,
        globalPackLabel = globalPackLabel,
        sections = sections,
        query = query,
        onQueryChange = { query = it },
        iconPx = iconPx,
        onUpdate = ::update,
        onEdit = { editing = it },
    )

    editing?.let { app ->
        AppIconOverrideSheet(
            app = app,
            settings = settings,
            packLabel = globalPackLabel,
            onDismissRequest = { editing = null },
            onFollowPack = {
                update { current -> current.copy(overrides = current.overrides - app.packageName) }
                editing = null
            },
            onSystemIcon = {
                update { current ->
                    current.copy(overrides = current.overrides + (app.packageName to systemIconOverride()))
                }
                editing = null
            },
            onPickFromPack = {
                editing = null
                picking = app
            },
            onReset = {
                update { current -> current.copy(overrides = current.overrides - app.packageName) }
                editing = null
            },
        )
    }

    picking?.let { app ->
        AppIconDrawablePickerSheet(
            packPackage = settings.packPackage,
            onDismissRequest = { picking = null },
            onPick = { packPackage, drawableName ->
                update { current ->
                    current.copy(
                        overrides =
                        current.overrides + (app.packageName to appIconOverride(packPackage, drawableName)),
                    )
                }
                picking = null
            },
        )
    }
}

/** 系统图标覆盖的哨兵：packPackage 为 null。 */
private fun systemIconOverride() = hunoia.luno.config.model.appearance.AppIconOverride()

private fun appIconOverride(
    packPackage: String,
    drawableName: String,
) = hunoia.luno.config.model.appearance.AppIconOverride(packPackage = packPackage, drawableName = drawableName)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppIconPackListPage(
    onBack: () -> Unit,
    packs: List<AppIconPacks.PackInfo>,
    settings: AppIconPackSettings,
    globalPackLabel: String?,
    sections: List<AlphabeticalSection<AppInfo>>,
    query: String,
    onQueryChange: (String) -> Unit,
    iconPx: Int,
    onUpdate: ((AppIconPackSettings) -> AppIconPackSettings) -> Unit,
    onEdit: (AppInfo) -> Unit,
) {
    LunoPage(
        title = stringResource(R.string.app_icon_pack_title),
        onBack = onBack,
    ) {
        list {
            lazy {
                item {
                    group(title = stringResource(R.string.app_icon_pack_source)) {
                        row(
                            title = stringResource(R.string.app_icon_pack_system),
                            subtitle = stringResource(R.string.app_icon_pack_system_hint),
                            stateDescription =
                            if (settings.packPackage == null) {
                                stringResource(R.string.common_selected)
                            } else {
                                null
                            },
                            trailing = {
                                if (settings.packPackage == null) {
                                    Icon(
                                        LunoIcons.Check.vector,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(RowIconSize),
                                    )
                                }
                            },
                            onClick = { onUpdate { it.copy(packPackage = null) } },
                        )
                        if (packs.isEmpty()) {
                            row(
                                title = stringResource(R.string.app_icon_pack_empty),
                                subtitle = stringResource(R.string.app_icon_pack_empty_hint),
                                enabled = false,
                            )
                        } else {
                            packs.forEach { pack ->
                                val packIcon = remember(pack, iconPx) { pack.icon?.toIconBitmap(iconPx) }
                                row(
                                    title = pack.label,
                                    subtitle = pack.packageName,
                                    iconBitmap = packIcon,
                                    stateDescription =
                                    if (settings.packPackage == pack.packageName) {
                                        stringResource(R.string.common_selected)
                                    } else {
                                        null
                                    },
                                    trailing = {
                                        if (settings.packPackage == pack.packageName) {
                                            Icon(
                                                LunoIcons.Check.vector,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(RowIconSize),
                                            )
                                        }
                                    },
                                    onClick = { onUpdate { it.copy(packPackage = pack.packageName) } },
                                )
                            }
                        }
                    }
                }
                item {
                    group(title = stringResource(R.string.app_icon_pack_overrides)) {
                        row(
                            title = stringResource(R.string.app_icon_pack_reset_all),
                            subtitle = stringResource(R.string.app_icon_pack_reset_all_hint),
                            onClick = { onUpdate { AppIconPackSettings() } },
                        )
                    }
                }
                item(key = "appicon_search") {
                    LunoInputRow(
                        label = stringResource(R.string.app_icon_pack_search_app),
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = stringResource(R.string.app_icon_pack_search_app_hint),
                    )
                }
                if (sections.isEmpty()) {
                    item(key = "appicon_empty") {
                        EmptyState(
                            message = stringResource(R.string.app_icon_pack_no_match),
                            modifier = Modifier.padding(vertical = ListSpacing),
                        )
                    }
                }
                sections.forEach { section ->
                    stickyHeader(key = "appicon_header_${section.letter}") {
                        LunoSectionTitle(title = section.letter.toString())
                    }
                    chunkedGroup(section.items, "appicon_${section.letter}") { shape, _, app ->
                        val override = settings.overrides[app.packageName]
                        val subtitle =
                            when {
                                override == null -> {
                                    if (settings.packPackage == null) {
                                        stringResource(R.string.app_icon_pack_status_system)
                                    } else {
                                        stringResource(R.string.app_icon_pack_status_follow, globalPackLabel.orEmpty())
                                    }
                                }

                                override.packPackage == null ->
                                    stringResource(R.string.app_icon_pack_status_system)

                                else ->
                                    stringResource(
                                        R.string.app_icon_pack_status_override,
                                        override.drawableName.orEmpty(),
                                    )
                            }
                        LunoSettingsRow(
                            title = app.label.ifBlank { app.packageName },
                            subtitle = subtitle,
                            iconBitmap = rememberAppIconBitmap(app.packageName, app.userId, iconPx, app.className),
                            shape = shape,
                            onClick = { onEdit(app) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppIconOverrideSheet(
    app: AppInfo,
    settings: AppIconPackSettings,
    packLabel: String?,
    onDismissRequest: () -> Unit,
    onFollowPack: () -> Unit,
    onSystemIcon: () -> Unit,
    onPickFromPack: () -> Unit,
    onReset: () -> Unit,
) {
    val override = settings.overrides[app.packageName]
    val followsPack = override == null
    val isSystem = override?.packPackage == null && override != null
    val canPick = settings.packPackage != null
    LunoSheet(
        onDismissRequest = onDismissRequest,
        title = app.label.ifBlank { app.packageName },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(PageGutter),
        ) {
            group {
                row(
                    title = stringResource(R.string.app_icon_pack_follow),
                    subtitle = packLabel?.let {
                        stringResource(R.string.app_icon_pack_follow_hint, it)
                    }.orEmpty(),
                    trailing = { CheckMark(followsPack) },
                    onClick = onFollowPack,
                )
                row(
                    title = stringResource(R.string.app_icon_pack_status_system),
                    trailing = { CheckMark(isSystem) },
                    onClick = onSystemIcon,
                )
                row(
                    title = stringResource(R.string.app_icon_pack_pick_from_pack),
                    subtitle =
                    if (canPick) {
                        stringResource(R.string.app_icon_pack_pick_from_pack_hint)
                    } else {
                        stringResource(R.string.app_icon_pack_pick_need_pack)
                    },
                    enabled = canPick,
                    onClick = onPickFromPack,
                )
                if (!followsPack) {
                    row(
                        title = stringResource(R.string.app_icon_pack_reset_one),
                        onClick = onReset,
                    )
                }
            }
        }
    }
}

@Composable
private fun AppIconDrawablePickerSheet(
    packPackage: String?,
    onDismissRequest: () -> Unit,
    onPick: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val pack = packPackage
    var drawableNames by remember(pack) { mutableStateOf<List<String>>(emptyList()) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(pack) {
        drawableNames =
            withContext(Dispatchers.IO) {
                pack?.let {
                    runCatching { AppIconPacks.mapping(context, it)?.drawableNames }.getOrNull()
                }.orEmpty()
            }
    }
    val names =
        remember(drawableNames, query) {
            drawableNames.filter { query.isBlank() || it.contains(query.trim(), ignoreCase = true) }
        }
    LunoSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.app_icon_pack_pick_icon),
        // 搜索常显在底部悬浮胶囊里，图标网格留在正文。
        bottomBar = { haze ->
            if (pack != null && drawableNames.isNotEmpty()) {
                SheetBottomSearch(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(R.string.app_icon_pack_search_icon_hint),
                    hazeState = haze,
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetContentTopPadding, bottom = SheetContentBottomPadding),
            verticalArrangement = Arrangement.spacedBy(PageGutter),
        ) {
            if (pack == null || drawableNames.isEmpty()) {
                SheetHintText(stringResource(R.string.app_icon_pack_pick_need_pack))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = SheetListMaxHeight),
                    horizontalArrangement = Arrangement.spacedBy(PageGutter),
                    verticalArrangement = Arrangement.spacedBy(PageGutter),
                ) {
                    items(names, key = { it }) { name ->
                        PackIconCell(
                            packPackage = pack,
                            drawableName = name,
                            onClick = { onPick(pack, name) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PackIconCell(
    packPackage: String,
    drawableName: String,
    onClick: () -> Unit,
) {
    val context = LocalContext.current
    val sizePx = with(LocalDensity.current) { PageMatchIconSize.roundToPx() }
    val drawable = rememberAppDrawable("packicon/$packPackage/$drawableName") {
        AppIconPacks.drawable(context, packPackage, drawableName)
    }
    val bitmap = remember(drawable, sizePx) { drawable?.toIconBitmap(sizePx) }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(SmallShape)
            .border(CanvasStrokeWidth, MaterialTheme.colorScheme.outlineVariant, SmallShape)
            .pressClickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap = bitmap, contentDescription = drawableName, modifier = Modifier.size(PageMatchIconSize))
        }
    }
}

@Composable
private fun CheckMark(visible: Boolean) {
    if (!visible) return
    Icon(
        LunoIcons.Check.vector,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(RowIconSize),
    )
}

@Composable
private fun SheetHintText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = PageGutter),
    )
}
