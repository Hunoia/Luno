package hunoia.luno.ui.settings.action

import android.content.Context
import android.net.Uri
import java.io.File

/**
 * 页面背景图片的落盘与清理。
 *
 * 设置里只存绝对路径（`PageBackgroundSettings.imagePath`）；路径失效（清理数据 / 跨设备恢复）
 * 时渲染端回退页面纯色，重新选图即可重建。
 */
internal object PageBackgroundFiles {

    private const val DIR = "page_background"

    private fun directory(context: Context): File = File(context.filesDir, DIR)

    /** 把相册返回的 Uri 复制到 filesDir；失败返回 null，不留下半截文件。 */
    fun save(
        context: Context,
        uri: Uri,
    ): String? = runCatching {
        val dir = directory(context)
        dir.mkdirs()
        val file = File(dir, "background_${System.currentTimeMillis()}.img")
        val copied = context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
            true
        } ?: false
        if (!copied || file.length() == 0L) {
            file.delete()
            null
        } else {
            file.absolutePath
        }
    }.getOrNull()

    fun delete(path: String?) {
        if (path.isNullOrEmpty()) return
        runCatching { File(path).delete() }
    }
}
