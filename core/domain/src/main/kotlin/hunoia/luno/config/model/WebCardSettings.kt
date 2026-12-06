package hunoia.luno.config.model

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/**
 * 搜索小窗卡片（WebView）尺寸范围（dp）；右下角手柄拖动改写。
 * 范围给得宽（平板/大屏也够用），实际显示时还会按可用窗口尺寸再收一道。
 */
val WebCardWidthRange = 240f..900f
val WebCardHeightRange = 240f..1100f

/** 归一化坐标：0–1，按安全区可用宽 / 高换算成窗口左上角。 */
@Serializable
@Keep
data class WebCardPlacement(
    val x: Float = 0.5f,
    val y: Float = 0.5f,
) {
    fun coerced(): WebCardPlacement = copy(
        x = x.coerceIn(0f, 1f),
        y = y.coerceIn(0f, 1f),
    )
}

/**
 * 小窗卡片尺寸 / 位置（随 `QuickSearchSettings` 走）：横竖屏各存一份，跨分辨率按
 * 「dp / 归一化坐标想要多少、超屏就 clamp」恢复。首次打开居中；拖动松手后记住位置。
 */
@Serializable
@Keep
data class WebCardSettings(
    val portraitWidthDp: Float = 360f,
    val portraitHeightDp: Float = 640f,
    val landscapeWidthDp: Float = 640f,
    val landscapeHeightDp: Float = 360f,
    val portraitPlacement: WebCardPlacement = WebCardPlacement(),
    val landscapePlacement: WebCardPlacement = WebCardPlacement(),
) {
    fun widthDp(landscape: Boolean): Float = if (landscape) landscapeWidthDp else portraitWidthDp

    fun heightDp(landscape: Boolean): Float = if (landscape) landscapeHeightDp else portraitHeightDp

    fun placement(landscape: Boolean): WebCardPlacement = if (landscape) landscapePlacement else portraitPlacement

    fun withSize(
        landscape: Boolean,
        widthDp: Float,
        heightDp: Float,
    ): WebCardSettings = if (landscape) {
        copy(landscapeWidthDp = widthDp, landscapeHeightDp = heightDp)
    } else {
        copy(portraitWidthDp = widthDp, portraitHeightDp = heightDp)
    }

    fun withPlacement(
        landscape: Boolean,
        placement: WebCardPlacement,
    ): WebCardSettings = if (landscape) {
        copy(landscapePlacement = placement)
    } else {
        copy(portraitPlacement = placement)
    }

    fun coerced(): WebCardSettings = copy(
        portraitWidthDp = portraitWidthDp.coerceIn(WebCardWidthRange.start, WebCardWidthRange.endInclusive),
        portraitHeightDp = portraitHeightDp.coerceIn(WebCardHeightRange.start, WebCardHeightRange.endInclusive),
        landscapeWidthDp = landscapeWidthDp.coerceIn(WebCardWidthRange.start, WebCardWidthRange.endInclusive),
        landscapeHeightDp = landscapeHeightDp.coerceIn(WebCardHeightRange.start, WebCardHeightRange.endInclusive),
        portraitPlacement = portraitPlacement.coerced(),
        landscapePlacement = landscapePlacement.coerced(),
    )
}
