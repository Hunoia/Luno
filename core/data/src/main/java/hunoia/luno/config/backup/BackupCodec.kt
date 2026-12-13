package hunoia.luno.config.backup

import hunoia.luno.config.model.data.Backup
import hunoia.luno.config.model.data.BackupDomain
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.JsonSerializer
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import java.util.Base64

/** 段级容错解码的结果：尽力解出的备份 + 读不回来的域。 */
internal data class DecodedBackup(
    val backup: Backup,
    val unreadableDomains: Set<BackupDomain>,
)

/**
 * 备份解码：**段级容错**。
 *
 * 先按整份解（常态，语义与旧实现一致）；失败时逐段重试，只把解不出来的段置空，
 * 同机其它段照常恢复。这样「一个字段写坏」不会再让整份备份被拒。
 *
 * 返回 `null` 只有一种情况：外层结构不可信（Base64 / JSON 对象 / 版本字段本身坏了），
 * 此时无法判断任何一段的语义，必须整份拒绝。
 */
internal object BackupCodec {
    fun decode(bytes: ByteArray): DecodedBackup? {
        val text = runCatching { String(Base64.getDecoder().decode(bytes)) }.getOrNull() ?: return null
        val root =
            runCatching { JsonSerializer.globalJson.parseToJsonElement(text) }.getOrNull() as? JsonObject
                ?: return null
        decodeRoot(root)?.let { return DecodedBackup(it, emptySet()) }

        var pruned = root
        val failed = mutableListOf<BackupSection<*>>()
        BackupSections.all.forEach { section ->
            val element = pruned[section.key] ?: return@forEach
            // 显式 null 是「该段没有内容」的正常形态，不是解码失败。
            if (element is JsonNull) return@forEach
            if (section.decode(element) != null) return@forEach
            failed += section
            pruned = JsonObject(pruned - section.key)
        }
        val backup = decodeRoot(pruned) ?: return null
        if (failed.isNotEmpty()) {
            // 日志只记段名与域：具体异常可能是「未知枚举」这类正常设计变更，不值得刷屏。
            LunoLog.w(LOG_TAG, "backup sections unreadable: ${failed.joinToString { "${it.key}(${it.domain})" }}")
        }
        return DecodedBackup(backup, failed.map { it.domain }.toSet())
    }

    private fun decodeRoot(root: JsonObject): Backup? = runCatching {
        JsonSerializer.globalJson.decodeFromJsonElement(Backup.serializer(), root)
    }.getOrNull()
}
