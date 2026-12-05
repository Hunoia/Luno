package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Manifest 导出面门禁（architecture §12 进程边界）：没有 intent-filter 的 Activity 不得 exported。
 *
 * 无 filter 的 Activity 只可能被显式 Intent 或 PendingIntent 启动——两者都以本应用身份发送，
 * 不需要导出。导出而无 filter 等于对任意应用开放一个入口。部件配置页由桌面启动，是唯一例外。
 */
class ManifestExportGateTest {
    /** 允许「无 filter 仍导出」的类名（简写）。新增须过架构评审。 */
    private val exportedWithoutFilter =
        setOf(
            // 桌面部件配置页：由桌面按类名启动
            "HabitWidgetConfigActivity",
            // 桌面入口 activity-alias 的目标 Activity；别名必须指向已导出的 Activity
            "MainActivity",
        )

    private class Decl(val manifest: String, val name: String, val exported: String, val hasFilter: Boolean)

    private fun declarations(): List<Decl> {
        val manifests =
            File("..").walkTopDown().onEnter { it.name !in setOf("build", ".git", ".gradle", ".direnv") }
                .filter { it.isFile && it.name == "AndroidManifest.xml" && "/src/main/" in it.path.replace('\\', '/') }.toList()
        assertTrue("没扫到 src/main/AndroidManifest.xml，路径基准可能变了", manifests.size >= 3)
        val builder = DocumentBuilderFactory.newInstance().newDocumentBuilder()
        return manifests.flatMap { manifest ->
            val root = builder.parse(manifest).documentElement
            elements(root, "activity").map { activity ->
                Decl(
                    manifest.path,
                    activity.getAttribute("android:name").substringAfterLast('.'),
                    activity.getAttribute("android:exported"),
                    elements(activity, "intent-filter").isNotEmpty(),
                )
            }
        }
    }

    private fun elements(parent: Element, tag: String): List<Element> {
        val nodes = parent.getElementsByTagName(tag)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    @Test
    fun `无 intent-filter 的 Activity 不得 exported`() {
        val all = declarations()
        assertTrue("没有检查到任何 Activity，解析可能失效", all.size >= 10)
        val offenders =
            all.filter { !it.hasFilter && it.exported != "false" && it.name !in exportedWithoutFilter }
                .map { "${it.manifest}: ${it.name}" }
        assertTrue(
            "以下 Activity 无 intent-filter 却导出；显式 Intent / PendingIntent 不需要导出，请改 exported=\"false\"：\n" +
                offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `导出例外仍然存在且确实无 filter`() {
        // 防止例外表腐烂：例外页面改名 / 加了 filter / 改成不导出后，必须有人来改这里。
        val seen = declarations().filter { it.name in exportedWithoutFilter && !it.hasFilter && it.exported == "true" }.map { it.name }.toSet()
        assertTrue("导出例外已失效（页面不存在 / 已加 filter / 已不导出），请同步本测试：${exportedWithoutFilter - seen}", seen.containsAll(exportedWithoutFilter))
    }
}
