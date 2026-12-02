package hunoia.luno.ui.component.page

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hunoia.luno.ui.component.input.ModalImeFreeze
import hunoia.luno.ui.component.row.LunoGroupRows
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.component.row.MaxRowsPerLazyItem
import hunoia.luno.ui.component.row.chunkGroupNodes
import hunoia.luno.ui.theme.ContentBottom
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.appHazeSource

/**
 * 页面内容 DSL：长页面用 [LunoPageList]，内容按组 / 块声明，容器与边距由框架算。
 *
 * 组会在超过 [MaxRowsPerLazyItem] 时自动分块，每块一张完整卡片（ui-guidelines §3.2 第 10 条）。
 */
@Composable
inline fun LunoPageList(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentSpacing: Dp = ListSpacing,
    contentPadding: Dp = PageGutter,
    bottomContentPadding: Dp = ContentBottom,
    content: @Composable LunoPageListScope.() -> Unit,
) {
    val env = LocalLunoPageEnv.current
    // 内容回到顶部时顶栏自动展开（中部滚动保持收拢）。
    env?.bindTopBarExpand(state)
    // 本函数是 `inline`：页面 DSL 就内联在**页面内容的作用域**里，读到的状态变化会让整个页面
    // 作用域重组，这里每次都是全新的一份声明，不需要快照状态 / 槽位去「增量更新」。
    val scope = LunoPageListScope()
    scope.content()
    val blocks = scope.blocks.toList()
    // 输入弹窗打开期间冻结 IME 让位：模态弹窗背后页面不跟随键盘，避免列表闪动（§3.2-7）。
    val imeFrozen = ModalImeFreeze.active
    val listModifier = modifier
        .fillMaxSize()
        .then(if (imeFrozen) Modifier else Modifier.imePadding())
        .then(
            if (env?.hazeState != null) Modifier.appHazeSource(env.hazeState) else Modifier,
        )
        .then(
            if (env?.nestedScrollConnection != null) {
                Modifier.nestedScroll(env.nestedScrollConnection)
            } else {
                Modifier
            },
        )
        .then(
            if (env?.overscrollOpen != null && env.overscrollIndicator != null) {
                rememberOverscrollOpen(state, env.overscrollOpen, env.overscrollIndicator)
            } else {
                Modifier
            },
        )
    LazyColumn(
        modifier = listModifier,
        state = state,
        verticalArrangement = Arrangement.spacedBy(contentSpacing),
        contentPadding = PaddingValues(
            start = contentPadding,
            end = contentPadding,
            top = env?.topPadding ?: 0.dp,
            bottom = (env?.bottomPadding ?: 0.dp) + bottomContentPadding,
        ),
    ) {
        // `blocks` 每次页面组合都是新实例：LazyColumn 的 item provider 以内容 lambda 为键
        // （remember(state, content)），实例变化才会重建 provider —— 只写快照状态不行，
        // provider 不观察它，页面会停在旧内容（实测）。
        blocks.forEach { block -> block() }
    }
}

/**
 * 内容 DSL 的注册作用域。
 *
 * 构建器在 [LunoPageList] 的**页面作用域**里就地执行（`inline`），条件行读到的状态
 * 直接由页面作用域跟踪；行内容本身仍是 `@Composable`，行内状态变化只重组该行。
 *
 * 声明按**源顺序**追加进 [blocks]，每次页面组合都是一份全新的列表：没有「累加」状态，
 * 也就不存在「页面 DSL 重跑一遍把内容发两份」的问题。
 */
class LunoPageListScope @PublishedApi internal constructor() {
    /** 页面块（按声明顺序）。每次组合重建，不跨组合复用。 */
    @PublishedApi
    internal val blocks = mutableListOf<LazyListScope.() -> Unit>()

    /**
     * 任意自绘块：进页面列表的一个 item，不参与组计数。
     */
    @Composable
    inline fun block(key: Any? = null, crossinline content: @Composable () -> Unit) {
        blocks += { item(key = key) { content() } }
    }

    /** 兼容旧页面的单 item 写法；新页面优先用 [section] / [block]。 */
    @Composable
    inline fun item(key: Any? = null, crossinline content: @Composable () -> Unit) = block(key, content)

    /** 逃生口：直接写 `LazyListScope`（sticky header / 特殊列表）。 */
    @Composable
    inline fun lazy(noinline content: LazyListScope.() -> Unit) {
        blocks += content
    }

    /**
     * 页面级声明：一张组卡（超过 [MaxRowsPerLazyItem] 行自动分块，每块一个 item）。
     *
     * 只允许写在 `list { }` 顶层。`lazy { }` 里写它编译不过；写进 `item { }` / `block { }`
     * 会在**发射期**追加块，属于误用（可能让 provider 在测量期改声明）。
     */
    @Composable
    inline fun section(
        title: String = "",
        subtitle: String = "",
        key: Any? = null,
        badgeText: String? = null,
        badgeError: Boolean = false,
        noinline titleTrailing: @Composable () -> Unit = {},
        collapsible: Boolean = false,
        expanded: Boolean = true,
        noinline onToggle: () -> Unit = {},
        contentSpacing: Dp = hunoia.luno.ui.theme.SegmentedGap,
        titleBottomSpacing: Dp = ListSpacing,
        content: @Composable LunoGroupScope.() -> Unit,
    ) {
        // 就地收集：`section` 是 inline，分区体里的状态读取归属页面作用域，
        // 状态一变整页重跑，这里就会用新值重新收一遍行。
        val groupScope = LunoGroupScope()
        groupScope.content()
        val nodes = groupScope.nodes
        if (nodes.isEmpty()) return
        blocks += {
            // 折叠块不拆开：分块按「行数」计，整块并进下一块。
            chunkGroupNodes(nodes, MaxRowsPerLazyItem).forEachIndexed { chunkIndex, chunk ->
                val first = chunkIndex == 0
                val chunkKey = key?.let { "$it#$chunkIndex" }
                val chunkTitleTrailing: @Composable () -> Unit = if (first) titleTrailing else ({})
                item(key = chunkKey) {
                    LunoGroupRows(
                        title = if (first) title else "",
                        subtitle = if (first) subtitle else "",
                        badgeText = if (first) badgeText else null,
                        badgeError = badgeError,
                        titleTrailing = chunkTitleTrailing,
                        collapsible = collapsible,
                        expanded = expanded,
                        onToggle = onToggle,
                        contentSpacing = contentSpacing,
                        titleBottomSpacing = titleBottomSpacing,
                        nodes = chunk,
                    )
                }
            }
        }
    }
}

/** 短页面用 Column 内容容器（无惰性窗口）：组 / 块**当场渲染**，不做任何登记。 */
@Composable
fun LunoPageColumn(
    modifier: Modifier = Modifier,
    contentSpacing: Dp = ListSpacing,
    contentPadding: Dp = PageGutter,
    bottomContentPadding: Dp = ContentBottom,
    content: @Composable LunoPageColumnScope.() -> Unit,
) {
    val env = LocalLunoPageEnv.current
    // 内容回到顶部时顶栏自动展开（与 LunoPageList 同一条规则）；`column { }` 用 ScrollState，
    // 甩动（惯性）回顶也展开。短页面（内容不超一屏）value 恒 0，只有首帧对齐、无副作用。
    val scrollState = rememberScrollState()
    env?.bindTopBarExpand(scrollState)
    val scope = remember { LunoPageColumnScope() }
    // 输入弹窗打开期间冻结 IME 让位（同 [LunoPageList]）。
    val imeFrozen = ModalImeFreeze.active
    hunoia.luno.ui.component.LunoColumn(
        modifier = modifier
            .fillMaxSize()
            .then(if (imeFrozen) Modifier else Modifier.imePadding())
            .then(
                if (env?.hazeState != null) Modifier.appHazeSource(env.hazeState) else Modifier,
            )
            .then(
                if (env?.nestedScrollConnection != null) {
                    Modifier.nestedScroll(env.nestedScrollConnection)
                } else {
                    Modifier
                },
            )
            .then(
                if (env?.overscrollOpen != null && env.overscrollIndicator != null) {
                    rememberOverscrollOpen(scrollState, env.overscrollOpen, env.overscrollIndicator)
                } else {
                    Modifier
                },
            ),
        scrollState = scrollState,
        topPadding = env?.topPadding ?: 0.dp,
        bottomPadding = (env?.bottomPadding ?: 0.dp) + bottomContentPadding,
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(contentSpacing),
    ) {
        scope.content()
    }
}

/**
 * 短页面内容作用域：**全部当场渲染**。
 *
 * Column 不是惰性列表，既没有 item provider 也没有分块需求，所以这里不做「收集 → 发射」，
 * 从根上没有累积 / 重复登记问题。
 */
class LunoPageColumnScope internal constructor() {
    @Composable
    fun block(content: @Composable () -> Unit) {
        content()
    }

    /** 兼容旧页面的单块写法；新页面优先用 [section]。 */
    @Composable
    fun item(content: @Composable () -> Unit) = block(content)

    /** 一张组卡，当场渲染。 */
    @Composable
    inline fun section(
        title: String = "",
        subtitle: String = "",
        badgeText: String? = null,
        badgeError: Boolean = false,
        noinline titleTrailing: @Composable () -> Unit = {},
        collapsible: Boolean = false,
        expanded: Boolean = true,
        noinline onToggle: () -> Unit = {},
        contentSpacing: Dp = hunoia.luno.ui.theme.SegmentedGap,
        titleBottomSpacing: Dp = ListSpacing,
        content: @Composable LunoGroupScope.() -> Unit,
    ) {
        // 就地收集：块内状态读取要能让本函数重组并重渲染（不要抽成有返回值的子 Composable）。
        val groupScope = LunoGroupScope()
        groupScope.content()
        LunoGroupRows(
            title = title,
            subtitle = subtitle,
            badgeText = badgeText,
            badgeError = badgeError,
            titleTrailing = titleTrailing,
            collapsible = collapsible,
            expanded = expanded,
            onToggle = onToggle,
            contentSpacing = contentSpacing,
            titleBottomSpacing = titleBottomSpacing,
            nodes = groupScope.nodes,
        )
    }
}

/** 内容自己持有滚动与 `weight(1f)`：动作选择页、黑名单页。模板只给环境与整屏 Box。 */
@Composable
fun LunoPageRaw(
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.(LunoPageEnv) -> Unit,
) {
    val env = LocalLunoPageEnv.current ?: LunoPageEnv()
    androidx.compose.foundation.layout.Box(modifier = modifier.fillMaxSize()) {
        content(env)
    }
}
