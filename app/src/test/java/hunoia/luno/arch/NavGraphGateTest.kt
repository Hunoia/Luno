package hunoia.luno.arch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导航插件化门禁（architecture §9.1 / §9.3）。
 *
 * 五件事：
 * 1. `NavContributor` 只有一个声明处（`:ui:design`），模块只实现不另建；
 * 2. `NavHost` 只在 `:app`，且必须消费 `LunoPlugins.nav(...)`；
 * 3. `SideGestureApp` 只是外壳，不得再有页面块；
 * 4. 每个页面块都必须写在 `NavContributor` 实现里（没有「顺手在别处注册一页」的旁路）；
 * 5. `:app` 自有页面数只许减少（下沉到模块后必须同步收紧 [appOwnedPagesBaseline]）。
 */
class NavGraphGateTest {

    private val appNav = "app/src/main/java/hunoia/luno/ui/SideGestureApp.kt"
    private val appNavGraph = "app/src/main/java/hunoia/luno/ui/navigation/AppNavGraph.kt"
    private val appRoutes = "app/src/main/java/hunoia/luno/ui/navigation/Routes.kt"

    /** `:app` 仍自己持有的页面数（设置页尚未下沉）。下沉一页就把这个数字减一。 */
    private val appOwnedPagesBaseline = 23

    private fun file(path: String) = productionFiles.first { it.repoPath() == path }

    @Test
    fun `nav contributor is declared once`() {
        val declarations =
            productionFiles
                .filter { "interface NavContributor" in it.codeText() }
                .map { it.repoPath() }
        assertEquals(
            "NavContributor 只能有一个声明处（:ui:design）",
            listOf("ui/design/src/main/java/hunoia/luno/design/navigation/NavContributor.kt"),
            declarations,
        )
    }

    @Test
    fun `nav host stays in app and consumes contributors`() {
        val text = file(appNav).codeText()
        assertTrue("SideGestureApp 必须调用 LunoPlugins.nav(...)", "LunoPlugins.nav(" in text)
        val hosts =
            productionFiles
                .filter { "NavHost(" in it.codeText() }
                .map { it.repoPath() }
                .toSet()
        assertEquals("NavHost 只允许出现在 :app", setOf(appNav), hosts)
    }

    @Test
    fun `side gesture app has no page blocks`() {
        val text = file(appNav).codeText()
        assertTrue(
            "SideGestureApp 又出现页面块：导航图必须由 NavContributor 聚合，外壳只留 NavHost",
            "myComposable<" !in text,
        )
    }

    @Test
    fun `every destination lives in a nav contributor`() {
        val offenders =
            productionFiles
                .filter { "myComposable<" in it.codeText() }
                .filter { "NavContributor" !in it.codeText() }
                .map { it.repoPath() }
        assertTrue(
            "以下文件直接注册页面但没有实现 NavContributor：\n" + offenders.joinToString("\n"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `app owned pages only shrink`() {
        val count = Regex("""myComposable<""").findAll(file(appNavGraph).codeText()).count()
        assertTrue(
            ":app 自有页面数 $count 超过基线 $appOwnedPagesBaseline：新页面应落在所属模块的 NavContributor 里；" +
                "若确实是组装根页面，请同时说明理由并更新基线",
            count <= appOwnedPagesBaseline,
        )
    }

    @Test
    fun `migrated pages live in their module`() {
        val routes = file(appRoutes).codeText()
        listOf(
            "HabitList", "HabitDetail", "TrendDetail", "LedgerStats", "NotesArchive",
            "SearchEngineSettings", "FloatBallEdit", "FloatBallAlert", "ActionPanelList",
            "AppControl", "ButtonVisibility", "ActionLibraryEdit", "RecognitionRuleEdit",
        ).forEach { route ->
            assertTrue("$route 仍在 :app 的 Routes.kt，导航未下沉", route !in routes)
        }
        val records = file("feature/records/src/main/java/hunoia/luno/records/RecordsFeature.kt").codeText()
        assertTrue("RecordsFeature 必须实现 NavContributor", "NavContributor" in records)
        assertTrue("记录域页面必须由模块自己注册", "myComposable<HabitList>" in records)
        val gridpanel = file("feature/gridpanel/src/main/java/hunoia/luno/gridpanel/GridPanelFeature.kt").codeText()
        assertTrue("面板页面必须由 gridpanel 自己注册", "myComposable<ActionPanelList>" in gridpanel)
    }
}
