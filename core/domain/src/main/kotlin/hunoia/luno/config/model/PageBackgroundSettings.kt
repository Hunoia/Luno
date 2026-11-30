package hunoia.luno.config.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 渐变角度缺省值（0° = 左→右，90° = 上→下）。 */
const val PageBackgroundDefaultGradientAngle = 90

/** 纯色 / 渐变强度范围（0 = 完全退化为页面底色）。 */
const val PageBackgroundMinStrength = 0
const val PageBackgroundMaxStrength = 100

/** 背景遮罩范围（百分比，所有模式生效）。 */
const val PageBackgroundMinMaskPercent = 0
const val PageBackgroundMaxMaskPercent = 80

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
 * - [paletteId] 为 null = 跟随主题（纯色取页面色、渐变取主题色）；非空时背景独立使用该调色板，
 *   定义仍在到达提示素材库（内置 + 自定义），这里只存 id。
 * - [colorIndex]：纯色取调色板第几色；越界由渲染端 clamp，切调色板后不改写存量值。
 * - [strength]：纯色 / 渐变的显色强度；自动把色相压到当前页面亮度附近，再按它缩放饱和度。
 * - [maskPercent]：背景遮罩（所有模式生效，0–80%）；纯色 / 渐变也用它压回页面色可读性。
 * - [blurDp]：背景模糊（仅图片模式可见；对纯色 / 渐变无效）。
 * - [listOpacity]：列表卡片 / 行容器不透明度（0–100%，默认 100% = 完全不透明）。
 * - [imagePath]：图片绝对路径（复制到 filesDir 后的结果）；文件失效时渲染端回退纯色。
 *
 * 渐变角度不在这里：它按调色板存入 `AlertLibrary.gradientAngles`（本机展示偏好，不进导出）。
 */
@Serializable
@Keep
data class PageBackgroundSettings(
    val mode: PageBackgroundMode = PageBackgroundMode.Solid,
    val paletteId: String? = null,
    val colorIndex: Int = 0,
    val strength: Int = 60,
    val imagePath: String? = null,
    /** 背景遮罩（所有模式生效，0–80%）。 */
    val maskPercent: Int = 0,
    /** 背景模糊（仅图片模式可见）。 */
    val blurDp: Int = 0,
    /** 列表卡片 / 行容器不透明度（0 = 全透明，100 = 不透明）。 */
    val listOpacity: Int = 100,
) {

    fun withStrength(value: Int): PageBackgroundSettings = copy(strength = value.coerceIn(PageBackgroundMinStrength, PageBackgroundMaxStrength))

    fun withMaskPercent(value: Int): PageBackgroundSettings = copy(maskPercent = value.coerceIn(PageBackgroundMinMaskPercent, PageBackgroundMaxMaskPercent))

    fun withBlurDp(value: Int): PageBackgroundSettings = copy(blurDp = value.coerceIn(PageBackgroundMinBlurDp, PageBackgroundMaxBlurDp))

    fun withListOpacity(value: Int): PageBackgroundSettings = copy(listOpacity = value.coerceIn(PageBackgroundMinListOpacity, PageBackgroundMaxListOpacity))
}

/** 角度归一到 0..359（负值 / 超 360 都能安全落盘与渲染）。 */
fun normalizeGradientAngle(angle: Int): Int = ((angle % 360) + 360) % 360
