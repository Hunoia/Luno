package hunoia.luno.quickaccess.panel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import hunoia.luno.config.model.CARD_ITEM_LIMIT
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
import hunoia.luno.quickaccess.R
import hunoia.luno.quickaccess.query.SOURCE_CALC
import hunoia.luno.quickaccess.query.SOURCE_ENGINE
import hunoia.luno.quickaccess.query.SOURCE_URL
import hunoia.luno.quickaccess.query.SearchAction
import hunoia.luno.quickaccess.query.SearchResult
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.PageGutter

/**
 * 有图标的结果用竖版磁贴（图标上、名字下）；其余源与文本类条目用胶囊 / 底片小卡。
 * 与 HEAD 的分档一致，只有磁贴改成每卡两行、等高。
 */
private val TileSources = setOf(
    SRC_APP,
    SRC_SHORTCUT,
    SRC_ACTION,
    SRC_CONTACT,
    SRC_MUSIC,
)

private fun sourceIcon(key: String): LunoIcon = when (key) {
    SRC_APP -> LunoIcons.Apps
    SRC_SHORTCUT -> LunoIcons.Shortcut
    SRC_ACTION -> LunoIcons.PlayArrow
    SRC_CONTACT -> LunoIcons.Person
    SRC_MUSIC -> LunoIcons.MusicNote
    SRC_FILE -> LunoIcons.Description
    SRC_CALENDAR -> LunoIcons.DateRange
    SRC_SMS -> LunoIcons.Message
    SRC_CALL -> LunoIcons.Call
    SRC_CLIP -> LunoIcons.ContentPaste
    else -> LunoIcons.Search
}

@Composable
private fun cardTitle(key: String): String = when (key) {
    SOURCE_CALC -> stringResource(R.string.search_card_calculator)
    SOURCE_URL -> stringResource(R.string.search_card_url)
    SOURCE_ENGINE -> stringResource(R.string.search_card_engine)
    else -> hunoia.luno.search.searchSourceTitle(key)
}

/**
 * 分桶：主点击是回填的结果（剪贴类）单独成桶，其余按 source 聚合；
 * 桶序 = 该源在排序结果里的首次出现位置（计算器置头、引擎垫底的排序语义自动保留）。
 * 桶内保持排序序，截到 [CARD_ITEM_LIMIT]。
 */
private fun List<SearchResult>.bucketBySource(): List<Pair<String, List<SearchResult>>> {
    val order = mutableListOf<String>()
    val buckets = linkedMapOf<String, MutableList<SearchResult>>()
    for (result in this) {
        val key = if (result.primary is SearchAction.SetQuery) SRC_CLIP else result.source
        buckets.getOrPut(key) {
            order.add(key)
            mutableListOf()
        }.add(result)
    }
    return order.map { key -> key to buckets.getValue(key).take(CARD_ITEM_LIMIT) }
}

/**
 * 大卡片风格的搜索结果列表：历史卡贴底（点即回填，优先级不变），随后剪贴卡与各内容源卡，
 * 引擎卡按排序语义自然垫顶。磁贴 / 小卡每卡两行，胶囊单行横滚，都不与外层竖向滚动抢手势。
 */
@Composable
internal fun QuickSearchGroupedCards(
    results: List<SearchResult>,
    matches: List<String>,
    queryText: String,
    menu: QuickSearchMenuState,
    resultPinnedKeys: Set<String>,
    pinnedKeys: Set<String>,
    onQueryChange: (String) -> Unit,
    onResultClick: (SearchResult, String) -> Unit,
    onResultAction: (SearchAction, String) -> Unit,
    onToggleResultPin: (String, String) -> Unit,
    onTogglePin: (String) -> Unit,
    onDeleteHistory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val buckets = remember(results) { results.bucketBySource() }
    val listState = rememberLazyListState()
    // 受控滚动与平铺同口径：内容签名变化即钉回第 0 项（reverseLayout 下 = 最贴输入框）。
    val contentSig = signatureOf(
        results.firstOrNull()?.key,
        results.lastOrNull()?.key,
        buckets.size * 31 + matches.size,
    )
    LaunchedEffect(contentSig) {
        // 菜单挂在条目上：结果换了就收掉，避免浮层锚在已消失的条目上。
        menu.clear()
        listState.scrollToItem(0)
    }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PageGutter)
            .listFade(),
        contentPadding = PaddingValues(top = 12.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(CardGroupGap, Alignment.Bottom),
        reverseLayout = true,
    ) {
        if (matches.isNotEmpty()) {
            item(key = "card-history") {
                GroupCard(
                    title = stringResource(R.string.search_card_history),
                    icon = LunoIcons.Search,
                ) {
                    CardRow(
                        items = matches.take(CARD_ITEM_LIMIT),
                        key = { _, h -> "h#$h" },
                    ) { h ->
                        HistoryMiniCard(
                            text = h,
                            menu = menu,
                            onQueryChange = onQueryChange,
                            onDeleteHistory = onDeleteHistory,
                        )
                    }
                }
            }
        }
        buckets.forEach { (source, items) ->
            item(key = "card-$source") {
                ResultGroupCard(
                    source = source,
                    results = items,
                    queryText = queryText,
                    menu = menu,
                    resultPinnedKeys = resultPinnedKeys,
                    pinnedKeys = pinnedKeys,
                    onQueryChange = onQueryChange,
                    onResultClick = onResultClick,
                    onResultAction = onResultAction,
                    onToggleResultPin = onToggleResultPin,
                    onTogglePin = onTogglePin,
                )
            }
        }
    }
}

/** 单张结果卡：剪贴＝底片小卡（三点切固定），磁贴来源＝竖版磁贴，其余＝胶囊。 */
@Composable
private fun ResultGroupCard(
    source: String,
    results: List<SearchResult>,
    queryText: String,
    menu: QuickSearchMenuState,
    resultPinnedKeys: Set<String>,
    pinnedKeys: Set<String>,
    onQueryChange: (String) -> Unit,
    onResultClick: (SearchResult, String) -> Unit,
    onResultAction: (SearchAction, String) -> Unit,
    onToggleResultPin: (String, String) -> Unit,
    onTogglePin: (String) -> Unit,
) {
    // key 只由内容决定、不带 idx（重排时整列 key 失效会全重建闪一下）；重复项由
    // stableKeys 补 ~n 保唯一，与平铺路径同口径。
    val keys = remember(results) { stableKeys(results.map { it.key }) }
    GroupCard(title = cardTitle(source), icon = sourceIcon(source)) {
        when {
            source == SRC_CLIP -> CardRow(
                items = results,
                key = { idx, _ -> keys[idx] },
            ) { result ->
                val setQuery = (result.primary as? SearchAction.SetQuery)?.text.orEmpty()
                ClipMiniCard(
                    result = result,
                    pinned = setQuery.trim() in pinnedKeys,
                    queryText = queryText,
                    resultPinned = result.key in resultPinnedKeys,
                    menu = menu,
                    onQueryChange = onQueryChange,
                    onResultAction = onResultAction,
                    onToggleResultPin = onToggleResultPin,
                    onToggleClipPin = { onTogglePin(setQuery) },
                )
            }

            source in TileSources -> CardRow(
                items = results,
                key = { idx, _ -> keys[idx] },
            ) { result ->
                Box {
                    ResultTile(
                        result = result,
                        onClick = { onResultClick(result, queryText.trim()) },
                        onLongClick = { menu.openResult(result) },
                    )
                    // 长按条目弹的菜单沿用 ResultActionMenu；锚在条目上，内容与平铺一致。
                    ResultActionMenu(
                        result = result,
                        query = queryText.trim(),
                        pinned = result.key in resultPinnedKeys,
                        expanded = menu.result?.key == result.key,
                        onDismiss = menu::dismiss,
                        onAction = onResultAction,
                        onTogglePin = onToggleResultPin,
                    )
                }
            }

            else -> CardRow(
                items = results,
                key = { idx, _ -> keys[idx] },
            ) { result ->
                Box {
                    ResultChip(
                        result = result,
                        onClick = { onResultClick(result, queryText.trim()) },
                        onLongClick = { menu.openResult(result) },
                    )
                    ResultActionMenu(
                        result = result,
                        query = queryText.trim(),
                        pinned = result.key in resultPinnedKeys,
                        expanded = menu.result?.key == result.key,
                        onDismiss = menu::dismiss,
                        onAction = onResultAction,
                        onTogglePin = onToggleResultPin,
                    )
                }
            }
        }
    }
}
