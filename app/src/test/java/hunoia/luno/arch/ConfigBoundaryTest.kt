package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配置边界门禁：UI / Surface 不得直连配置存储。
 *
 * 允许直接触达配置存储的只有各 feature / app 的 domain 门面实现，以及明确的服务侧
 * 资源回收逻辑。范围覆盖 `feature/` 与 `:app` 的全部生产源码——`:app` 里的页面不再
 * 因为「在 app 模块」而免检。新增 UI 若绕过门面，会在这里失败。
 */
class ConfigBoundaryTest {
    /** 直接读 `ConfigProvider` 或 import 配置存储实现的文件都算触达配置存储。 */
    private val storageImportPrefixes = listOf("hunoia.luno.config.store.", "hunoia.luno.config.repository.")

    private val facadeFiles =
        setOf(
            // feature 侧门面实现
            "feature/actions/src/main/java/hunoia/luno/domain/action/ActionLibrary.kt",
            "feature/floatball/src/main/java/hunoia/luno/domain/floatball/FloatBallSettingsCenter.kt",
            "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/domain/GridPanelCenter.kt",
            "feature/records/src/main/java/hunoia/luno/records/domain/HabitCenter.kt",
            "feature/records/src/main/java/hunoia/luno/records/domain/TodoCenter.kt",
            "feature/records/src/main/java/hunoia/luno/records/domain/TrendCenter.kt",
            "feature/records/src/main/java/hunoia/luno/records/domain/LedgerCenter.kt",
            "feature/records/src/main/java/hunoia/luno/records/domain/NotesCenter.kt",
            "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/domain/BatteryHistoryCenter.kt",
            "feature/gridpanel/src/main/java/hunoia/luno/gridpanel/PanelResources.kt",
            "feature/records/src/main/java/hunoia/luno/records/reminder/habit/HabitReminderNotifier.kt",
            "feature/annotate/src/main/java/hunoia/luno/annotate/store/AnnotateSettingsCenter.kt",
            // 识别器宿主：配置只用于「哪些应用参与识别」的白名单读取
            "feature/link/src/main/java/hunoia/luno/recognition/AppRecognitionHost.kt",
            "feature/link/src/main/java/hunoia/luno/recognition/RecognitionLinks.kt",
            "feature/appcontrol/src/main/java/hunoia/luno/domain/appcontrol/AppControlCenter.kt",
        )

    /** `:app` 侧的域门面实现：主进程的备份 / 剪贴板 / 系统设置用例。 */
    private val appDomainFacades =
        setOf(
            "app/src/main/java/hunoia/luno/domain/backup/AutoBackupCenter.kt",
            "app/src/main/java/hunoia/luno/domain/backup/AutoBackupWorker.kt",
            "app/src/main/java/hunoia/luno/domain/backup/BackupCenter.kt",
            "app/src/main/java/hunoia/luno/domain/clipboard/ClipboardUseCases.kt",
            "app/src/main/java/hunoia/luno/domain/system/FloatBallUseCase.kt",
            "app/src/main/java/hunoia/luno/domain/system/KeepAliveUseCase.kt",
            "app/src/main/java/hunoia/luno/domain/system/LunoRecentsUseCase.kt",
            "app/src/main/java/hunoia/luno/domain/system/PermissionStateUseCase.kt",
            "feature/settings/src/main/java/hunoia/luno/settings/notification/PersistentNotificationHidingUseCase.kt",
        )

    /**
     * 服务侧例外：常驻服务 / 运行时直接读自身配置。
     *
     * `GestureCoordinator` 与 `SurfaceActionRuntime` 是 A3 登记的「迁出前运行时」：
     * 它们属于执行装配链，不是页面；迁到独立模块时这两条白名单要一起删。
     */
    private val serviceSide =
        setOf(
            "app/src/main/java/hunoia/luno/service/BatteryHistoryRecorder.kt",
            "app/src/main/java/hunoia/luno/service/DaemonService.kt",
            "app/src/main/java/hunoia/luno/service/ServiceAutoStart.kt",
            "app/src/main/java/hunoia/luno/runtime/GestureCoordinator.kt",
            "app/src/main/java/hunoia/luno/runtime/SurfaceActionRuntime.kt",
        )

    private val allowList = facadeFiles + appDomainFacades + serviceSide

    @Test
    fun `白名单里的门面文件仍然存在且真的触达配置`() {
        // 防止门禁退化：白名单文件改名 / 不再读配置时必须有人来改这里。
        val missing =
            allowList.filterNot { site ->
                productionFiles.any { file -> file.repoPath() == site && touchesConfig(file.codeText(), file.imports.map { it.name }) }
            }
        assertTrue("白名单文件不存在或已不触达配置存储，请同步本测试：${missing.joinToString()}", missing.isEmpty())
    }

    @Test
    fun `ui only touches config through domain facades`() {
        val scanned = productionFiles.filter { it.repoPath().startsWith("feature/") || it.moduleName == "app" }
        assertTrue("生产源码为空，Konsist scope 解析失败", scanned.isNotEmpty())

        val offenders =
            scanned
                .filter { touchesConfig(it.codeText(), it.imports.map { i -> i.name }) }
                .map { it.repoPath() }
                .filterNot { it in allowList }

        assertTrue(
            "UI / 非门面代码绕过配置存储：\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    private fun touchesConfig(
        code: String,
        imports: List<String>,
    ): Boolean = "ConfigProvider" in code || imports.any { name -> storageImportPrefixes.any { name.startsWith(it) } }
}
