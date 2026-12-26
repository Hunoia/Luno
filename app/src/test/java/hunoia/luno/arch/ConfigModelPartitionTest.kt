package hunoia.luno.arch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 配置模型分区门禁（architecture §7 / §14.1）。
 *
 * 大版本前把 `config/model` 按域拆成 records / notification / alert / recognition /
 * appearance / system 子包。主包只保留共享原语与聚合根；新增领域配置必须进子包，
 * 否则主包会重新长成平铺大包。
 */
class ConfigModelPartitionTest {
    // 纯 JVM 配置 schema 已迁至 :core:config（notification 子包作为通知呈现契约留在 :core:domain）。
    private val base = "core/config/src/main/kotlin/hunoia/luno/config/model/"

    /** 允许直接放在主包的共享原语 / 聚合根。新增文件必须先判断是否属于某个域。 */
    private val allowedBaseFiles =
        setOf(
            "ActionPanel.kt",
            "ActivityFloatSettings.kt",
            "AdvancedSettings.kt",
            "AppDrawerWidgetParams.kt",
            "BuiltinPaletteCatalog.kt",
            "ButtonVisibility.kt",
            // FloatBallSettings 聚合根下的胶囊子记录（通知 / 结果 / 到达提示），与聚合根同包。
            "CapsuleSettings.kt",
            "ClipFloatSettings.kt",
            "ClipboardHistory.kt",
            "ClipboardSettings.kt",
            "ColorSpec.kt",
            "DirectionActions.kt",
            "DirectionLayoutMath.kt",
            "FloatBallSettings.kt",
            "GestureActions.kt",
            "GestureButtonActionSettings.kt",
            "GestureTriggerType.kt",
            "GridPanel.kt",
            "GridPanelDefaults.kt",
            "GridPanelItem.kt",
            "GridPanelItemLayout.kt",
            "HomeDockTabs.kt",
            "HomeFeatureBar.kt",
            "HomeReachability.kt",
            "ListStyle.kt",
            "MotionSettings.kt",
            "OpenAppOrUrlData.kt",
            "OverscrollPageSettings.kt",
            "PaletteExtraction.kt",
            "PanelDock.kt",
            // 面板键盘行为：GridPanel / SinglePanel 两个聚合根共用的共享原语枚举。
            "PanelKeyboardMode.kt",
            "PointerPlacement.kt",
            "PowerStatsWidgetParams.kt",
            "QuickAppLauncherSettings.kt",
            "QuickAppSnapshot.kt",
            "QuickSearchSettings.kt",
            "ScreenPickSettings.kt",
            "SearchEngineSeed.kt",
            "SearchLaunch.kt",
            "SinglePanel.kt",
            "SurfacePlacement.kt",
            "SysMonitorWidgetParams.kt",
            "WebCardSettings.kt",
        )

    private val domainPackages =
        setOf(
            "records",
            "alert",
            "recognition",
            "appearance",
            "system",
        )

    @Test
    fun `配置模型主包只保留共享原语`() {
        val files =
            productionFiles
                .map { it.repoPath() }
                .filter { it.startsWith(base) }
                .map { it.removePrefix(base) }
                .filter { '/' !in it }
                .toSet()

        assertTrue("config/model 生产源码为空，Konsist scope 解析失败", files.isNotEmpty())
        assertEquals(
            "config/model 主包新增了未登记的配置文件；领域配置请放进 records / notification / alert / " +
                "recognition / appearance / system 子包（architecture §7）：$files",
            allowedBaseFiles,
            files,
        )
    }

    @Test
    fun `已拆分的领域子包仍然存在`() {
        val present =
            productionFiles
                .map { it.repoPath() }
                .filter { it.startsWith(base) }
                .map { it.removePrefix(base) }
                .filter { '/' in it }
                .map { it.substringBefore('/') }
                .toSet()

        assertEquals(
            "配置模型领域子包与评审结论不一致；删除 / 改名必须同步本门禁（architecture §7）",
            domainPackages,
            present,
        )
    }
}
