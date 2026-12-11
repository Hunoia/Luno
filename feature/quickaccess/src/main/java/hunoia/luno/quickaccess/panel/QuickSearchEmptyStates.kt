package hunoia.luno.quickaccess.panel

import android.content.Context
import android.content.Intent
import androidx.activity.compose.ManagedActivityResultLauncher
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import hunoia.luno.config.model.BLANK_RECENT_APP_LIMIT
import hunoia.luno.config.model.BLANK_RECENT_LIMIT
import hunoia.luno.config.model.CARD_ITEM_LIMIT
import hunoia.luno.config.model.ClipboardEntry
import hunoia.luno.config.model.QuickSearchListStyle
import hunoia.luno.config.model.QuickSearchSettings
import hunoia.luno.config.model.SRC_ACTION
import hunoia.luno.config.model.SRC_APP
import hunoia.luno.config.model.SRC_CALENDAR
import hunoia.luno.config.model.SRC_CALL
import hunoia.luno.config.model.SRC_CLIP
import hunoia.luno.config.model.SRC_CONTACT
import hunoia.luno.config.model.SRC_FILE
import hunoia.luno.config.model.SRC_MUSIC
import hunoia.luno.config.model.SRC_SHORTCUT
import hunoia.luno.config.model.SRC_SMS
import hunoia.luno.config.model.allEngines
import hunoia.luno.config.model.effectiveTrigger
import hunoia.luno.config.model.visibleHistory
import hunoia.luno.core.domain.TextIcon
import hunoia.luno.quickaccess.R
import hunoia.luno.quickaccess.query.SearchAction
import hunoia.luno.quickaccess.query.SearchResult
import hunoia.luno.quickaccess.query.SearchSourceRegistry
import hunoia.luno.quickaccess.query.appDetailsAction
import hunoia.luno.quickaccess.query.clipResult
import hunoia.luno.search.searchSourceTitle
import hunoia.luno.ui.component.row.segmentedShape
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.permission.PermissionState
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SegmentedGap

/** 空态的权限快照与授权入口：只服务空态，不参与搜索。 */
internal class QuickSearchEmptyPerms(
    val grants: QuickSearchMediaGrants,
    val contacts: PermissionState,
    val calendar: PermissionState,
    val sms: PermissionState,
    val calls: PermissionState,
    val mediaLauncher: ManagedActivityResultLauncher<Array<String>, Map<String, Boolean>>,
    val ctx: Context,
    val onOpenAppSettings: () -> Unit,
)

/** 空态要上抛的动作，两种样式共用同一套回调。 */
internal class QuickSearchEmptyActions(
    val onQueryChange: (String) -> Unit,
    val onResultClick: (SearchResult, String) -> Unit,
    val onResultAction: (SearchAction, String) -> Unit,
    val onToggleResultPin: (String, String) -> Unit,
    val onTogglePin: (String) -> Unit,
    val onDeleteHistory: (String) -> Unit,
)

/**
 * 空输入态：剪贴板 / 搜索历史 / 最近应用，各来源缺权限时给授权入口。
 *
 * 数据组织（小节、条数上限、当前剪贴合并）只在这里做一次；平铺与大卡只换渲染器。
 * 锁屏只显剪贴占位（占剪贴节首条）。
 */
@Composable
internal fun QuickSearchEmptyList(
    settings: QuickSearchSettings,
    clipboardText: String?,
    recentClips: List<ClipboardEntry>,
    locked: Boolean,
    used: List<SearchResult>,
    queryText: String,
    menu: QuickSearchMenuState,
    resultPinnedKeys: Set<String>,
    pinnedKeys: Set<String>,
    perms: QuickSearchEmptyPerms,
    actions: QuickSearchEmptyActions,
    modifier: Modifier = Modifier,
) {
    val cards = settings.listStyle == QuickSearchListStyle.GroupedCards
    val clipLocked = settings.searchClipboard && locked
    val clipItems =
        remember(clipboardText, recentClips, pinnedKeys, settings.searchClipboard, locked) {
            if (settings.searchClipboard && !locked) {
                buildEmptyClipItems(clipboardText, recentClips, pinnedKeys)
            } else {
                emptyList()
            }
        }
    val sections =
        buildEmptySections(
            clipItems = clipItems,
            clipLocked = clipLocked,
            history = settings.visibleHistory(),
            used = used,
            grants = buildGrantSpecs(settings, perms),
            clipTitle = searchSourceTitle(SRC_CLIP),
            historyTitle = stringResource(R.string.search_card_history),
            appsTitle = stringResource(R.string.search_card_recent_apps),
            clipLimit = if (cards) CARD_ITEM_LIMIT else EMPTY_FLAT_CLIP_LIMIT,
            historyLimit = if (cards) CARD_ITEM_LIMIT else BLANK_RECENT_LIMIT,
            appLimit = if (cards) CARD_ITEM_LIMIT else BLANK_RECENT_APP_LIMIT,
        )
    if (sections.isEmpty()) {
        Spacer(modifier)
        return
    }
    if (cards) {
        QuickSearchEmptyCards(sections, queryText, menu, resultPinnedKeys, actions, modifier)
    } else {
        QuickSearchEmptyFlat(sections, queryText, menu, resultPinnedKeys, actions, modifier)
    }
}

/** 平铺空态：整列共用一套连续圆角，剪贴 / 历史 / 应用 / 授权各占自己的槽位。 */
@Composable
private fun QuickSearchEmptyFlat(
    sections: List<EmptySection>,
    queryText: String,
    menu: QuickSearchMenuState,
    resultPinnedKeys: Set<String>,
    actions: QuickSearchEmptyActions,
    modifier: Modifier,
) {
    val rows = remember(sections) { sections.flatMap { it.entries } }
    val total = rows.size
    val listState = rememberLazyListState()
    // 内容签名同搜索态：数量变不再抢滚动，只有内容身份变才钉回首项。
    val sig = signatureOf(rows.firstOrNull()?.key, rows.lastOrNull()?.key, total)
    LaunchedEffect(sig) {
        menu.clear()
        listState.scrollToItem(0)
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth().padding(horizontal = PageGutter).listFade(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(SegmentedGap, Alignment.Bottom),
        reverseLayout = true,
    ) {
        itemsIndexed(rows, key = { _, entry -> entry.key }) { pos, entry ->
            val shape = segmentedShape(total - 1 - pos, total)
            when (entry) {
                is EmptyEntry.Clip -> {
                    val result = remember(entry.text) { clipResult(entry.text) }
                    ClipboardRow(
                        text = entry.text,
                        shape = shape,
                        onClick = { actions.onQueryChange(backfillText(entry.text)) },
                        onLongClick = { menu.openResult(result) },
                        pinned = entry.pinned,
                        onTogglePin = { actions.onTogglePin(entry.text) },
                        menu = {
                            ResultActionMenu(
                                result = result,
                                query = queryText.trim(),
                                pinned = result.key in resultPinnedKeys,
                                expanded = menu.result?.key == result.key,
                                onDismiss = menu::dismiss,
                                onAction = actions.onResultAction,
                                onTogglePin = actions.onToggleResultPin,
                            )
                        },
                    )
                }

                is EmptyEntry.History -> HistoryRow(
                    text = entry.text,
                    shape = shape,
                    onClick = { actions.onQueryChange(backfillText(entry.text)) },
                    onLongClick = { actions.onDeleteHistory(entry.text) },
                )

                is EmptyEntry.App -> {
                    val details = entry.result.appDetailsAction()
                    ResultRow(
                        result = entry.result,
                        shape = shape,
                        onClick = { actions.onResultClick(entry.result, "") },
                        onLongClick = details?.let { action -> { actions.onResultAction(action, "") } },
                    )
                }

                is EmptyEntry.Grant -> HistoryRow(
                    text = entry.spec.label,
                    shape = shape,
                    icon = entry.spec.icon,
                    onClick = entry.spec.onClick,
                )

                EmptyEntry.Locked -> HistoryRow(
                    text = stringResource(R.string.quick_search_clipboard_locked),
                    shape = shape,
                    icon = LunoIcons.Lock,
                    onClick = {},
                )
            }
        }
    }
}

/** 大卡空态：一节一张卡，节内条目形态与搜索结果卡同口径（小卡 / 磁贴）。 */
@Composable
private fun QuickSearchEmptyCards(
    sections: List<EmptySection>,
    queryText: String,
    menu: QuickSearchMenuState,
    resultPinnedKeys: Set<String>,
    actions: QuickSearchEmptyActions,
    modifier: Modifier,
) {
    val listState = rememberLazyListState()
    val sig =
        signatureOf(
            sections.firstOrNull()?.key,
            sections.lastOrNull()?.key,
            sections.sumOf { it.entries.size },
        )
    LaunchedEffect(sig) {
        menu.clear()
        listState.scrollToItem(0)
    }
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxWidth().padding(horizontal = PageGutter).listFade(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(CardGroupGap, Alignment.Bottom),
        reverseLayout = true,
    ) {
        sections.forEach { section ->
            item(key = "empty-${section.key}") {
                GroupCard(title = section.title, icon = section.icon) {
                    CardRow(
                        items = section.entries,
                        key = { _, entry -> entry.key },
                    ) { entry ->
                        EmptyCardEntry(
                            entry = entry,
                            queryText = queryText,
                            menu = menu,
                            resultPinnedKeys = resultPinnedKeys,
                            actions = actions,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyCardEntry(
    entry: EmptyEntry,
    queryText: String,
    menu: QuickSearchMenuState,
    resultPinnedKeys: Set<String>,
    actions: QuickSearchEmptyActions,
) {
    when (entry) {
        is EmptyEntry.Clip -> {
            val result = remember(entry.text) { clipResult(entry.text) }
            ClipMiniCard(
                result = result,
                pinned = entry.pinned,
                queryText = queryText,
                resultPinned = result.key in resultPinnedKeys,
                menu = menu,
                onQueryChange = actions.onQueryChange,
                onResultAction = actions.onResultAction,
                onToggleResultPin = actions.onToggleResultPin,
                onToggleClipPin = { actions.onTogglePin(entry.text) },
            )
        }

        is EmptyEntry.History -> HistoryMiniCard(
            text = entry.text,
            menu = menu,
            onQueryChange = actions.onQueryChange,
            onDeleteHistory = actions.onDeleteHistory,
        )

        is EmptyEntry.App -> {
            val details = entry.result.appDetailsAction()
            // 磁贴没有三点：长按直接进应用详情（与平铺同口径）。
            ResultTile(
                result = entry.result,
                onClick = { actions.onResultClick(entry.result, "") },
                onLongClick = details?.let { action -> { actions.onResultAction(action, "") } },
            )
        }

        is EmptyEntry.Grant -> MiniCard(
            title = cardPreview(entry.spec.label),
            leading = {
                Icon(
                    imageVector = entry.spec.icon.vector,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            onClick = entry.spec.onClick,
        )

        EmptyEntry.Locked -> MiniCard(
            title = stringResource(R.string.quick_search_clipboard_locked),
            leading = {
                Icon(
                    imageVector = LunoIcons.Lock.vector,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
            onClick = {},
        )
    }
}

/** 各来源缺权限时的授权入口；媒体（音乐 + 文件）缺权限合成一条。 */
@Composable
private fun buildGrantSpecs(
    settings: QuickSearchSettings,
    perms: QuickSearchEmptyPerms,
): List<GrantSpec> {
    val specs = mutableListOf<GrantSpec>()
    if (settings.searchContacts && !perms.contacts.isGranted) {
        specs += GrantSpec(
            key = "contacts",
            sourceTitle = searchSourceTitle(SRC_CONTACT),
            icon = LunoIcons.Person,
            label = stringResource(R.string.quick_search_grant_contacts),
            onClick = {
                if (perms.contacts.deniedForever) {
                    perms.onOpenAppSettings()
                } else {
                    perms.contacts.launchPermissionRequest()
                }
            },
        )
    }
    // P3：媒体缺权限给一张（一次要三个），all-files 没开给一张（跳设置页）。
    if ((settings.searchMusic || settings.searchFiles) &&
        !(perms.grants.audio && perms.grants.images && perms.grants.video)
    ) {
        specs += GrantSpec(
            key = "media",
            sourceTitle = stringResource(R.string.search_source_media),
            icon = LunoIcons.MusicNote,
            label = stringResource(R.string.quick_search_grant_media),
            onClick = {
                if (perms.grants.mediaDeniedForever) {
                    perms.onOpenAppSettings()
                } else {
                    perms.mediaLauncher.launch(
                        arrayOf(
                            android.Manifest.permission.READ_MEDIA_AUDIO,
                            android.Manifest.permission.READ_MEDIA_IMAGES,
                            android.Manifest.permission.READ_MEDIA_VIDEO,
                        ),
                    )
                }
            },
        )
    }
    if (settings.searchFiles && !perms.grants.files) {
        specs += GrantSpec(
            key = "files",
            sourceTitle = searchSourceTitle(SRC_FILE),
            icon = LunoIcons.Description,
            label = stringResource(R.string.quick_search_grant_files),
            onClick = {
                runCatching {
                    perms.ctx.startActivity(
                        Intent(
                            android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                            "package:${perms.ctx.packageName}".toUri(),
                        ),
                    )
                }
            },
        )
    }
    // 日历/短信/通话：各给一张授权卡（不合并，用户定的）。
    if (settings.searchCalendar && !perms.calendar.isGranted) {
        specs += GrantSpec(
            key = "calendar",
            sourceTitle = searchSourceTitle(SRC_CALENDAR),
            icon = LunoIcons.DateRange,
            label = stringResource(R.string.quick_search_grant_calendar),
            onClick = {
                if (perms.calendar.deniedForever) {
                    perms.onOpenAppSettings()
                } else {
                    perms.calendar.launchPermissionRequest()
                }
            },
        )
    }
    if (settings.searchSms && !perms.sms.isGranted) {
        specs += GrantSpec(
            key = "sms",
            sourceTitle = searchSourceTitle(SRC_SMS),
            icon = LunoIcons.Message,
            label = stringResource(R.string.quick_search_grant_sms),
            onClick = {
                if (perms.sms.deniedForever) {
                    perms.onOpenAppSettings()
                } else {
                    perms.sms.launchPermissionRequest()
                }
            },
        )
    }
    if (settings.searchCalls && !perms.calls.isGranted) {
        specs += GrantSpec(
            key = "calls",
            sourceTitle = searchSourceTitle(SRC_CALL),
            icon = LunoIcons.Call,
            label = stringResource(R.string.quick_search_grant_calls),
            onClick = {
                if (perms.calls.deniedForever) {
                    perms.onOpenAppSettings()
                } else {
                    perms.calls.launchPermissionRequest()
                }
            },
        )
    }
    return specs
}

/**
 * 全空格输入态：标识提示（图标 来源名：标识），点即填入标识。
 * 空串走空态；删掉空格回去。标识关闭的来源/引擎跳过。
 */
@Composable
internal fun QuickSearchTriggerHints(
    settings: QuickSearchSettings,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hintSources = remember(settings) {
        val icons = mapOf(
            SRC_APP to LunoIcons.Apps,
            SRC_SHORTCUT to LunoIcons.Shortcut,
            SRC_ACTION to LunoIcons.PlayArrow,
            SRC_CONTACT to LunoIcons.Person,
            SRC_MUSIC to LunoIcons.MusicNote,
            SRC_FILE to LunoIcons.Description,
            SRC_CALENDAR to LunoIcons.DateRange,
            SRC_SMS to LunoIcons.Message,
            SRC_CALL to LunoIcons.Call,
            SRC_CLIP to LunoIcons.ContentPaste,
        )
        SearchSourceRegistry.all.mapNotNull { source ->
            val trigger = settings.effectiveTrigger(source.key)
            if (trigger.isBlank()) {
                null
            } else {
                Triple(
                    source.key,
                    trigger,
                    icons[source.key] ?: LunoIcons.Search,
                )
            }
        }
    }
    val hintEngines = remember(settings) {
        settings.allEngines()
            .filter { it.trigger.isNotBlank() }
            .map { it.name to it.trigger.trim() }
    }
    val hintTotal = hintSources.size + hintEngines.size
    if (hintTotal > 0) {
        val hintListState = rememberLazyListState()
        LaunchedEffect(hintTotal) { hintListState.scrollToItem(0) }
        LazyColumn(
            state = hintListState,
            modifier = modifier.fillMaxWidth().padding(horizontal = PageGutter).listFade(),
            contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(SegmentedGap, Alignment.Bottom),
            reverseLayout = true,
        ) {
            itemsIndexed(hintSources, key = { _, h -> "th-${h.first}" }) { idx, h ->
                val trigger = h.second
                HistoryRow(
                    text = "${hunoia.luno.search.searchSourceTitle(h.first)}：$trigger",
                    shape = segmentedShape(hintTotal - 1 - idx, hintTotal),
                    icon = h.third,
                    onClick = {
                        onQueryChange(backfillText(trigger))
                    },
                )
            }
            itemsIndexed(hintEngines, key = { _, e -> "te-${e.second}" }) { idx, e ->
                val trigger = e.second
                HistoryRow(
                    text = "${e.first}：$trigger",
                    shape = segmentedShape(hintTotal - 1 - hintSources.size - idx, hintTotal),
                    textIcon = e.first.firstOrNull()?.toString()?.let { TextIcon(it) },
                    onClick = {
                        onQueryChange(backfillText(trigger))
                    },
                )
            }
        }
    } else {
        Spacer(modifier)
    }
}
