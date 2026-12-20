package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 默认颜色必须跟随主题色（结构门禁）：
 *
 * - 记录项 / 触钮 / 子手势 / 悬浮球的颜色来源默认值是 `ColorSource.Theme`（主色），
 *   不是写死的 ARGB 或随机色；渲染端按当前主题实时解析；
 * - 创建路径不得再写随机色（新增触钮 / 子手势都用主题主色，用户可再改）。
 */
class DefaultColorThemeGateTest {

    private val colorModelFiles = listOf(
        "core/config/src/main/kotlin/hunoia/luno/config/model/records/EntryConfig.kt",
        "core/data/src/main/java/hunoia/luno/config/model/GestureButton.kt",
        "core/data/src/main/java/hunoia/luno/config/model/SubGesture.kt",
        "core/config/src/main/kotlin/hunoia/luno/config/model/FloatBallSettings.kt",
    )

    @Test
    fun `默认颜色来源是主题色`() {
        colorModelFiles.forEach { path ->
            val code = codeOf(path)
            assertTrue(
                "$path 的默认颜色来源不是 ColorSource.Theme：默认色必须跟随主题色",
                code.contains("colorSource: ColorSource = ColorSource.Theme"),
            )
        }
    }

    @Test
    fun `记录项默认色不写死 ARGB 且旧默认色迁移到主题色`() {
        val code = codeOf("core/config/src/main/kotlin/hunoia/luno/config/model/records/EntryConfig.kt")
        assertTrue(
            "EntryConfig.kt 的默认色仍是硬编码 ARGB：默认应跟随主题主色",
            !code.contains("val color: Int = 0xFF4CAF50"),
        )
        assertTrue(
            "EntryConfig.kt 没有把旧默认绿迁到主题主色（migratedLegacyColor）：存量记录项仍是绿点",
            code.contains("fun Entry.migratedLegacyColor()"),
        )
        val repo = codeOf("core/data/src/main/java/hunoia/luno/core/data/entries/EntriesRepository.kt")
        assertTrue(
            "EntriesRepository 读出记录项时没有迁旧默认色",
            repo.contains("migratedLegacyColor()"),
        )
    }

    @Test
    fun `新建触钮与子手势不写随机色`() {
        val button = codeOf("core/data/src/main/java/hunoia/luno/config/model/GestureButton.kt")
        val homeVm = codeOf("feature/home/src/main/java/hunoia/luno/home/HomeVM.kt")
        assertTrue("GestureButton.kt 仍在生成随机色", !button.contains("randomColor") && !button.contains("Random.nextInt"))
        assertTrue("HomeVM.kt 仍在给新子手势写随机色", !homeVm.contains("Random.nextInt"))
    }

    private fun codeOf(path: String): String = productionFiles
        .firstOrNull { it.repoPath() == path }
        ?.codeText()
        ?: throw AssertionError("找不到 $path，门禁失效")
}
