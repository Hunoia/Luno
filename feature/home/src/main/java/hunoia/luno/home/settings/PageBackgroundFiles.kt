package hunoia.luno.home.settings

import android.content.Context
import android.net.Uri
import hunoia.luno.core.common.LocalImageFiles

/**
 * 页面背景图片的落盘与清理。
 *
 * 设置里只存绝对路径（`PageBackgroundSettings.imagePath`）；路径失效（清理数据 / 跨设备恢复）
 * 时渲染端回退页面纯色，重新选图即可重建。
 */
internal object PageBackgroundFiles {
    private const val DIR = "page_background"

    /** 把相册返回的 Uri 复制到 filesDir；失败返回 null，不留下半截文件。 */
    fun save(
        context: Context,
        uri: Uri,
    ): String? = LocalImageFiles.saveStream(context, DIR, "background", "img") {
        context.contentResolver.openInputStream(uri)
    }

    fun delete(path: String?) = LocalImageFiles.delete(path)
}
