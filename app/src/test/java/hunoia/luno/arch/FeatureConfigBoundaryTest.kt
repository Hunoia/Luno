package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * feature 配置边界门禁：UI / Surface 不得直连 [hunoia.luno.config.ConfigProvider]。
 *
 * 允许直接触达配置存储的只有各 feature 的 domain 门面实现，以及明确的服务侧
 * 资源回收逻辑。新增 feature UI 若绕过门面，会在这里失败。
 */
class FeatureConfigBoundaryTest {
    private val featureRoot = "feature/"

    private val facadeFiles =
        setOf(
            "feature/actions/src/main/java/hunoia/luno/domain/action/ActionLibrary.kt",
            "feature/floatball/src/main/java/hunoia/luno/domain/floatball/FloatBallSettingsCenter.kt",
            "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/domain/GridPanelCenter.kt",
            "feature/records/src/main/java/hunoia/luno/records/domain/HabitCenter.kt",
            "feature/records/src/main/java/hunoia/luno/records/domain/TodoCenter.kt",
            "feature/records/src/main/java/hunoia/luno/records/domain/TrendCenter.kt",
            "feature/records/src/main/java/hunoia/luno/records/domain/LedgerCenter.kt",
            "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/domain/BatteryHistoryCenter.kt",
            "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/PanelResources.kt",
            "feature/records/src/main/java/hunoia/luno/records/reminder/habit/HabitReminderNotifier.kt",
            "feature/annotate/src/main/java/hunoia/luno/annotate/store/AnnotateSettingsCenter.kt",
            "feature/link/src/main/java/hunoia/luno/recognition/AppRecognitionHost.kt",
            "feature/link/src/main/java/hunoia/luno/recognition/RecognitionLinks.kt", "feature/appcontrol/src/main/java/hunoia/luno/domain/appcontrol/AppControlCenter.kt",
        )

    @Test
    fun `白名单里的门面文件仍然存在且真的触达配置`() {
        // 防止门禁退化：白名单文件改名 / 不再读配置时必须有人来改这里。
        val missing =
            facadeFiles.filterNot { site ->
                productionFiles.any { it.repoPath() == site && "ConfigProvider" in it.codeText() }
            }
        assertTrue("白名单文件不存在或已不触达 ConfigProvider，请同步本测试：${missing.joinToString()}", missing.isEmpty())
    }

    @Test
    fun `feature ui only touches config through domain facades`() {
        val featureFiles = productionFiles.filter { it.repoPath().startsWith(featureRoot) }
        assertTrue("feature 生产源码为空，Konsist scope 解析失败", featureFiles.isNotEmpty())

        val offenders =
            featureFiles
                .filter { "ConfigProvider" in it.codeText() }
                .map { it.repoPath() }
                .filterNot { it in facadeFiles }

        assertTrue(
            "feature 代码绕过配置门面：\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }
}
