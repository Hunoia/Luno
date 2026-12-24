package hunoia.luno.bridge.system

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/** 一次采样解码的结果；[capped] = 原图长边超过调用方上限而被降采样。 */
data class DecodedBitmap(
    val bitmap: Bitmap,
    val capped: Boolean,
)

/**
 * 图片采样解码的唯一实现（平台解码收口在 bridge）。
 *
 * - 优先 `ImageDecoder`：按 EXIF 方向旋转、原生支持 HEIF/WebP、一次采样；
 * - 失败或返回非位图（动图等）回退 `BitmapFactory`（不处理 EXIF，仅作兜底）；
 * - 默认恒出软件位图（马赛克 / OCR 需要 `getPixel`，HARDWARE 位图不支持）。
 */
object BitmapDecode {
    /** 解码 [uri] 并采样到长边不超过 [maxLongestPx]；失败返回 null。 */
    fun decodeSampled(
        context: Context,
        uri: Uri,
        maxLongestPx: Int,
        software: Boolean = true,
    ): Bitmap? = decodeSampledDetailed(context, uri, maxLongestPx, software)?.bitmap

    /** 同 [decodeSampled]，额外返回是否因上限而降采样（导出页提示用）。 */
    fun decodeSampledDetailed(
        context: Context,
        uri: Uri,
        maxLongestPx: Int,
        software: Boolean = true,
    ): DecodedBitmap? = runCatching {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        var capped = false
        val drawable =
            ImageDecoder.decodeDrawable(source) { decoder, info, _ ->
                val sample = sampleSizeAtMost(maxOf(info.size.width, info.size.height), maxLongestPx)
                capped = sample > 1
                decoder.setTargetSampleSize(sample)
                decoder.setAllocator(
                    if (software) ImageDecoder.ALLOCATOR_SOFTWARE else ImageDecoder.ALLOCATOR_DEFAULT,
                )
            }
        (drawable as? BitmapDrawable)?.bitmap?.let { DecodedBitmap(it, capped) }
            ?: decodeUriFallback(context, uri, maxLongestPx)
    }.getOrElse { decodeUriFallback(context, uri, maxLongestPx) }

    /** 字节数组按长边上限采样解码（剪贴板图片副本预览用）。 */
    fun decodeBytesSampled(
        bytes: ByteArray,
        maxLongestPx: Int,
    ): Bitmap? = decodeStreamSampled({ ByteArrayInputStream(bytes) }, maxLongestPx)

    /** 文件按长边上限采样解码；流重开两次（先读尺寸再读像素）。 */
    fun decodeFileSampled(
        path: String,
        maxLongestPx: Int,
        keepAtLeast: Boolean = false,
    ): Bitmap? = decodeStreamSampled({ runCatching { File(path).inputStream() }.getOrNull() }, maxLongestPx, keepAtLeast)

    /**
     * 两段式 BitmapFactory 采样解码；[open] 需可重复打开同一内容。
     * [keepAtLeast] = true 时保证解码长边不小于目标值（图标清晰度优先），否则不超过目标值。
     */
    fun decodeStreamSampled(
        open: () -> InputStream?,
        maxLongestPx: Int,
        keepAtLeast: Boolean = false,
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        val options = BitmapFactory.Options().apply {
            inSampleSize = if (keepAtLeast) sampleSizeAtLeast(longest, maxLongestPx) else sampleSizeAtMost(longest, maxLongestPx)
        }
        return open()?.use { BitmapFactory.decodeStream(it, null, options) }
    }

    /** 只读文件头取宽高比（不解码像素）；失败返回 null。 */
    fun aspectRatioOfFile(path: String): Float? = runCatching {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, options)
        if (options.outWidth > 0 && options.outHeight > 0) {
            options.outWidth.toFloat() / options.outHeight
        } else {
            null
        }
    }.getOrNull()

    /** 原图长边（只读尺寸）；读取失败返回 null。 */
    fun longestSideOf(context: Context, uri: Uri): Int? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) null else maxOf(bounds.outWidth, bounds.outHeight)
    }.getOrNull()

    /** 2 的幂降采样：解码后长边不超过 [maxLongestPx]。 */
    fun sampleSizeAtMost(longest: Int, maxLongestPx: Int): Int {
        if (maxLongestPx <= 0) return 1
        var sample = 1
        while (longest / sample > maxLongestPx) sample *= 2
        return sample
    }

    /** 2 的幂降采样：解码后长边不小于 [minLongestPx]（图标清晰度优先）。 */
    fun sampleSizeAtLeast(longest: Int, minLongestPx: Int): Int {
        if (minLongestPx <= 0) return 1
        var sample = 1
        while (longest / (sample * 2) >= minLongestPx) sample *= 2
        return sample
    }

    private fun decodeUriFallback(
        context: Context,
        uri: Uri,
        maxLongestPx: Int,
    ): DecodedBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val sample = sampleSizeAtMost(maxOf(bounds.outWidth, bounds.outHeight), maxLongestPx)
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        } ?: return null
        return DecodedBitmap(bitmap, sample > 1)
    }
}
