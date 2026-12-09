package hunoia.luno.ui.icon

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * 品牌图标（银行 / 支付 / 卡组织）。
 *
 * 品牌 logo 不是语义 UI 图标，**不进 `LunoIcons` / 图标包**：它们不随「外观 → 图标包」切换，
 * 且 key 只落盘在 `LedgerDefinition.iconKey`。生成物按来源拆三份（见 `icon-packs/brands/`）：
 * `BankLogosArcticons`（CC BY-SA 4.0）、`BankLogosSimple`（CC0 1.0）、
 * `BankLogosOfficial`（官方多色标识，商标归权利人）。
 */
@Immutable
class BrandIcon(
    val key: String,
    val label: String,
    /** 单色品牌色（6 位十六进制）。null = 无单色品牌色（多色标识或未提供）。 */
    val hex: String?,
    /** 矢量已按 path 烘焙多色：渲染必须用 `Color.Unspecified`，不能再套 tint。 */
    val ownColors: Boolean,
    val vector: ImageVector,
) {
    /** 解析好的单色品牌色；[hex] 为 null 时为 null（渲染端按主题色 / 自身多色处理）。 */
    val color: Color? by lazy { hex?.let(::parseBrandHex) }
}

/** `RRGGBB` → [Color]；格式不对返回 null。 */
internal fun parseBrandHex(hex: String): Color? {
    val rgb = hex.trim().removePrefix("#")
    if (rgb.length != 6) return null
    val value = rgb.toLongOrNull(16) ?: return null
    return Color(0xFF000000L or value)
}

/** 品牌图标的唯一查表入口。 */
object BankLogos {

    val all: List<BrandIcon> = BankLogosArcticons.all + BankLogosSimple.all + BankLogosOfficial.all

    private val byKeyMap: Map<String, BrandIcon> = all.associateBy { it.key }

    fun byKey(key: String?): BrandIcon? = key?.let { byKeyMap[it] }
}

/** 生成物共用：一张 path 表 → 矢量；[strokeWidth] 为空时走填充，否则走描边。
 *
 * - 描边（Arcticons 线稿）：黑色 stroke，渲染端按品牌色 / 主题色 tint。
 * - 填充单色：黑色 fill，渲染端 tint。
 * - 填充多色（[colors] 非空，与 [paths] 一一对应）：颜色烘焙进矢量，渲染端用 `Color.Unspecified`。
 */
internal fun buildBrandVector(
    name: String,
    viewport: Float,
    strokeWidth: Float?,
    paths: List<String>,
    colors: List<String>? = null,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = viewport,
    viewportHeight = viewport,
).apply {
    paths.forEachIndexed { index, d ->
        val baked = colors?.getOrNull(index)?.let(::parseBrandHex)
        addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            fill = when {
                strokeWidth != null -> null
                baked != null -> SolidColor(baked)
                else -> SolidColor(Color.Black)
            },
            stroke = if (strokeWidth == null) null else SolidColor(Color.Black),
            strokeLineWidth = strokeWidth ?: 0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
}.build()
