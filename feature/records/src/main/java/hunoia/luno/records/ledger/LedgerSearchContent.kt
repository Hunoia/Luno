package hunoia.luno.records.ledger

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import hunoia.luno.config.model.records.LedgerDirection
import hunoia.luno.config.model.records.LedgerEntry
import hunoia.luno.config.model.records.LedgerSearchFilter
import hunoia.luno.config.model.records.LedgerSearchScope
import hunoia.luno.config.model.records.searchEntries
import hunoia.luno.records.R
import hunoia.luno.records.domain.LedgerCenter
import hunoia.luno.ui.component.LunoCapsuleSearch
import hunoia.luno.ui.component.PressFilterChip
import hunoia.luno.ui.component.feedback.EmptyState
import hunoia.luno.ui.component.menu.LunoDropdownMenu
import hunoia.luno.ui.component.menu.LunoDropdownMenuItem
import hunoia.luno.ui.component.menu.rememberLunoMenuState
import hunoia.luno.ui.component.page.LunoPageList
import hunoia.luno.ui.component.page.LunoPageRaw
import hunoia.luno.ui.component.swallowTouches
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.DockCapsuleHeight
import hunoia.luno.ui.theme.DockMaxWidth
import hunoia.luno.ui.theme.FilterRowVerticalPadding
import hunoia.luno.ui.theme.PageGutter
import java.time.LocalDate

/**
 * 记账页内搜索态：固定搜索胶囊 + 筛选行 + 按天结果。
 *
 * 顶栏由外壳整根隐藏，本内容自己从状态栏下方开始；筛选与匹配是 `:core:domain`
 * 的 [searchEntries]，**始终跨月**（「全部记录」口径）。退出走胶囊取消 / 系统返回。
 *
 * 结果列表与首页同一套 Luno 组卡：按天 `section`，行首 / 中 / 尾圆角与分块都由
 * `LunoPageList` 计算，不再手写「每行一张全圆角卡」。
 */
@Composable
internal fun LedgerSearchContent(
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit,
    onEditEntry: (LedgerEntry) -> Unit,
    onDeleteEntry: (LedgerEntry) -> Unit,
) {
    val config by LedgerCenter.config.collectAsStateWithLifecycle(
        initialValue = LedgerCenter.latestLedgerConfig(),
    )
    var query by rememberSaveable { mutableStateOf("") }
    var scope by rememberSaveable { mutableStateOf(LedgerSearchScope.ALL) }
    var categoryId by rememberSaveable { mutableStateOf<String?>(null) }
    var accountId by rememberSaveable { mutableStateOf<String?>(null) }
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    val filter = LedgerSearchFilter(
        query = query,
        scope = scope,
        categoryId = categoryId,
        accountId = accountId,
    )
    val results = remember(config, filter) { config.searchEntries(filter) }
    val resultsByDay = remember(results) { results.groupBy { it.occurredEpochDay } }
    val expenseMinor = remember(results) {
        results.sumOf { if (!it.isTransfer && it.direction == LedgerDirection.EXPENSE) it.amountMinor else 0L }
    }
    val incomeMinor = remember(results) {
        results.sumOf { if (!it.isTransfer && it.direction == LedgerDirection.INCOME) it.amountMinor else 0L }
    }
    // 内联组合 lambda 不捕获裸 Long（Kotlin 2.4 inliner 缺陷），摘要文案在外层先算好再传进 LunoPageList。
    val resultSummary = pluralStringResource(
        R.plurals.ledger_search_results,
        results.size,
        results.size,
        formatMinorAmount(expenseMinor),
        formatMinorAmount(incomeMinor),
    )
    val categoryOptions = remember(config) {
        config.definitions.filter { it.isCategory && !it.archived }.sortedBy { it.sortOrder }
    }
    val accountOptions = remember(config) {
        config.definitions.filter { it.isAccount && !it.archived }.sortedBy { it.sortOrder }
    }

    LunoPageRaw(modifier = modifier.fillMaxSize()) { env ->
        // 键盘收起后统一清焦点，本内容不自己 clearFocus。
        hunoia.luno.ui.component.input.ClearFocusOnImeHidden()
        // 搜索胶囊浮在结果列表之上、列表从它下面穿过：Haze 才有内容可糊（与主页停靠栏同观感）。
        val headerTopPadding = env.topPadding + DockCapsuleHeight + FilterRowVerticalPadding * 2
        Box(modifier = Modifier.fillMaxSize()) {
            LunoPageList(
                modifier = Modifier.fillMaxSize(),
                state = listState,
                topPadding = headerTopPadding,
                bottomContentPadding = ContentBottom,
            ) {
                block(key = "search-filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(FilterRowVerticalPadding)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LedgerSearchScope.entries.forEach { option ->
                                PressFilterChip(
                                    selected = scope == option,
                                    onClick = { scope = option },
                                    label = { Text(scopeLabel(option)) },
                                )
                            }
                            FilterMenuChip(
                                label = categoryId?.let { id -> categoryOptions.firstOrNull { it.id == id }?.name }
                                    ?: stringResource(R.string.ledger_filter_category),
                                selected = categoryId != null,
                                options = listOf(
                                    stringResource(R.string.ledger_filter_category_all) to { categoryId = null },
                                ) + categoryOptions.map { definition ->
                                    definition.name to { categoryId = definition.id }
                                },
                            )
                            FilterMenuChip(
                                label = accountId?.let { id -> accountOptions.firstOrNull { it.id == id }?.name }
                                    ?: stringResource(R.string.ledger_filter_account),
                                selected = accountId != null,
                                options = listOf(
                                    stringResource(R.string.ledger_filter_account_all) to { accountId = null },
                                ) + accountOptions.map { definition ->
                                    definition.name to { accountId = definition.id }
                                },
                            )
                        }
                        Text(
                            text = resultSummary,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (results.isEmpty()) {
                    block(key = "search-empty") {
                        EmptyState(message = stringResource(R.string.ledger_search_empty))
                    }
                } else {
                    val currentYear = LocalDate.now().year
                    resultsByDay.forEach { (day, dayEntries) ->
                        val date = LocalDate.ofEpochDay(day)
                        section(
                            key = "search-day-$day",
                            title = formatDayHeader(date, withYear = date.year != currentYear),
                        ) {
                            dayEntries.forEach { entry ->
                                item(key = "search-entry-${entry.id}") { shape ->
                                    LedgerEntryRow(
                                        shape = shape,
                                        entry = entry,
                                        config = config,
                                        onClick = { onEditEntry(entry) },
                                        onLongClick = { onDeleteEntry(entry) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // 搜索胶囊浮层：居中限宽与停靠栏 / 底栏搜索同几何；只拦胶囊矩形，胶囊外 gutter 透给列表。
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(
                        top = env.topPadding + FilterRowVerticalPadding,
                        start = PageGutter,
                        end = PageGutter,
                        bottom = FilterRowVerticalPadding,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                LunoCapsuleSearch(
                    query = query,
                    onQueryChange = { query = it },
                    placeholder = stringResource(R.string.ledger_search_hint),
                    onCancel = onDismiss,
                    cancelContentDescription = stringResource(R.string.ledger_search_cancel),
                    hazeState = env.hazeState,
                    focusRequester = focusRequester,
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = DockMaxWidth)
                        .height(DockCapsuleHeight)
                        .swallowTouches(),
                )
            }
        }
    }
}

/** 搜索方向 chip 的文案。 */
@Composable
private fun scopeLabel(scope: LedgerSearchScope): String = stringResource(
    when (scope) {
        LedgerSearchScope.ALL -> R.string.ledger_scope_all
        LedgerSearchScope.EXPENSE -> R.string.ledger_expense
        LedgerSearchScope.INCOME -> R.string.ledger_income
        LedgerSearchScope.TRANSFER -> R.string.ledger_transfer
    },
)

/** 带下拉菜单的筛选 chip：点按在 chip 下沿展开，选项即改筛选值。 */
@Composable
private fun FilterMenuChip(
    label: String,
    selected: Boolean,
    options: List<Pair<String, () -> Unit>>,
) {
    val menu = rememberLunoMenuState()
    var bounds by remember { mutableStateOf(Rect.Zero) }
    Box {
        PressFilterChip(
            selected = selected,
            onClick = { menu.openAt(bounds.bottomLeft) },
            label = { Text(label) },
            modifier = Modifier.onGloballyPositioned { bounds = it.boundsInWindow() },
        )
        LunoDropdownMenu(state = menu) {
            options.forEach { (text, onClick) ->
                LunoDropdownMenuItem(
                    text = text,
                    selected = text == label,
                    onClick = onClick,
                )
            }
        }
    }
}
