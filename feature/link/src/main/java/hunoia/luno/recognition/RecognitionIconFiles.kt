package hunoia.luno.recognition

import android.content.Context
import android.graphics.Bitmap
import hunoia.luno.core.sanitizeFileNameSegment
import java.io.File

/**
 * 识别规则提示图标的落盘与清理。
 *
 * 图标必须存文件（`RecognitionRule.directPromptIconPath` 会被序列化进配置），
 * 由规则编辑页在保存时写入、换图 / 删规则时删除；恢复备份后清掉孤儿文件。
 */
internal object RecognitionIconFiles {

    private const val ICON_DIR = "recognition_icon"

    private fun directory(context: Context): File = File(context.filesDir, ICON_DIR)

    fun save(
        context: Context,
        bitmap: Bitmap?,
        key: String,
    ): String? {
        if (bitmap == null || key.isBlank()) return null
        return runCatching {
            val dir = directory(context)
            dir.mkdirs()
            val file = File(dir, "${safeName(key)}_${System.currentTimeMillis()}.png")
            file.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            file.absolutePath
        }.getOrNull()
    }

    fun delete(path: String?) {
        if (path.isNullOrEmpty()) return
        runCatching { File(path).delete() }
    }

    private fun safeName(key: String): String {
        val cleaned = sanitizeFileNameSegment(key).take(48)
        return "${cleaned}_${key.hashCode().toUInt().toString(16)}"
    }
}
