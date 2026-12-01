package hunoia.luno.bridge.system

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 图标包 `appfilter.xml` 组件名归一化：真实包里有三种写法，必须收敛成同一把 key。
 * 解析器的平台侧（XmlPullParser / Resources）不在这里驱动，只测纯字符串归一化。
 */
class AppIconPacksTest {
    @Test
    fun `ComponentInfo with relative class`() {
        assertEquals(
            "com.tencent.mm/com.tencent.mm.ui.LauncherUI",
            AppIconPacks.normalizeComponent("ComponentInfo{com.tencent.mm/.ui.LauncherUI}"),
        )
    }

    @Test
    fun `ComponentInfo with full class`() {
        assertEquals(
            "com.tencent.mm/com.tencent.mm.ui.LauncherUI",
            AppIconPacks.normalizeComponent("ComponentInfo{com.tencent.mm/com.tencent.mm.ui.LauncherUI}"),
        )
    }

    @Test
    fun `plain component without ComponentInfo wrapper`() {
        assertEquals(
            "com.foo/com.foo.MainActivity",
            AppIconPacks.normalizeComponent("com.foo/com.foo.MainActivity"),
        )
    }

    @Test
    fun `trim surrounding whitespace`() {
        assertEquals(
            "com.foo/com.foo.MainActivity",
            AppIconPacks.normalizeComponent("  ComponentInfo{com.foo/.MainActivity}  "),
        )
    }

    @Test
    fun `malformed entries are rejected`() {
        assertNull(AppIconPacks.normalizeComponent(""))
        assertNull(AppIconPacks.normalizeComponent("com.foo"))
        assertNull(AppIconPacks.normalizeComponent("ComponentInfo{}"))
        assertNull(AppIconPacks.normalizeComponent("com.foo/"))
        assertNull(AppIconPacks.normalizeComponent("/MainActivity"))
    }
}
