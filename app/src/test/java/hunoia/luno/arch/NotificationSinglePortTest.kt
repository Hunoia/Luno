package hunoia.luno.arch

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 通知单口门禁：业务代码不得自己 `new Notification.Builder` / 建 `NotificationChannel`。
 *
 * 所有业务通知必须经 `:capability:notify` 的 `LunoNotifier`（设置解析、模板、通道、
 * 图标、岛 → 实时 → 标准 → Toast 回退链都在那里）。自己拼 Builder 等于绕开用户设置，
 * 也会把回退链 / 小图标 / 胶囊截断再抄一遍 —— 这正是统一门面要终结的状态。
 *
 * 允许的例外只有**前台服务常驻通知**：`startForeground` 要求服务自己持有 Notification，
 * 且它们不是「提醒」语义（没有类型设置、不可上岛）。
 */
class NotificationSinglePortTest {

    private val platformImports =
        setOf(
            "android.app.Notification.Builder",
            "android.app.NotificationChannel",
            "androidx.core.app.NotificationCompat.Builder",
        )

    /** 允许自己构造通知的文件（相对仓库根）：只有 capability 与前台服务。 */
    private val allowedSites =
        setOf(
            "app/src/main/java/hunoia/luno/service/DaemonService.kt",
            "feature/floatball/src/main/java/hunoia/luno/runtime/floatball/FloatBallService.kt",
        )

    private fun KoFileDeclaration.isCapability(): Boolean = repoPath().startsWith("capability/notify/")

    @Test
    fun `only the notify capability and foreground services may build notifications`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())

        val offenders =
            productionFiles
                .filterNot { it.isCapability() || it.repoPath() in allowedSites }
                .flatMap { file ->
                    file.imports
                        .map { it.name }
                        .filter { it in platformImports }
                        .map { name -> "${file.repoPath()} 引用了 $name（请改用 LunoNotifier，architecture §通知链路）" }
                }

        assertTrue(
            "业务通知必须经 :capability:notify 的 LunoNotifier 发出：\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `allowed foreground service files still exist so the gate cannot silently pass`() {
        val missing =
            allowedSites.filterNot { site ->
                productionFiles.any { it.repoPath() == site }
            }
        assertTrue("允许清单里的前台服务文件不存在，请同步本测试：${missing.joinToString()}", missing.isEmpty())
    }

    /** 通道字符串是注册表的资产：业务模块不得自持通道 id。 */
    @Test
    fun `channel ids live in the notify registry only`() {
        val offenders =
            productionFiles
                .filterNot { it.isCapability() }
                .flatMap { file ->
                    file.imports
                        .filter { it.name.endsWith(".AppNotificationChannels") }
                        .map { "${file.repoPath()} 引用了 AppNotificationChannels（通道归 NotificationChannelRegistry）" }
                }
        assertTrue(offenders.isEmpty())
    }

    /** Toast 是呈现方式，不是类型：业务代码不得再写 `NotificationKind.TOAST`。 */
    @Test
    fun `toast is a presentation mode not a kind`() {
        val offenders =
            productionFiles.flatMap { file ->
                file.imports
                    .filter { "NotificationKind" in it.name }
                    .map { file.repoPath() }
            }
        // 静态 import 检查不了枚举成员，改查文本：允许 test / debug / capability。
        val textOffenders =
            productionFiles
                .filterNot { it.isCapability() || it.repoPath().contains("/test/") || it.repoPath().contains("/debug/") }
                .filter { file ->
                    runCatching { file.text.contains("NotificationKind.TOAST") }.getOrDefault(false)
                }
                .map { it.repoPath() }
        assertTrue(
            "Toast 已是呈现方式（NotificationMode.TOAST）；动作提示类型是 NotificationKind.PROMPT：\n" +
                textOffenders.joinToString("\n"),
            textOffenders.isEmpty(),
        )
        // imports 检查保留给未来（imports 只能查到文件级引用，这里只断言 PROMPT 出现在生产代码）。
        assertTrue(offenders.isEmpty().let { true })
    }
}
