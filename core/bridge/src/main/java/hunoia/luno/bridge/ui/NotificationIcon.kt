package hunoia.luno.bridge.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Icon
import java.io.File

/**
 * 从本地 PNG 构造通知 / 岛图标；任何失败（路径空、文件被清理、解码失败）返回 null，
 * 由调用方回退各自的默认图标。平台解码放在 bridge，app 与 `:capability:notify` 共用。
 */
fun loadNotificationIcon(
    path: String?,
    maxPx: Int = 256,
): Icon? {
    val bitmap = loadNotificationIconBitmap(path, maxPx) ?: return null
    return runCatching { Icon.createWithBitmap(bitmap) }.getOrNull()
}

fun loadNotificationIconBitmap(
    path: String?,
    maxPx: Int = 256,
): Bitmap? {
    if (path.isNullOrEmpty()) return null
    val file = File(path)
    if (!file.isFile) return null
    return runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeFor(bounds.outWidth, bounds.outHeight, maxPx)
        }
        BitmapFactory.decodeFile(path, options)
    }.getOrNull()
}

/** 2 的幂降采样：解码后的长边不小于 [maxPx]。 */
private fun sampleSizeFor(
    width: Int,
    height: Int,
    maxPx: Int,
): Int {
    if (maxPx <= 0) return 1
    val longest = maxOf(width, height)
    var sample = 1
    while (longest / (sample * 2) >= maxPx) sample *= 2
    return sample
}
