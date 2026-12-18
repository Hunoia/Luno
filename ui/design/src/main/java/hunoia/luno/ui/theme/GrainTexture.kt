package hunoia.luno.ui.theme

import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import hunoia.luno.config.model.alert.GradientGrainContrastDefault
import hunoia.luno.config.model.alert.GradientGrainContrastMax
import hunoia.luno.config.model.alert.GradientGrainContrastMin
import hunoia.luno.config.model.alert.GradientGrainSizeDefault
import hunoia.luno.config.model.alert.GradientGrainSizeMax
import hunoia.luno.config.model.alert.GradientGrainSizeMin
import kotlin.math.abs

/**
 * 渐变 / 背景的颗粒质感与防色带纹理（确定性种子，Compose 预览与 Canvas 导出共用）。
 *
 * - **颗粒**：不透明中灰连续灰度噪声（128 附近三角分布、满幅 1..255），以 **Overlay** 混合叠在
 *   渐变 / 纯色上——只扰动亮度、保留色相，不会像白/黑二值 SrcOver 那样"撒盐"发脏。
 *   强度 0..100 → overlay alpha 0..[MaxGrainAlpha]；颗粒大小（1..6px）决定瓦片成块边长；
 *   对比度 0..100 用颜色矩阵把噪声围绕中灰缩放（0 = 纯中灰无纹理、100 = 满幅）。
 * - **防色带**：Bayer 8×8 有序抖动（约 ±1–2 LSB），只用于消除 8-bit 渐变色带，不是可见颗粒。
 *
 * 与 Haze 的 noiseFactor（模糊颗粒，恒关）无关：这里是叠在渐变 / 纯色面上的纹理。
 */
object GrainNoise {
    /** 每个瓦片边长的噪声格数；瓦片边长 = 格数 × 颗粒像素，保证任意颗粒大小都整除。 */
    private const val TileCells = 64

    /** 颗粒强度 0..100 对应的最大 overlay alpha（满强度仍只扰动亮度、不盖色相）。 */
    const val MaxGrainAlpha = 0.40f

    /** 防色带有序抖动的叠加 alpha（约 ±1–2 LSB，不可见但消除色带）。 */
    const val DitherAlpha = 0.015f

    fun grainAlpha(grain: Int): Float = grain.coerceIn(0, 100) / 100f * MaxGrainAlpha

    /** 颗粒大小（px，clamp 到 [GradientGrainSizeMin]..[GradientGrainSizeMax]）。 */
    fun grainCellPx(size: Int): Int = size.coerceIn(GradientGrainSizeMin, GradientGrainSizeMax)

    /** 颗粒对比度（clamp 到 [GradientGrainContrastMin]..[GradientGrainContrastMax]）。 */
    fun grainContrast(contrast: Int): Int = contrast.coerceIn(GradientGrainContrastMin, GradientGrainContrastMax)

    /** 瓦片像素边长：格数 × 颗粒像素。 */
    fun grainTileSize(size: Int): Int = grainCellPx(size) * TileCells

    private val grainBitmaps = HashMap<Int, Bitmap>()
    private val grainImages = HashMap<Int, ImageBitmap>()

    /** 指定颗粒大小（px）的满幅噪声瓦片；按大小缓存，每个大小只生成一次。 */
    fun grainBitmap(size: Int = GradientGrainSizeDefault): Bitmap {
        val cellPx = grainCellPx(size)
        synchronized(grainBitmaps) {
            return grainBitmaps.getOrPut(cellPx) { buildGrainTile(cellPx) }
        }
    }

    fun grainImage(size: Int = GradientGrainSizeDefault): ImageBitmap {
        val cellPx = grainCellPx(size)
        synchronized(grainImages) {
            return grainImages.getOrPut(cellPx) { grainBitmap(cellPx).asImageBitmap() }
        }
    }

    val ditherBitmap: Bitmap by lazy { buildDitherTile() }

    val ditherImage: ImageBitmap by lazy { ditherBitmap.asImageBitmap() }

    /**
     * 对比度颜色矩阵：把 [0..255] 的噪声围绕中灰 128 缩放。
     * 对比度 0 → 全 128（无纹理），100 → 单位矩阵（满幅噪声）。
     */
    fun grainContrastMatrix(contrast: Int): FloatArray {
        val scale = grainContrast(contrast) / 100f
        val offset = 128f * (1f - scale)
        return floatArrayOf(
            scale, 0f, 0f, 0f, offset,
            0f, scale, 0f, 0f, offset,
            0f, 0f, scale, 0f, offset,
            0f, 0f, 0f, 1f, 0f,
        )
    }

    /** Compose 侧颗粒对比度滤镜；对比度 100 时返回 null（不套滤镜）。 */
    fun grainColorFilter(contrast: Int): ColorFilter? {
        if (grainContrast(contrast) >= GradientGrainContrastMax) return null
        return ColorFilter.colorMatrix(ColorMatrix(grainContrastMatrix(contrast)))
    }

    private fun buildGrainTile(cellPx: Int): Bitmap {
        val size = cellPx * TileCells
        val pixels = IntArray(size * size)
        var state = 0x9E3779B9u
        fun nextSigned(): Float {
            // xorshift32 → [-1, 1]
            state = state xor (state shl 13)
            state = state xor (state shr 17)
            state = state xor (state shl 5)
            return (state and 0x00FFFFFFu).toFloat() / 0x00800000f - 1f
        }
        for (cy in 0 until TileCells) {
            for (cx in 0 until TileCells) {
                // 两次均匀取平均 → 三角分布，少极端值，观感更接近自然颗粒。
                val v = (nextSigned() + nextSigned()) * 0.5f
                val gray = (128f + v * 127f).toInt().coerceIn(0, 255)
                val argb = (0xFF shl 24) or (gray shl 16) or (gray shl 8) or gray
                for (dy in 0 until cellPx) {
                    val row = (cy * cellPx + dy) * size
                    for (dx in 0 until cellPx) {
                        pixels[row + cx * cellPx + dx] = argb
                    }
                }
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    /** 标准 Bayer 8×8 有序抖动矩阵（0..63）。 */
    private val Bayer8 =
        intArrayOf(
            0, 32, 8, 40, 2, 34, 10, 42,
            48, 16, 56, 24, 50, 18, 58, 26,
            12, 44, 4, 36, 14, 46, 6, 38,
            60, 28, 52, 20, 62, 30, 54, 22,
            3, 35, 11, 43, 1, 33, 9, 41,
            51, 19, 59, 27, 49, 17, 57, 25,
            15, 47, 7, 39, 13, 45, 5, 37,
            63, 31, 55, 23, 61, 29, 53, 21,
        )

    private fun buildDitherTile(): Bitmap {
        val n = 8
        val pixels = IntArray(n * n)
        for (i in pixels.indices) {
            val t = (Bayer8[i] + 0.5f) / 32f - 1f // (-1, 1)
            val alpha = (abs(t) * 255f).toInt().coerceIn(0, 255)
            val rgb = if (t >= 0f) 0xFFFFFF else 0x000000
            pixels[i] = (alpha shl 24) or rgb
        }
        return Bitmap.createBitmap(pixels, n, n, Bitmap.Config.ARGB_8888)
    }
}

/**
 * 在渐变 / 纯色面上叠一层颗粒（Overlay 混合，大小 / 对比度可调）或防色带（有序抖动）。
 * 无强度且未开 dither 时不加任何绘制节点。
 */
@Composable
fun Modifier.grainOverlay(
    grain: Int = 0,
    dither: Boolean = false,
    grainSize: Int = GradientGrainSizeDefault,
    grainContrast: Int = GradientGrainContrastDefault,
): Modifier {
    val grainAlpha = GrainNoise.grainAlpha(grain)
    if (grainAlpha <= 0f && !dither) return this
    val cellPx = GrainNoise.grainCellPx(grainSize)
    val contrast = GrainNoise.grainContrast(grainContrast)
    val grainBrush = remember(cellPx) {
        ShaderBrush(ImageShader(GrainNoise.grainImage(cellPx), TileMode.Repeated, TileMode.Repeated))
    }
    val grainFilter = remember(contrast) { GrainNoise.grainColorFilter(contrast) }
    val ditherBrush = remember { ShaderBrush(ImageShader(GrainNoise.ditherImage, TileMode.Repeated, TileMode.Repeated)) }
    return drawBehind {
        if (grainAlpha > 0f) {
            drawRect(
                brush = grainBrush,
                alpha = grainAlpha,
                colorFilter = grainFilter,
                blendMode = BlendMode.Overlay,
            )
        }
        if (dither) drawRect(brush = ditherBrush, alpha = GrainNoise.DitherAlpha)
    }
}
