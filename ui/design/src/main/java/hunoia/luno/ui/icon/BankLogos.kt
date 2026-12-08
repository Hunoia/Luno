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
 * 记账账户可选品牌图标（银行 / 支付 / 卡组织）。
 *
 * 品牌 logo 不是语义 UI 图标，**不进 `LunoIcons` / 图标包**：它们不随「外观 → 图标包」切换，
 * 且 key 只落盘在 `LedgerDefinition.iconKey`。生成物按来源拆两份（见 `icon-packs/brands/`）：
 * `BankLogosArcticons`（CC BY-SA 4.0）与 `BankLogosSimple`（CC0 1.0）。
 */
@Immutable
class BrandIcon(
    val key: String,
    val label: String,
    val vector: ImageVector,
)

/** 品牌图标的唯一查表入口。 */
object BankLogos {

    val all: List<BrandIcon> = BankLogosArcticons.all + BankLogosSimple.all

    private val byKeyMap: Map<String, BrandIcon> = all.associateBy { it.key }

    fun byKey(key: String?): BrandIcon? = key?.let { byKeyMap[it] }
}

/** 生成物共用：一张 path 表 → 单色矢量；[strokeWidth] 为空时走填充，否则走描边。 */
internal fun buildBrandVector(
    name: String,
    viewport: Float,
    strokeWidth: Float?,
    paths: List<String>,
): ImageVector = ImageVector.Builder(
    name = name,
    defaultWidth = 24.dp,
    defaultHeight = 24.dp,
    viewportWidth = viewport,
    viewportHeight = viewport,
).apply {
    paths.forEach { d ->
        addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            fill = if (strokeWidth == null) SolidColor(Color.Black) else null,
            stroke = if (strokeWidth == null) null else SolidColor(Color.Black),
            strokeLineWidth = strokeWidth ?: 0f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
}.build()
