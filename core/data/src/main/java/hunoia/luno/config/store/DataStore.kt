package hunoia.luno.config.store

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.MultiProcessDataStoreFactory
import androidx.datastore.core.Serializer
import hunoia.luno.core.domain.JsonSerializer
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import hunoia.luno.core.LunoLog as Log

/** DataStore 文件落点：唯一权威路径（BootReceiver 等同步读文件处共用）。 */
fun Context.dataStoreFile(fileName: String): File = File("${filesDir.absolutePath}/ds/$fileName")

inline fun <reified T> Context.dataStore(
    fileName: String,
    defValue: T,
): DataStore<T> {
    val targetFile = dataStoreFile(fileName)
    val serializer =
        object : Serializer<T> {
            override val defaultValue: T = defValue

            override suspend fun readFrom(input: InputStream): T {
                val bytes =
                    try {
                        input.readBytes()
                    } catch (e: Exception) {
                        // 空字节会被当成「文件为空」直接回默认值，不走下面的损坏备份；读失败必须留痕。
                        Log.w("DataStore", "read $fileName failed: stream read error", e)
                        ByteArray(0)
                    }
                val string = bytes.decodeToString()
                if (string.isBlank()) {
                    return defaultValue
                }
                return try {
                    val decoded = JsonSerializer.decodeWithSalvage<T>(string)
                    if (decoded.droppedPaths.isNotEmpty()) {
                        Log.e(
                            "DataStore",
                            "read $fileName partially recovered; dropped=${decoded.droppedPaths.joinToString(",")} size=${bytes.size}",
                        )
                        // 留一份原始文件作恢复证据；同一份字节已备份过就跳过（双进程 / 重启不重复堆备份）。
                        keepCorruptBackup(targetFile, bytes)
                    }
                    decoded.value
                } catch (e: Exception) {
                    Log.e("DataStore", "read $fileName failed: ${e::class.simpleName} ${e.message} size=${bytes.size}")
                    // 先留一份不可解析的原文件：直接回默认值的话，下一次任意 updateData 就会把
                    // 默认值整份写回，原数据再无恢复可能。
                    if (bytes.isNotEmpty()) keepCorruptBackup(targetFile, bytes)
                    defaultValue
                }
            }

            override suspend fun writeTo(
                t: T,
                output: OutputStream,
            ) {
                try {
                    val string = JsonSerializer.encodeToString(t)
                    output.write(string.encodeToByteArray())
                } catch (e: Exception) {
                    Log.e("DataStore", "write $fileName failed: ${e::class.simpleName} ${e.message}")
                    throw e
                }
            }
        }
    return MultiProcessDataStoreFactory.create(serializer) {
        targetFile
    }
}

/** 保留一份原始坏文件；已有内容相同的备份时不重复创建。 */
@PublishedApi
internal fun keepCorruptBackup(targetFile: File, bytes: ByteArray) {
    runCatching {
        val dir = targetFile.parentFile ?: return
        dir.mkdirs()
        val existing =
            dir.listFiles { f -> f.isFile && f.name.startsWith("${targetFile.name}.bak.") }
                ?.sortedByDescending { it.name }
                .orEmpty()
        if (existing.any { it.length() == bytes.size.toLong() && it.readBytes().contentEquals(bytes) }) return
        val stamp = System.currentTimeMillis()
        val backup = File("${targetFile.absolutePath}.bak.$stamp")
        backup.writeBytes(bytes)
        pruneBackups(targetFile, keep = 3)
    }.onFailure {
        Log.w("DataStore", "keep corrupt backup ${targetFile.name} failed: ${it.message}")
    }
}

/** 只保留最近 [keep] 份 `<file>.bak.<timestamp>`，防止反复坏文件把存储撑大。 */
@PublishedApi
internal fun pruneBackups(
    target: File,
    keep: Int,
) {
    val dir = target.parentFile ?: return
    val prefix = "${target.name}.bak."
    val backups =
        dir
            .listFiles { f -> f.isFile && f.name.startsWith(prefix) }
            ?.sortedByDescending { it.name }
            ?: return
    backups.drop(keep).forEach { runCatching { it.delete() } }
}
