package hunoia.luno.runtime.floatball

import android.content.Context
import android.os.Build
import android.provider.Settings

/**
 * HyperOS / MIUI 的 freeform 推荐历史：点击通知前把目标包从 `freeform_timestamps` 里摘掉。
 *
 * 系统在**冷启动**目标应用时会参考这份历史，把最近用过小窗的包再次以小窗拉起。通知胶囊
 * 走 `PendingIntent` 直达时无法用 `ActivityOptions` 覆盖（`Joyose` 会二次改写目标窗口模式），
 * 所以只能在发送前清掉这一条推荐依据。热启动直接复用已有全屏 task，不受影响。
 *
 * 只做减法：读不到 / 格式不符就原样放弃；`WRITE_SECURE_SETTINGS` 未授予时静默失败。
 */
internal object FreeformHistory {

    private const val KEY = "freeform_timestamps"

    private val isXiaomi: Boolean =
        Build.MANUFACTURER.equals("Xiaomi", ignoreCase = true) ||
            Build.MANUFACTURER.equals("Redmi", ignoreCase = true) ||
            Build.MANUFACTURER.equals("POCO", ignoreCase = true)

    /** 把 [packageName] 从系统 freeform 历史里摘掉；失败不抛。 */
    fun suppress(context: Context, packageName: String) {
        if (!isXiaomi || packageName.isBlank()) return
        runCatching {
            val resolver = context.contentResolver
            val raw = Settings.Secure.getString(resolver, KEY) ?: return
            val next = purge(raw, packageName) ?: return
            Settings.Secure.putString(resolver, KEY, next)
        }
    }

    /**
     * 纯字符串版本的摘除。值是 JSON 数组，每个元素是一枚字符串 `{pkg=[ts, ts]}`：
     * ```
     * [
     *   "{com.a=[1, 2]}",
     *   "{com.b=[3]}"
     * ]
     * ```
     * 目标包独占的元素整条删掉；同一元素里还混着别的包时只删那一段。包名不含 `,`，
     * 所以只在「逗号 + 下一个包名=」处切开，时间戳数组内的逗号不受影响。值不是预期
     * 形态 / 目标包不在历史里时返回 null。
     */
    internal fun purge(raw: String, packageName: String): String? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("[") || !trimmed.endsWith("]")) return null
        val elements = Regex(""""([^"]*)"""").findAll(trimmed).map { it.groupValues[1] }.toList()
        if (elements.isEmpty()) return null
        var changed = false
        val kept = elements.mapNotNull { element ->
            val next = purgeElement(element, packageName)
            if (next == null) {
                changed = true
                null
            } else {
                if (next != element) changed = true
                next
            }
        }
        if (!changed) return null
        return kept.joinToString(",", prefix = "[", postfix = "]") { "\"$it\"" }
    }

    /** 返回 null = 整个元素都只属于目标包，应删除；返回原文 = 未命中。 */
    private fun purgeElement(element: String, packageName: String): String? {
        if (!element.startsWith("{") || !element.endsWith("}")) return element
        val body = element.substring(1, element.length - 1)
        val entries = body.split(Regex(""",\s*(?=[A-Za-z0-9_.]+\s*=)"""))
        if (entries.none { it.substringBefore('=').trim() == packageName }) return element
        val kept = entries.filterNot { it.substringBefore('=').trim() == packageName }
        if (kept.isEmpty()) return null
        return kept.joinToString(", ", prefix = "{", postfix = "}")
    }
}
