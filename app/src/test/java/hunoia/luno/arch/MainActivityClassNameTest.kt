package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 记账通知里写死的 MainActivity 类名必须与源码 / 清单一致。
 *
 * `:feature:link` 不能引用 `:app` 的类，所以通知的「手动记一笔」用显式组件名拉起；
 * 类名一漂移，按钮就静默失效（`resolveActivity` 为 null，通知里连按钮都不出现）。
 */
class MainActivityClassNameTest {

    @Test
    fun `ledger notification activity name matches manifest and source`() {
        val root = repoRoot()
        val declared = File(
            root,
            "feature/link/src/main/java/hunoia/luno/recognition/LedgerNotificationExtras.kt",
        ).readText()
        val className = Regex("""MAIN_ACTIVITY_CLASS\s*=\s*"([^"]+)"""")
            .find(declared)
            ?.groupValues
            ?.get(1)
            ?: error("MAIN_ACTIVITY_CLASS 未声明")

        val simpleName = className.substringAfterLast('.')
        val source = File(root, "app/src/main/java/${className.replace('.', '/')}.kt")
        assertTrue("源码不存在：$source", source.isFile)
        assertTrue(
            "源码类名不是 $simpleName",
            source.readText().lineSequence().any { it.trim().startsWith("class $simpleName") },
        )

        // 清单用相对名（namespace 来自 build.gradle，不在 manifest 里写 package）：
        // namespace = hunoia.luno，hunoia.luno.ui.MainActivity → .ui.MainActivity。
        val namespace = Regex("""namespace\s*=\s*"([^"]+)"""")
            .find(File(root, "app/build.gradle.kts").readText())
            ?.groupValues
            ?.get(1)
            ?: error("app/build.gradle.kts 缺少 namespace")
        val relativeName = "." + className.removePrefix("$namespace.")
        val manifest = File(root, "app/src/main/AndroidManifest.xml").readText()
        assertTrue(
            "清单里没有 $relativeName",
            manifest.contains("android:name=\"$relativeName\""),
        )
    }

    private fun repoRoot(): File {
        var dir = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (true) {
            if (File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile ?: error("找不到仓库根（settings.gradle.kts）")
        }
    }
}
