package hunoia.luno.ui.theme

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import sv.lib.squircleshape.SquircleShape

/**
 * 四角可不同档位的容器形状（ui-guidelines §2.1.4）。
 *
 * 分段列表的首/中/尾、可展开卡的头/体都用它：档位可以不同（`ContainerRadius` /
 * `ConnectionRadius` / 0），但**角色只有一个**——都是容器角、同一个平滑度。
 * 需要一半容器角一半胶囊角时，拆成两个形状 / 两层裁切，不要在这里混。
 *
 * 除了画路径，这个类型还是「条目在组里的位置」的载体（[index]）：大卡分割线风格
 * 靠它决定条目顶部要不要画线，而 Shape 等值比较在选中段切角、动画半径、页面自组合
 * 形状上都会失效（ui-guidelines §4.1）。公开类型仍是 [Shape]，形状库不越过主题层。
 *
 * `equals` / `hashCode` 必须实现：否则每帧组合都得到新实例，裁切层会被重建。
 * 两者只比几何，不比 [index]——位置是元数据，不改变路径。
 */
internal class ContainerShape(
    val topStart: Dp = 0.dp,
    val topEnd: Dp = topStart,
    val bottomStart: Dp = 0.dp,
    val bottomEnd: Dp = bottomStart,
    /** 组内下标；null = 调用方没有分组位置（页面自组合形状），只能按顶角推断。 */
    val index: Int? = null,
    /** 容器平滑度（连续 48 / 标准 0）。列表族由 [listContainerShape] 传入「列表与卡片」形态。 */
    val smoothing: Int = ContainerSmoothing,
) : Shape {

    private val delegate = SquircleShape(
        topStart = topStart,
        topEnd = topEnd,
        bottomStart = bottomStart,
        bottomEnd = bottomEnd,
        smoothing = smoothing,
    )

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline = delegate.createOutline(size, layoutDirection, density)

    override fun equals(other: Any?): Boolean = other is ContainerShape &&
        other.topStart == topStart &&
        other.topEnd == topEnd &&
        other.bottomStart == bottomStart &&
        other.bottomEnd == bottomEnd &&
        other.smoothing == smoothing

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + smoothing
        return result
    }

    override fun toString(): String = "ContainerShape(topStart=$topStart, topEnd=$topEnd, " +
        "bottomStart=$bottomStart, bottomEnd=$bottomEnd, smoothing=$smoothing)"
}

/** 四角同档位的容器形状（等价于 `containerShape(r, r, r, r)`），供 `RoundedCornerShape(dp)` 的迁移使用。 */
fun containerShape(radius: Dp): Shape = containerShape(radius, radius, radius, radius)

fun containerShape(
    topStart: Dp = 0.dp,
    topEnd: Dp = topStart,
    bottomStart: Dp = 0.dp,
    bottomEnd: Dp = bottomStart,
    smoothing: Int = ContainerSmoothing,
): Shape = ContainerShape(topStart, topEnd, bottomStart, bottomEnd, smoothing = smoothing)

/**
 * 列表 / 卡片族的容器形状：半径按调用方角值（常取 [hunoia.luno.ui.theme.ContainerRadius]），
 * 平滑度跟随「列表与卡片」的形态设置（连续 / 标准）。
 *
 * 只给列表族用；网格 tile、OCR 卡等非列表容器仍走固定平滑度的 [containerShape]。
 */
fun listContainerShape(radius: Dp): Shape = listContainerShape(radius, radius, radius, radius)

fun listContainerShape(
    topStart: Dp = 0.dp,
    topEnd: Dp = topStart,
    bottomStart: Dp = 0.dp,
    bottomEnd: Dp = bottomStart,
): Shape = ContainerShape(
    topStart = topStart,
    topEnd = topEnd,
    bottomStart = bottomStart,
    bottomEnd = bottomEnd,
    smoothing = containerSmoothing(UiAppearance.settings.list.mode),
)

/**
 * 组内第 [index] 项的形状：几何与 [containerShape] 相同，额外带上位置，
 * 供 `LunoRowBase` / `LunoGroupItem` 在大卡分割线风格下决定分割线。
 *
 * 平滑度默认跟随「列表与卡片」形态（该族只用于列表 / 组卡）。
 */
internal fun groupItemShape(
    index: Int,
    topStart: Dp,
    topEnd: Dp,
    bottomStart: Dp,
    bottomEnd: Dp,
    smoothing: Int = containerSmoothing(UiAppearance.settings.list.mode),
): Shape = ContainerShape(topStart, topEnd, bottomStart, bottomEnd, index, smoothing)
