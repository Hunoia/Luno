package hunoia.luno.bridge.system

import hunoia.luno.config.model.appearance.LauncherEntry
import hunoia.luno.config.model.appearance.LauncherIconSettings
import hunoia.luno.config.model.appearance.LauncherIconVariant
import hunoia.luno.config.model.appearance.LauncherLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 桌面图标 alias 映射：组件类名必须与 AndroidManifest 里的 6 变体 × 3 名称一一对应。
 *
 * 只测纯函数与 manifest 源文件的对账；真正的 `setComponentEnabledSetting` 在
 * `LauncherIconSwitcher.apply` 里，属于设备行为，不在这里驱动。
 */
class LauncherIconSwitcherTest {
    @Test
    fun `component name follows LauncherIconLabel pattern`() {
        assertEquals(
            "hunoia.luno.LauncherDynamicLuno",
            LauncherIconSwitcher.componentName(LauncherIconVariant.Dynamic, LauncherLabel.Luno),
        )
        assertEquals(
            "hunoia.luno.LauncherSystemTools",
            LauncherIconSwitcher.componentName(LauncherIconVariant.System, LauncherLabel.Tools),
        )
        assertEquals(
            "hunoia.luno.LauncherMonoSettings",
            LauncherIconSwitcher.componentName(LauncherIconVariant.Mono, LauncherLabel.Settings),
        )
        assertEquals(
            "hunoia.luno.LauncherThinLuno",
            LauncherIconSwitcher.componentName(LauncherIconVariant.Thin, LauncherLabel.Luno),
        )
        assertEquals(
            "hunoia.luno.LauncherSolidTools",
            LauncherIconSwitcher.componentName(LauncherIconVariant.Solid, LauncherLabel.Tools),
        )
        assertEquals(
            "hunoia.luno.LauncherReverseSettings",
            LauncherIconSwitcher.componentName(LauncherIconVariant.Reverse, LauncherLabel.Settings),
        )
    }

    @Test
    fun `all variant and label combinations are unique`() {
        val names =
            LauncherIconVariant.entries.flatMap { icon ->
                LauncherLabel.entries.map { label ->
                    LauncherIconSwitcher.componentName(icon, label)
                }
            }
        assertEquals(LauncherIconVariant.entries.size * LauncherLabel.entries.size, names.size)
        assertEquals(names.size, names.distinct().size)
    }

    @Test
    fun `hidden disables every alias`() {
        assertTrue(LauncherIconSwitcher.targetComponents(LauncherIconSettings(hidden = true)).isEmpty())
    }

    @Test
    fun `visible settings target the selected alias`() {
        assertEquals(
            setOf("hunoia.luno.LauncherThinSettings"),
            LauncherIconSwitcher.targetComponents(
                LauncherIconSettings(
                    icon = LauncherIconVariant.Thin,
                    label = LauncherLabel.Settings,
                ),
            ),
        )
    }

    @Test
    fun `secondary entry coexists with the main one`() {
        assertEquals(
            setOf("hunoia.luno.LauncherDynamicLuno", "hunoia.luno.LauncherSolidTools"),
            LauncherIconSwitcher.targetComponents(
                LauncherIconSettings(
                    icon = LauncherIconVariant.Dynamic,
                    label = LauncherLabel.Luno,
                    secondary = LauncherEntry(LauncherIconVariant.Solid, LauncherLabel.Tools),
                ),
            ),
        )
    }

    @Test
    fun `secondary equal to main collapses to a single entry`() {
        assertEquals(
            setOf("hunoia.luno.LauncherDynamicLuno"),
            LauncherIconSwitcher.targetComponents(
                LauncherIconSettings(
                    icon = LauncherIconVariant.Dynamic,
                    label = LauncherLabel.Luno,
                    secondary = LauncherEntry(LauncherIconVariant.Dynamic, LauncherLabel.Luno),
                ),
            ),
        )
    }

    @Test
    fun `every enum combination has a manifest alias`() {
        // 单元测试的工作目录随 Gradle 配置而变：从当前目录向上找仓库根的 manifest 源文件。
        val manifest =
            generateSequence(File(".").absoluteFile) { it.parentFile }
                .map { File(it, "app/src/main/AndroidManifest.xml") }
                .firstOrNull { it.isFile }
        assertTrue(
            "找不到 app/src/main/AndroidManifest.xml：桌面图标 alias 门禁依赖 manifest 对账",
            manifest != null,
        )
        val declared =
            Regex("""android:name="\.Launcher([A-Za-z]+)"""")
                .findAll(manifest!!.readText())
                .map { it.groupValues[1] }
                .toSet()
        val expected =
            LauncherIconVariant.entries.flatMap { icon ->
                LauncherLabel.entries.map { label -> "${icon.name}${label.name}" }
            }.toSet()
        assertEquals(expected, declared)
    }
}
