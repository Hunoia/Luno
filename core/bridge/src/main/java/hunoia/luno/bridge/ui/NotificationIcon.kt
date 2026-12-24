package hunoia.luno.bridge.ui

import android.graphics.Bitmap
import android.graphics.drawable.Icon
import hunoia.luno.bridge.system.BitmapDecode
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
    return BitmapDecode.decodeFileSampled(path, maxPx, keepAtLeast = true)
}
