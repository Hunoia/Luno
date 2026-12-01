package hunoia.luno.bridge.system

import hunoia.luno.config.model.LauncherIconSettings
import hunoia.luno.config.model.LauncherIconVariant
import hunoia.luno.config.model.LauncherLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 桌面图标 alias 映射：组件类名必须与 AndroidManifest 里的 4 变体 × 3 名称一一对应。
 *
 * 只测纯函数；真正的 `setComponentEnabledSetting` 在 `LauncherIconSwitcher.apply` 里，
 * 属于设备行为，不在这里驱动。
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
        assertNull(LauncherIconSwitcher.targetComponent(LauncherIconSettings(hidden = true)))
    }

    @Test
    fun `visible settings target the selected alias`() {
        assertEquals(
            "hunoia.luno.LauncherThinSettings",
            LauncherIconSwitcher.targetComponent(
                LauncherIconSettings(
                    icon = LauncherIconVariant.Thin,
                    label = LauncherLabel.Settings,
                ),
            ),
        )
    }
}
