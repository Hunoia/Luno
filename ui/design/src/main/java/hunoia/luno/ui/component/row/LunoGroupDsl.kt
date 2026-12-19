package hunoia.luno.ui.component.row

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import hunoia.luno.config.model.ListStyle
import hunoia.luno.core.domain.TextIcon
import hunoia.luno.ui.component.input.LunoTextSlider
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.SegmentedGap

/** 组内一行的规格：位置与形状由 [LunoGroupRows] 统一注入，调用点不再传 `shape`。 */
@PublishedApi
internal class LunoRowSpec(
    val key: Any?,
    /**
     * 该行在「选中段切角」里的选中态；`null` = 不参与（组用普通分段形状）。
     *
     * 一组可见行**全部**带此标记时，组按 `selectedSegmentedShape(index, count, flags)`
     * 让相邻同状态行连成一段；混合组（部分行无标记）退回普通 [segmentedShape]。
     */
    val segmentFlag: Boolean? = null,
    val content: @Composable (Shape) -> Unit,
)

/**
 * 组内节点：一行，或一段可折叠的行（[LunoGroupScope.foldable]）。
 *
 * 折叠块必须由组自己渲染（包一层 [LunoExpandableContent]）：调用方按 `expanded` 条件
 * 注册行的话，组卡只能缩整卡高度，折叠块下面的行会瞬时跳位，和可展开卡片的观感对不上。
 */
@PublishedApi
internal sealed class LunoGroupNode {
    class Row(val spec: LunoRowSpec) : LunoGroupNode()

    class Fold(val expanded: Boolean, val rows: List<LunoRowSpec>) : LunoGroupNode()
}

/**
 * 组 DSL：声明式写行，组自己计数并算首 / 中 / 尾圆角。
 *
 * 构建器在容器组合作用域内执行，条件行（`if (state) row(...)`）会随同一批状态刷新；
 * 行内容仍是 `@Composable`，行内状态变化只重组该行。
 */
class LunoGroupScope @PublishedApi internal constructor() {
    @PublishedApi
    internal val nodes = mutableListOf<LunoGroupNode>()

    private fun add(
        key: Any?,
        segmentFlag: Boolean? = null,
        content: @Composable (Shape) -> Unit,
    ) {
        nodes += LunoGroupNode.Row(
            LunoRowSpec(key = key, segmentFlag = segmentFlag, content = content),
        )
    }

    /**
     * 一段可折叠的行（组内嵌套的折叠分区）。
     *
     * 与可展开动作卡同一个 [LunoExpandableContent]（`expandContentSpec` 弹簧、只动高度）：
     * 收起时内容保留到动画播完、由组卡裁切，块下面的行不会瞬时跳位。
     * 必须是 `inline`：`expanded` 与块内行的状态读取要归属调用方作用域，否则只重跑 lambda、
     * 收上来的行对不上（ui-guidelines §3 行 DSL inline 规则）。
     */
    @Composable
    inline fun foldable(expanded: Boolean, content: @Composable LunoGroupScope.() -> Unit) {
        val inner = LunoGroupScope()
        inner.content()
        val rows = inner.nodes.filterIsInstance<LunoGroupNode.Row>().map { it.spec }
        if (rows.isNotEmpty()) nodes += LunoGroupNode.Fold(expanded, rows)
    }

    /** 导航 / 设置行（等价于 [LunoSettingsRow]，shape 自动注入）。 */
    fun row(
        title: String,
        subtitle: String = "",
        icon: LunoIcon? = null,
        iconBitmap: ImageBitmap? = null,
        iconModel: Any? = null,
        textIcon: TextIcon? = null,
        iconColorFilter: ColorFilter? = null,
        subtitleColor: Color? = null,
        onClick: (() -> Unit)? = null,
        onLongClick: (() -> Unit)? = null,
        leading: (@Composable () -> Unit)? = null,
        trailing: (@Composable () -> Unit)? = null,
        enabled: Boolean = true,
        stateDescription: String? = null,
        muted: Boolean = false,
        key: Any? = null,
    ) = add(key) { shape ->
        LunoSettingsRow(
            title = title,
            subtitle = subtitle,
            icon = icon,
            iconBitmap = iconBitmap,
            iconModel = iconModel,
            textIcon = textIcon,
            iconColorFilter = iconColorFilter,
            subtitleColor = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = onClick,
            onLongClick = onLongClick,
            leading = leading,
            trailing = trailing,
            shape = shape,
            enabled = enabled,
            stateDescription = stateDescription,
            muted = muted,
        )
    }

    /** 单次动作行（点击即执行；shape 自动注入）。 */
    fun actionRow(
        title: String,
        onClick: () -> Unit,
        subtitle: String = "",
        icon: LunoIcon? = null,
        iconBitmap: ImageBitmap? = null,
        iconModel: Any? = null,
        textIcon: TextIcon? = null,
        iconColorFilter: ColorFilter? = null,
        subtitleColor: Color? = null,
        leading: (@Composable () -> Unit)? = null,
        trailing: (@Composable () -> Unit)? = null,
        onLongClick: (() -> Unit)? = null,
        enabled: Boolean = true,
        muted: Boolean = false,
        key: Any? = null,
    ) = add(key) { shape ->
        LunoActionRow(
            title = title,
            onClick = onClick,
            subtitle = subtitle,
            icon = icon,
            iconBitmap = iconBitmap,
            iconModel = iconModel,
            textIcon = textIcon,
            iconColorFilter = iconColorFilter,
            subtitleColor = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            leading = leading,
            trailing = trailing,
            onLongClick = onLongClick,
            shape = shape,
            enabled = enabled,
            muted = muted,
        )
    }

    /** 开关行（shape 自动注入）。 */
    fun switchRow(
        title: String,
        checked: Boolean,
        onCheckedChange: (Boolean) -> Unit,
        subtitle: String = "",
        icon: LunoIcon? = null,
        iconBitmap: ImageBitmap? = null,
        iconModel: Any? = null,
        textIcon: TextIcon? = null,
        subtitleColor: Color? = null,
        onClick: (() -> Unit)? = null,
        leading: (@Composable () -> Unit)? = null,
        enabled: Boolean = true,
        key: Any? = null,
    ) = add(key) { shape ->
        LunoSwitchRow(
            title = title,
            checked = checked,
            onCheckedChange = onCheckedChange,
            subtitle = subtitle,
            icon = icon,
            iconBitmap = iconBitmap,
            iconModel = iconModel,
            textIcon = textIcon,
            subtitleColor = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            onClick = onClick,
            leading = leading,
            shape = shape,
            enabled = enabled,
        )
    }

    /** 可选中行（单 / 多选，shape 自动注入）。 */
    fun selectableRow(
        selected: Boolean,
        onSelectedChange: (Boolean) -> Unit,
        title: String = "",
        subtitle: String = "",
        subtitleColor: Color? = null,
        headline: (@Composable () -> Unit)? = null,
        marquee: Boolean = false,
        icon: LunoIcon? = null,
        iconBitmap: ImageBitmap? = null,
        iconModel: Any? = null,
        textIcon: TextIcon? = null,
        leading: (@Composable () -> Unit)? = null,
        trailing: (@Composable () -> Unit)? = null,
        onLongClick: (() -> Unit)? = null,
        enabled: Boolean = true,
        singleSelect: Boolean = false,
        containerColor: Color? = null,
        selectedContainerColor: Color? = null,
        key: Any? = null,
    ) = add(key, segmentFlag = selected) { shape ->
        LunoSelectableRow(
            title = title,
            selected = selected,
            onSelectedChange = onSelectedChange,
            subtitle = subtitle,
            subtitleColor = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            headline = headline,
            marquee = marquee,
            icon = icon,
            iconBitmap = iconBitmap,
            iconModel = iconModel,
            textIcon = textIcon,
            leading = leading,
            trailing = trailing,
            onLongClick = onLongClick,
            shape = shape,
            enabled = enabled,
            singleSelect = singleSelect,
            containerColor = containerColor,
            selectedContainerColor = selectedContainerColor,
        )
    }

    /** 下拉单选行（shape 自动注入）。 */
    fun dropdownRow(
        title: String,
        options: List<String>,
        selectedIndex: Int,
        onSelect: (Int) -> Unit,
        subtitle: String? = null,
        enabled: Boolean = true,
        optionEnabled: (Int) -> Boolean = { true },
        key: Any? = null,
    ) = add(key) { shape ->
        LunoDropdownRow(
            title = title,
            options = options,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            subtitle = subtitle,
            enabled = enabled,
            optionEnabled = optionEnabled,
            shape = shape,
        )
    }

    /** 文本滑杆行（shape 自动注入）。 */
    fun sliderRow(
        value: Float,
        onValueChange: (Float) -> Unit,
        text: String,
        enabled: Boolean = true,
        sliderValueHint: Pair<String, String>? = null,
        valueDisplay: (@Composable (Float) -> String)? = null,
        onValueChangeFinished: (() -> Unit)? = null,
        valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
        steps: Int? = null,
        key: Any? = null,
    ) = add(key) { shape ->
        LunoTextSlider(
            value = value,
            onValueChange = onValueChange,
            text = text,
            shape = shape,
            enabled = enabled,
            sliderValueHint = sliderValueHint,
            valueDisplay = valueDisplay,
            onValueChangeFinished = onValueChangeFinished,
            valueRange = valueRange,
            steps = steps,
        )
    }

    /** 行内输入（shape 自动注入）。 */
    fun inputRow(
        label: String,
        value: String,
        onValueChange: (String) -> Unit,
        placeholder: String = "",
        subtitle: String = "",
        subtitleMaxLines: Int = 1,
        subtitleColor: Color? = null,
        isError: Boolean = false,
        singleLine: Boolean = true,
        focusRequester: FocusRequester? = null,
        keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
        keyboardActions: KeyboardActions = KeyboardActions.Default,
        trailing: (@Composable () -> Unit)? = null,
        insertRequest: String? = null,
        onInsertRequestConsumed: () -> Unit = {},
        key: Any? = null,
    ) = add(key) { shape ->
        LunoInputRow(
            label = label,
            value = value,
            onValueChange = onValueChange,
            placeholder = placeholder,
            subtitle = subtitle,
            subtitleMaxLines = subtitleMaxLines,
            subtitleColor = subtitleColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            isError = isError,
            singleLine = singleLine,
            focusRequester = focusRequester,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            trailing = trailing,
            insertRequest = insertRequest,
            onInsertRequestConsumed = onInsertRequestConsumed,
            shape = shape,
        )
    }

    /**
     * 逃生口：自定义行内容，仍拿到组算好的 [Shape]。
     * 复杂行（图表、编辑器、非标准容器）用它，不要回退到手写 `segmentedShape`。
     *
     * [segmentFlag] 非空时该行参与组级「选中段切角」（整组都带标记才生效）；自定义
     * 可选中行（自带 `LaunchedEffect` 等）用它，不必再手算 `selectedSegmentedShape`。
     */
    fun item(
        key: Any? = null,
        segmentFlag: Boolean? = null,
        content: @Composable (Shape) -> Unit,
    ) = add(key, segmentFlag, content)

    /** 无形状需求的自定义行（内容自己管容器）也可用这个别名。 */
    fun customRow(
        key: Any? = null,
        segmentFlag: Boolean? = null,
        content: @Composable (Shape) -> Unit,
    ) = item(key, segmentFlag, content)
}

/**
 * 渲染一张组卡（立即渲染）。
 *
 * **`group` 只有一个语义：当场画一张组卡**，不区分「声明」与「渲染」——
 * 所以它在 `list { }` / `column { }` 顶层、`block { }`、`item { }`、`Column { }`、
 * 弹层里都成立，不会出现「只往已发射的块里追加、内容静默消失」。
 *
 * 页面级声明一张会参与惰性分块（每 12 行一个 item）的组，用页面作用域的 `section { }`。
 */
@Composable
inline fun group(
    modifier: Modifier = Modifier,
    title: String = "",
    subtitle: String = "",
    badgeText: String? = null,
    badgeError: Boolean = false,
    noinline titleTrailing: @Composable () -> Unit = {},
    collapsible: Boolean = false,
    expanded: Boolean = true,
    noinline onToggle: () -> Unit = {},
    contentSpacing: Dp = SegmentedGap,
    titleBottomSpacing: Dp = ListSpacing,
    content: @Composable LunoGroupScope.() -> Unit,
) {
    // 行必须在本函数的组合作用域里收集：组体里的状态读取（开关的 checked、条件行的 if）
    // 要能让本函数重组并重渲染。抽成有返回值的中间 Composable 会把读取锁进那个子作用域，
    // 它算出的新行被丢弃，表现就是「开关点了没反应 / 展开只动箭头不动内容」。

    val scope = LunoGroupScope()
    scope.content()

    LunoGroupRows(
        modifier = modifier,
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
        nodes = scope.nodes,
    )
}

/**
 * `ColumnScope` 里的同语义重载（`block { Column { … } }` 这类结构、自绘块内部用）。
 *
 * 与顶层 [group] 完全等价：都当场渲染，不做任何页面级注册。
 */
@Composable
inline fun androidx.compose.foundation.layout.ColumnScope.group(
    modifier: Modifier = Modifier,
    title: String = "",
    subtitle: String = "",
    badgeText: String? = null,
    badgeError: Boolean = false,
    noinline titleTrailing: @Composable () -> Unit = {},
    collapsible: Boolean = false,
    expanded: Boolean = true,
    noinline onToggle: () -> Unit = {},
    contentSpacing: Dp = SegmentedGap,
    titleBottomSpacing: Dp = ListSpacing,
    content: @Composable LunoGroupScope.() -> Unit,
) {
    // 同顶层 group：就地收集，状态读取留在本作用域。

    val scope = LunoGroupScope()
    scope.content()

    LunoGroupRows(
        modifier = modifier,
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
        nodes = scope.nodes,
    )
}

/**
 * 把组 DSL 收集到的节点渲染成一张组卡；形状按**可见行**的下标自动计算。
 *
 * 折叠块收起时它的行仍然参与「展开态」的形状计算（[foldShapes]），块本身由
 * [LunoExpandableContent] 在退出动画播完后移除；块之后的行按收起后的序列拿形状。
 */
@Composable
@PublishedApi
internal fun LunoGroupRows(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String,
    badgeText: String?,
    badgeError: Boolean,
    titleTrailing: @Composable () -> Unit,
    collapsible: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    contentSpacing: Dp,
    titleBottomSpacing: Dp,
    nodes: List<LunoGroupNode>,
) {
    val visibleRows = buildList {
        nodes.forEach { node ->
            when (node) {
                is LunoGroupNode.Row -> add(node.spec)
                is LunoGroupNode.Fold -> if (node.expanded) addAll(node.rows)
            }
        }
    }
    if (visibleRows.isEmpty()) return
    // 可见序列的形状（隐藏行拿不到）与「全展开」序列的兜底形状（折叠块退场途中用）。
    // 整组可见行都带选中标记时按选中段切角（相邻同状态连成一段），否则用普通分段形状。
    fun shapesFor(rows: List<LunoRowSpec>): Map<LunoRowSpec, Shape> {
        val flags = rows.map { it.segmentFlag }
        val useSelected = flags.all { it != null }
        return rows
            .mapIndexed { index, spec ->
                spec to if (useSelected) {
                    selectedSegmentedShape(index, rows.size, flags.map { it == true })
                } else {
                    segmentedShape(index, rows.size)
                }
            }
            .toMap()
    }

    val visibleShapes = shapesFor(visibleRows)
    val allRows = buildList {
        nodes.forEach { node ->
            when (node) {
                is LunoGroupNode.Row -> add(node.spec)
                is LunoGroupNode.Fold -> addAll(node.rows)
            }
        }
    }
    val fallbackShapes = shapesFor(allRows)
    val rowIndex = allRows.withIndex().associate { (index, spec) -> spec to index }
    fun shapeOf(spec: LunoRowSpec): Shape = visibleShapes[spec] ?: fallbackShapes.getValue(spec)
    val divided = LocalListStyle.current == ListStyle.CardDivided
    LunoGroup(
        modifier = modifier,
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
    ) {
        nodes.forEach { node ->
            when (node) {
                is LunoGroupNode.Row -> key(node.spec.key ?: rowIndex.getValue(node.spec)) {
                    node.spec.content(shapeOf(node.spec))
                }

                is LunoGroupNode.Fold -> LunoExpandableContent(expanded = node.expanded) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = if (divided) {
                            Arrangement.Top
                        } else {
                            Arrangement.spacedBy(contentSpacing)
                        },
                    ) {
                        node.rows.forEach { spec ->
                            key(spec.key ?: rowIndex.getValue(spec)) {
                                spec.content(shapeOf(spec))
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * 把节点按 [MaxRowsPerLazyItem] 分块（折叠块不拆开：整块并进下一块）。
 *
 * 每个 item 只放少量行，节点高度远低于设备合成上限；折叠块本身是一个子节点，
 * 拆开会让同一块的形状与顺序错乱。
 */
@PublishedApi
internal fun chunkGroupNodes(
    nodes: List<LunoGroupNode>,
    maxRows: Int,
): List<List<LunoGroupNode>> {
    val chunks = mutableListOf<List<LunoGroupNode>>()
    val current = mutableListOf<LunoGroupNode>()
    var rowsInCurrent = 0
    nodes.forEach { node ->
        val size = when (node) {
            is LunoGroupNode.Row -> 1
            is LunoGroupNode.Fold -> node.rows.size
        }
        if (rowsInCurrent > 0 && rowsInCurrent + size > maxRows) {
            chunks += current.toList()
            current.clear()
            rowsInCurrent = 0
        }
        current += node
        rowsInCurrent += size
    }
    if (current.isNotEmpty()) chunks += current.toList()
    return chunks
}
