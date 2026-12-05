package hunoia.luno.bridge.system

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.util.Log
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get
import androidx.core.graphics.scale
import androidx.palette.graphics.Palette
import hunoia.luno.config.model.ExtractedSwatch
import hunoia.luno.config.model.rankExtractedSwatches

/**
 * 图片 / 壁纸 → 主色候选（最多 [hunoia.luno.config.model.alert.AlertLimits.MaxPaletteColors] 色）。
 *
 * 平台解码与 AndroidX Palette 量化在这里；排序 / 去重 / 滤极端在 `:core:domain` 的
 * `rankExtractedSwatches`（纯 JVM 可测）。色卡照片页与单色取色器共用这一份，避免两套提取。
 */
object PaletteExtractor {

    private const val Tag = "PaletteExtractor"

    /** 量化前的最长边：256 足够统计主色，又不把大图整张读进内存。 */
    private const val QuantizeMaxDim = 256

    /** 相册图片 → 主色（IO 线程调用）。失败返回空。 */
    fun extractFromUri(context: Context, uri: Uri): List<Int> = runCatching {
        val source = ImageDecoderSource(context, uri, QuantizeMaxDim)
        val bitmap = source.decode() ?: return@runCatching emptyList()
        try {
            extractFromBitmap(bitmap)
        } finally {
            bitmap.recycle()
        }
    }.onFailure { Log.w(Tag, "extract uri failed", it) }.getOrDefault(emptyList())

    /** 当前壁纸 → 主色（需「所有文件访问」；调用方先做授权 gate）。 */
    @SuppressLint("MissingPermission")
    fun extractFromWallpaper(context: Context): List<Int> = runCatching {
        val drawable = android.app.WallpaperManager.getInstance(context).drawable ?: return emptyList()
        val bitmap = createBitmap(
            drawable.intrinsicWidth.coerceAtLeast(1),
            drawable.intrinsicHeight.coerceAtLeast(1),
            Bitmap.Config.ARGB_8888,
        )
        try {
            drawable.setBounds(0, 0, bitmap.width, bitmap.height)
            drawable.draw(Canvas(bitmap))
            extractFromBitmap(bitmap)
        } finally {
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }.onFailure { Log.w(Tag, "extract wallpaper failed", it) }.getOrDefault(emptyList())

    /** 已解码位图 → 主色；按面积排序、去近色、滤近黑 / 近白，最多 10 色。 */
    fun extractFromBitmap(bitmap: Bitmap): List<Int> {
        val small = scaleToMax(bitmap, QuantizeMaxDim)
        return runCatching {
            val palette = Palette.from(small).maximumColorCount(24).generate()
            val swatches = palette.swatches.map { ExtractedSwatch(it.rgb, it.population) }
                .ifEmpty {
                    palette.dominantSwatch?.let { listOf(ExtractedSwatch(it.rgb, it.population)) }.orEmpty()
                }
            rankExtractedSwatches(swatches)
        }.onFailure { Log.w(Tag, "quantize failed", it) }.getOrDefault(emptyList())
            .also { if (small !== bitmap) small.recycle() }
    }

    /** 解码照片页预览：长边不超过 [maxDim]，软件位图（可取像素）。IO 线程调用。 */
    fun decodePreview(context: Context, uri: Uri, maxDim: Int = 1024): Bitmap? = runCatching {
        ImageDecoderSource(context, uri, maxDim).decode()
    }.onFailure { Log.w(Tag, "decode preview failed", it) }.getOrNull()

    /** 读取预览图上的一个像素（越界返回 null）。 */
    fun pixelAt(bitmap: Bitmap, x: Int, y: Int): Int? = if (x in 0 until bitmap.width && y in 0 until bitmap.height) {
        runCatching { bitmap.get(x, y) }.getOrNull()
    } else {
        null
    }

    private fun scaleToMax(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val scale = maxDim.toFloat() / longest
        return bitmap.scale((bitmap.width * scale).toInt().coerceAtLeast(1), (bitmap.height * scale).toInt().coerceAtLeast(1))
    }

    /** ImageDecoder 的薄封装：统一软件位图 + 长边上限，避免 HARDWARE 位图取不到像素。 */
    private class ImageDecoderSource(
        private val context: Context,
        private val uri: Uri,
        private val maxDim: Int,
    ) {
        fun decode(): Bitmap? {
            val source = android.graphics.ImageDecoder.createSource(context.contentResolver, uri)
            return android.graphics.ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val width = info.size.width
                val height = info.size.height
                val longest = maxOf(width, height)
                if (longest > maxDim) {
                    val scale = maxDim.toFloat() / longest
                    decoder.setTargetSize(
                        (width * scale).toInt().coerceAtLeast(1),
                        (height * scale).toInt().coerceAtLeast(1),
                    )
                }
                decoder.setAllocator(android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE)
            }
        }
    }
}
