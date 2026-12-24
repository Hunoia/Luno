package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页面路由必注册门禁（architecture §9.1 / §9.3，补 `SettingsCatalogGateTest` 的反方向）。
 *
 * `SettingsCatalogGateTest` 保证「设置行 / 首页卡指向的 pageId 必须是已注册路由」——
 * 但那只是**入口 → 页面**方向。反过来「声明了一个页面路由，却没有任何 `myComposable<...>`
 * 注册它」= 一个永远打不开的页面（无入口），现有门禁全绿也抓不到。
 *
 * 判据：`*Routes.kt` 里每个 `data object/class` 页面路由，都必须在某处被 `myComposable<该路由>` 注册。
 * 例外只允许显式的非页面路由（这里目前为空；新增例外必须在下方 allowlist 写明理由）。
 */
class RouteRegistrationGateTest {

    /** 允许「声明了但不注册」的非页面路由（如纯参数占位 / 深链标记）；键为路由名，值为理由。 */
    private val notPageRoutes = emptyMap<String, String>()

    private val routeType = Regex("""data\s+(?:object|class)\s+([A-Za-z_][A-Za-z0-9_]*)""")
    private val registration = Regex("""myComposable<\s*([A-Za-z0-9_.]+)\s*>""")

    @Test
    fun `every declared page route is registered by some nav contributor`() {
        assertTrue("生产源码为空，Konsist scope 解析失败", productionFiles.isNotEmpty())

        val registered =
            productionFiles
                .flatMap { file ->
                    registration.findAll(file.codeText()).map { it.groupValues[1].split('.').last() }
                }.toSet()

        val problems = mutableListOf<String>()
        productionFiles
            .filter { it.repoPath().endsWith("Routes.kt") }
            .forEach { file ->
                routeType.findAll(file.codeText()).forEach { match ->
                    val route = match.groupValues[1]
                    if (route !in registered && route !in notPageRoutes) {
                        problems += "${file.repoPath()} 声明了页面路由 $route，但没有任何 myComposable<$route> 注册它（无入口页面）"
                    }
                }
            }

        assertTrue(
            "以下页面路由没有任何注册（无入口，永远打不开）：\n" + problems.joinToString("\n"),
            problems.isEmpty(),
        )
    }

    @Test
    fun `registration detector sees a known registered route`() {
        // 自检：确保正则确实能从 NavContributor 里抓到注册（防止门禁因解析失效而永远绿）。
        val registered =
            productionFiles
                .flatMap { file ->
                    registration.findAll(file.codeText()).map { it.groupValues[1].split('.').last() }
                }.toSet()
        assertTrue("未从任何文件解析到 myComposable 注册，门禁失效", registered.isNotEmpty())
        assertTrue("Home 应被注册（NavGraphGateTest 也依赖它）", "Home" in registered)
    }
}
