package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 线程契约门禁（architecture §4.6）：生产代码不得 `runBlocking` / `GlobalScope`。
 *
 * 同步阻塞只允许出现在**登记例外**里，且例外文件必须自带 `assertNotMainThread` 守卫，
 * 防止阻塞事务被搬到主线程调用。
 */
class ThreadingContractTest {
    /** 登记例外（相对仓库根）：必须是「本质同步、整体跑在后台线程」的事务。新增须过架构评审并写进 §4.6。 */
    private val blockingExceptions =
        setOf(
            // 超级岛鉴权绕过：断网 → notify → 恢复，shell 调用包在同步事务里
            "capability/notify/src/main/java/hunoia/luno/capability/notify/XmsfGate.kt",
        )

    private val blocking = Regex("""\brunBlocking\s*[(\{]|\bGlobalScope\b""")

    @Test
    fun `生产代码禁用 runBlocking 与 GlobalScope`() {
        val offenders =
            productionFiles
                .filter { blocking.containsMatchIn(it.codeText()) }
                .map { it.repoPath() }
                .filterNot { it in blockingExceptions }

        assertTrue(
            "以下文件新增了 runBlocking / GlobalScope；运行时链路不得阻塞（architecture §4.6），" +
                "确属同步事务的请登记例外并加 assertNotMainThread：\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `登记例外仍然存在且带主线程守卫`() {
        // 防止例外表腐烂：文件改名 / 不再阻塞 / 守卫被删，都要有人来改这里。
        val broken =
            blockingExceptions.filter { path ->
                val file = productionFiles.firstOrNull { it.repoPath() == path }
                file == null || !blocking.containsMatchIn(file.codeText()) || "assertNotMainThread(" !in file.codeText()
            }
        assertTrue("线程契约例外已失效（不存在 / 不再阻塞 / 缺 assertNotMainThread），请同步本测试：$broken", broken.isEmpty())
    }
}
