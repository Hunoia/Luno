package hunoia.luno.config.model.appearance

import androidx.annotation.Keep
import hunoia.luno.config.model.alert.AlertLibrary
import kotlinx.serialization.Serializable

/** 渐变角度缺省值（0° = 左→右，90° = 上→下）。 */
const val PageBackgroundDefaultGradientAngle = 90

/** 背景强度范围（0 = 完全退化为页面底色，100 = 背景原样）。 */
const val PageBackgroundMinStrength = 0
const val PageBackgroundMaxStrength = 100

/** 主题适配范围（0 = 不干预明暗，100 = 完全贴当前页面 tone）。 */
const val PageBackgroundMinThemeAdapt = 0
const val PageBackgroundMaxThemeAdapt = 100

/** 背景模糊范围（dp，仅图片模式可见）。 */
const val PageBackgroundMinBlurDp = 0
const val PageBackgroundMaxBlurDp = 40

/** 列表卡片不透明度范围（百分比；0 = 全透明，100 = 不透明）。 */
const val PageBackgroundMinListOpacity = 0
const val PageBackgroundMaxListOpacity = 100

/** 页面背景类型：纯色 / 渐变 / 图片。 */
@Serializable
@Keep
enum class PageBackgroundMode {
    Solid,
    Gradient,
    Image,
}

/**
 * 全站页面背景（ui-guidelines §2.5「页面背景」）。
 *
 * 所有模式共用一条管线：内容（纯色 / 渐变 / 图片）→ 主题适配 → 强度混合 → 模糊（仅图片）。
 *
 * - [paletteId] 为 null = 跟随主题（纯色取页面色、渐变取主题色）；非空时背景独立使用该调色板，
 *   定义仍在到达提示素材库（内置 + 自定义），这里只存 id。
 * - [colorIndex]：纯色取调色板第几色；越界由渲染端 clamp，切调色板后不改写存量值。
 * - [strength]：背景强度（0–100，默认 60）；按比例与页面底色做 alpha 混合，0 = 页面底色。
 * - [themeAdapt]：主题适配（0–100，默认 100）；纯色 / 渐变把明暗拉向页面 tone，图片叠页面色 tint。
 * - [blurDp]：背景模糊（仅图片模式可见；对纯色 / 渐变无效）。
 * - [listOpacity]：列表卡片 / 行容器不透明度（0–100%，默认 100% = 完全不透明）。
 * - [imagePath]：图片绝对路径（复制到 filesDir 后的结果）；文件失效时渲染端回退纯色。
 *
 * 渐变角度 / 形状不在这里：它们按调色板存入 `AlertLibrary.gradientAngles` / `gradientShapes`
 * （本机展示偏好，不进导出），由调色板查看页设置、背景只读消费。
 */
@Serializable
@Keep
data class PageBackgroundSettings(
    val mode: PageBackgroundMode = PageBackgroundMode.Solid,
    val paletteId: String? = null,
    val colorIndex: Int = 0,
    /** 背景强度（0 = 页面底色，100 = 背景原样）。 */
    val strength: Int = 60,
    /** 主题适配（0 = 不干预明暗，100 = 完全贴页面 tone）。 */
    val themeAdapt: Int = 100,
    val imagePath: String? = null,
    /** 背景模糊（仅图片模式可见）。 */
    val blurDp: Int = 0,
    /** 列表卡片 / 行容器不透明度（0 = 全透明，100 = 不透明）。 */
    val listOpacity: Int = 100,
) {

    fun withStrength(value: Int): PageBackgroundSettings = copy(strength = value.coerceIn(PageBackgroundMinStrength, PageBackgroundMaxStrength))

    fun withThemeAdapt(value: Int): PageBackgroundSettings = copy(themeAdapt = value.coerceIn(PageBackgroundMinThemeAdapt, PageBackgroundMaxThemeAdapt))

    fun withBlurDp(value: Int): PageBackgroundSettings = copy(blurDp = value.coerceIn(PageBackgroundMinBlurDp, PageBackgroundMaxBlurDp))

    fun withListOpacity(value: Int): PageBackgroundSettings = copy(listOpacity = value.coerceIn(PageBackgroundMinListOpacity, PageBackgroundMaxListOpacity))
}

/** 角度归一到 0..359（负值 / 超 360 都能安全落盘与渲染）。 */
fun normalizeGradientAngle(angle: Int): Int = ((angle % 360) + 360) % 360
