package hunoia.luno.ui.settings.notification

import android.content.Context
import android.graphics.Bitmap
import java.io.File

/**
 * 每类型通知图标的落盘与清理。
 *
 * 设置里只存图标 key + PNG 绝对路径（`NotificationStyle.icon` / `iconPath`）；
 * `:capability:notify` 只认路径，不反向依赖 UI 模块。路径失效（清理数据 / 跨设备恢复）
 * 时渲染端回退 Luno 默认图标，key 仍在，重新保存一次即可重建。
 */
internal object NotificationIconFiles {

    private const val DIR = "notification_icon"

    private fun directory(context: Context): File = File(context.filesDir, DIR)

    fun save(
        context: Context,
        bitmap: Bitmap?,
        key: String,
    ): String? {
        if (bitmap == null || key.isBlank()) return null
        return runCatching {
            val dir = directory(context)
            dir.mkdirs()
            val name = "${key.hashCode().toUInt().toString(16)}_${System.currentTimeMillis()}.png"
            val file = File(dir, name)
            file.outputStream().use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
            file.absolutePath
        }.getOrNull()
    }

    fun delete(path: String?) {
        if (path.isNullOrEmpty()) return
        runCatching { File(path).delete() }
    }
}
