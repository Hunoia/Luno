package hunoia.luno.ui.component.row

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import hunoia.luno.config.model.ListStyle
import hunoia.luno.ui.theme.BadgeVerticalPadding
import hunoia.luno.ui.theme.CapsuleShape
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.ConnectionRadius
import hunoia.luno.ui.theme.ContainerRadius
import hunoia.luno.ui.theme.ListSpacing
import hunoia.luno.ui.theme.MotionSubtle
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SegmentedGap
import hunoia.luno.ui.theme.cardSurfaceColor
import hunoia.luno.ui.theme.containerShape
import hunoia.luno.ui.theme.groupItemShape

private val GroupSubtitlePadding =
    PaddingValues(start = PageGutter, end = PageGutter, bottom = CardInnerSpacing)

/**
 * 分组内第 index 项（共 [count] 项）的圆角：组首/组尾走 [ContainerRadius]，
 * 中间走 [ConnectionRadius]。
 *
 * 必须由调用方传给行组件的 `shape`：[LunoGroup] 的 content 是裸 `ColumnScope`
 * 插槽，拿不到子项数量与下标，子项还可能是卡/编辑器/`AnimatedVisibility`。
 * 行列表用 `forEachIndexed` 配 `segmentedShape(index, count)`。
 */
fun segmentedShape(index: Int, count: Int): Shape {
    val isSingle = count <= 1
    val top = if (isSingle || index == 0) ContainerRadius else ConnectionRadius
    val bottom = if (isSingle || index == count - 1) ContainerRadius else ConnectionRadius
    // 位置随形状透传：大卡分割线风格靠它判断条目上方是否还有条目（含选中段切角）。
    return groupItemShape(
        index = index,
        topStart = top,
        topEnd = top,
        bottomStart = bottom,
        bottomEnd = bottom,
    )
}

/**
 * 分段行的「裸行」变体（配合 [LunoGroup] 使用）：在调用方的组合里注册行，
 * 再交给 [SegmentedRows] 直接 emit 到当前 `ColumnScope`。
 *
 * 用在 `group { }` DSL 覆盖不到的地方（夹在自定义内容里、需要跨 Composable 传 rows）。
 * 注册和 emit 都发生在调用方，因此「选择项 / 开关 + 它驱动的条件行」一定同批刷新；
 * 返回值必须被使用（[SegmentedRows]），所以这层也不会被跳过。
 */
@Composable
fun segmentedRows(
    content: @Composable SegmentedGroupScope.() -> Unit,
): List<@Composable (Shape) -> Unit> {
    val scope = SegmentedGroupScope()
    scope.content()
    return scope.items
}

/** 把 [segmentedRows] 注册的行按顺序 emit 到当前 `ColumnScope`，形状按实际条目总数算。 */
@Composable
fun ColumnScope.SegmentedRows(rows: List<@Composable (Shape) -> Unit>) {
    rows.forEachIndexed { index, row -> row(segmentedShape(index, rows.size)) }
}

class SegmentedGroupScope internal constructor() {
    internal val items = mutableListOf<@Composable (Shape) -> Unit>()

    fun item(content: @Composable (Shape) -> Unit) {
        items += content
    }
}

/** 组内条目的四角半径。可展开组头要对底部半径做动画，先取角再建 Shape。 */
data class GroupItemCorners(
    val topStart: Dp,
    val topEnd: Dp,
    val bottomStart: Dp,
    val bottomEnd: Dp,
) {
    fun shape(): Shape = containerShape(topStart, topEnd, bottomStart, bottomEnd)

    /** 带组内位置的形状：大卡分割线靠 [index] 判断条目上方是否还有条目。 */
    fun shape(index: Int): Shape = groupItemShape(index, topStart, topEnd, bottomStart, bottomEnd)
}

/**
 * 可选中列表里第 index 项的圆角：按**选中段**而不是位置切角。
 *
 * 相邻同状态的行连成一段，段内边用 [ConnectionRadius] 缝合，段外边用
 * [ContainerRadius]，避免选中底色以方角渗进未选邻居。
 * `flags` 为 null 时退化为 [segmentedShape]。
 *
 * [mergedTop] / [mergedBottom] 强制该边与相邻行缝合，用于「可展开组头 +
 * 子项」这类不同状态但必须共用同一分段块的场景；展开态组头不能被选中态
 * 切角切开。
 */
fun selectedSegmentedShape(
    index: Int,
    count: Int,
    flags: List<Boolean>?,
    mergedTop: Boolean = false,
    mergedBottom: Boolean = false,
): Shape {
    val corners = selectedSegmentedCorners(index, count, flags, mergedTop, mergedBottom)
    return groupItemShape(
        index = index,
        topStart = corners.topStart,
        topEnd = corners.topEnd,
        bottomStart = corners.bottomStart,
        bottomEnd = corners.bottomEnd,
    )
}

/** [selectedSegmentedShape] 的角半径版：给需要对单边半径做动画的可展开组头用。 */
fun selectedSegmentedCorners(
    index: Int,
    count: Int,
    flags: List<Boolean>?,
    mergedTop: Boolean = false,
    mergedBottom: Boolean = false,
): GroupItemCorners {
    if (flags == null && !mergedTop && !mergedBottom) {
        val isSingle = count <= 1
        val top = if (isSingle || index == 0) ContainerRadius else ConnectionRadius
        val bottom = if (isSingle || index == count - 1) ContainerRadius else ConnectionRadius
        return GroupItemCorners(top, top, bottom, bottom)
    }
    fun sameAsNeighbor(neighbor: Int): Boolean = flags != null && neighbor in 0 until count &&
        flags.getOrElse(neighbor) { false } == flags.getOrElse(index) { false }
    val top = when {
        mergedTop -> ConnectionRadius
        flags == null -> if (index == 0) ContainerRadius else ConnectionRadius
        index == 0 || !sameAsNeighbor(index - 1) -> ContainerRadius
        else -> ConnectionRadius
    }
    val bottom = when {
        mergedBottom -> ConnectionRadius
        flags == null -> if (index == count - 1) ContainerRadius else ConnectionRadius
        index == count - 1 || !sameAsNeighbor(index + 1) -> ContainerRadius
        else -> ConnectionRadius
    }
    return GroupItemCorners(top, top, bottom, bottom)
}

/**
 * 分组容器。
 *
 * 组间距 [ListSpacing]，组内间距 [contentSpacing]（默认 [SegmentedGap]，圆角缝合），
 * 默认值即可，不要显式传。组头右侧可挂状态徽标，[badgeError] 时走 error 色。
 *
 * 大卡分割线风格下：整组一张大圆角卡片，`contentSpacing` 不生效，行间由
 * [LunoGroupItem] / 行组件顶部的缩进分割线分隔。
 * 标题下第一项不是等高容器（如裸输入框）时，可传小一点的 [titleBottomSpacing]
 * 让视觉间距与其他组一致。
 *
 * [collapsible] 打开后组头整行可点，行尾箭头按 [MotionSubtle] 旋转，收起时内容不占高；
 * 默认关闭，未声明的页面行为不变。
 *
 * 分段圆角按**实际行数**算，所以折叠分区应当「条件注册行」，不要让隐藏行继续占计数。
 *
 * 组内行数会变（折叠分区展开 / 收起、数据到达）时传 [animateContent]：卡片高度按
 * [MotionSubtle] 过渡，与触发动作卡这类 `AnimatedVisibility` 卡片的观感一致。
 * 这是组卡自己的尺寸动画，**不要**在页面 / 行里手写 `animateContentSize()`——
 * 那是「谁高谁矮」散落在调用点，且很容易包错层（裁掉新增行或让卡片停在旧高）。
 */
@Composable
fun LunoGroup(
    title: String = "",
    subtitle: String = "",
    modifier: Modifier = Modifier,
    contentSpacing: Dp = SegmentedGap,
    titleBottomSpacing: Dp = ListSpacing,
    badgeText: String? = null,
    badgeError: Boolean = false,
    /** 组头标题右侧的动作槽（如「+」按钮）。空组 / 无标题时不渲染。 */
    titleTrailing: @Composable () -> Unit = {},
    collapsible: Boolean = false,
    expanded: Boolean = true,
    onToggle: () -> Unit = {},
    /** 行数变化时对整组高度做 [MotionSubtle] 过渡（折叠分区展开 / 收起）。 */
    animateContent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 组尺寸动画：外层 clip / 背景拿到的都是动画后的高度，内容在收缩途中被裁掉，
    // 不会溢出到下一组上。
    val contentMotion = if (animateContent) {
        Modifier.animateContentSize(animationSpec = tween(MotionSubtle))
    } else {
        Modifier
    }
    Column(modifier = modifier.fillMaxWidth()) {
        if (title.isNotEmpty()) {
            LunoSectionTitle(
                title = title,
                badgeText = badgeText,
                badgeError = badgeError,
                trailing = titleTrailing,
                topSpacing = CardInnerSpacing,
                bottomSpacing = titleBottomSpacing,
                expanded = if (collapsible) expanded else null,
                onToggle = if (collapsible) onToggle else null,
            )
        }
        if (subtitle.isNotEmpty()) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(GroupSubtitlePadding),
            )
        }
        AnimatedVisibility(
            visible = !collapsible || expanded,
            enter = fadeIn(tween(MotionSubtle)) + expandVertically(tween(MotionSubtle)),
            exit = fadeOut(tween(MotionSubtle)) + shrinkVertically(tween(MotionSubtle)),
        ) {
            // 大卡分割线风格：整组一张大圆角卡片，行间由行组件顶部画分割线
            // （LocalInDividedCard 让行忽略自身 shape/底色，由卡片统一托底）。
            if (LocalListStyle.current == ListStyle.CardDivided) {
                CompositionLocalProvider(LocalInDividedCard provides true) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(containerShape(ContainerRadius))
                            .background(cardSurfaceColor())
                            .then(contentMotion),
                    ) {
                        content()
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 分段风格没有整组背景托底：收缩途中必须裁掉已经超出的行。
                        .then(if (animateContent) Modifier.clipToBounds() else Modifier)
                        .then(contentMotion),
                    verticalArrangement = Arrangement.spacedBy(contentSpacing),
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
fun SectionBadge(
    text: String,
    modifier: Modifier = Modifier,
    error: Boolean = false,
) {
    Surface(
        modifier = modifier,
        // 组头徽标是文字胶囊：高度随字体变，用百分比胶囊角色。
        shape = CapsuleShape,
        color = if (error) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.primaryContainer
        },
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = if (error) {
                MaterialTheme.colorScheme.onErrorContainer
            } else {
                MaterialTheme.colorScheme.onPrimaryContainer
            },
            modifier = Modifier.padding(
                horizontal = CardInnerSpacing,
                vertical = BadgeVerticalPadding,
            ),
            maxLines = 1,
        )
    }
}
