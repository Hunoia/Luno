package hunoia.luno.core.common

import android.content.Context
import android.graphics.Bitmap
import hunoia.luno.core.sanitizeFileNameSegment
import java.io.File
import java.io.InputStream

/**
 * 应用私有目录图片文件（图标 / 页面背景）的落盘与清理。
 *
 * 统一目录创建、PNG 压缩、稳定 key 命名、孤儿文件清理；各功能只保留自己的目录名与路径语义。
 */
object LocalImageFiles {
    fun directory(
        context: Context,
        dirName: String,
    ): File = File(context.filesDir, dirName).apply { mkdirs() }

    /**
     * 把位图写成 PNG。
     *
     * [stableName] = true 时文件名只由 [key] 决定（同一入口重新导入覆盖旧文件）；
     * false 时追加时间戳（换图留新文件，旧路径由调用方自行删除）。
     */
    fun saveBitmap(
        context: Context,
        dirName: String,
        bitmap: Bitmap?,
        key: String,
        stableName: Boolean = true,
        maxKeyLength: Int = 96,
    ): String? {
        if (bitmap == null || key.isBlank()) return null
        return runCatching {
            val suffix = if (stableName) "" else "_${System.currentTimeMillis()}"
            val file = File(directory(context, dirName), "${safeName(key, maxKeyLength)}$suffix.png")
            file.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            file.absolutePath
        }.getOrNull()
    }

    /** 从流复制一份文件（页面背景等非位图输入）；空内容或复制失败不留下半截文件。 */
    fun saveStream(
        context: Context,
        dirName: String,
        prefix: String,
        extension: String,
        open: () -> InputStream?,
    ): String? = runCatching {
        val file = File(directory(context, dirName), "${prefix}_${System.currentTimeMillis()}.$extension")
        val copied = open()?.use { input ->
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

    /** 清空整个目录（全量 reset 用）。 */
    fun deleteAll(context: Context, dirName: String) {
        runCatching { directory(context, dirName).listFiles()?.forEach { it.delete() } }
    }

    /** 只保留仍被引用的路径（恢复备份后清掉上一份配置遗留的孤儿文件）。 */
    fun deleteUnreferenced(
        context: Context,
        dirName: String,
        referenced: Set<String>,
    ) {
        // 同时按文件名匹配：备份跨安装/跨设备恢复时，JSON 里的绝对路径前缀
        // 可能与当前 filesDir 不同，仅按全路径比较会把刚恢复的图标误删。
        val referencedNames = referenced.mapTo(HashSet()) { File(it).name }
        runCatching {
            directory(context, dirName).listFiles()?.forEach { file ->
                if (file.absolutePath !in referenced && file.name !in referencedNames) file.delete()
            }
        }
    }

    private fun safeName(key: String, maxKeyLength: Int): String {
        val cleaned = sanitizeFileNameSegment(key).take(maxKeyLength)
        // 截断后可能撞名（长包名 / 长 shortcut id）：附稳定哈希保证一一对应。
        return "${cleaned}_${key.hashCode().toUInt().toString(16)}"
    }
}
