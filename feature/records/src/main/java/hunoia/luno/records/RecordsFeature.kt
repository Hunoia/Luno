package hunoia.luno.records

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.toRoute
import hunoia.luno.core.extension.FeatureEntry
import hunoia.luno.core.extension.FeatureProcess
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget
import hunoia.luno.design.navigation.NavContributor
import hunoia.luno.design.navigation.myComposable
import hunoia.luno.design.navigation.rememberGuardedNavigate
import hunoia.luno.records.habit.HabitDetailScreen
import hunoia.luno.records.habit.HabitEditScreen
import hunoia.luno.records.habit.HabitListScreen
import hunoia.luno.records.ledger.LedgerAccountDetailScreen
import hunoia.luno.records.ledger.LedgerCategoriesScreen
import hunoia.luno.records.ledger.LedgerStatsScreen
import hunoia.luno.records.note.NoteEditScreen
import hunoia.luno.records.note.NotesArchiveScreen
import hunoia.luno.records.todo.TodoSettingsScreen
import hunoia.luno.records.trend.TrendBatchRecordScreen
import hunoia.luno.records.trend.TrendCompareScreen
import hunoia.luno.records.trend.TrendDetailScreen
import hunoia.luno.records.trend.TrendEditScreen
import java.time.YearMonth

/**
 * 记录域的功能插件声明：页面入口 + 功能身份 + 导航片段。
 *
 * 这是「模块自声明」的样板：新增页面只改本文件，`:app` 的导航 / 动作 / 首页
 * 都从贡献者聚合，不手抄清单。
 */
object RecordsFeature : PageContributor, NavContributor {

    override val entry = FeatureEntry(
        id = "records",
        label = "记录",
        iconId = "today",
        process = FeatureProcess.BOTH,
    )

    override val pages = listOf(
        PageEntry(
            id = "records.ledger",
            label = "记账",
            iconId = "account_balance_wallet",
            target = PageTarget.Tab("Ledger"),
        ),
        PageEntry(
            id = "records.todo",
            label = "待办",
            iconId = "checklist",
            target = PageTarget.Tab("Todos"),
        ),
        PageEntry(
            id = "records.center",
            label = "记录中心",
            iconId = "today",
            target = PageTarget.Tab("Records"),
        ),
        PageEntry(
            id = "records.notes",
            label = "笔记",
            iconId = "description",
            target = PageTarget.Tab("Notes"),
        ),
    )

    override fun NavGraphBuilder.graph(navController: NavHostController) {
        myComposable<HabitList> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            HabitListScreen(
                onBack = { navController.popBackStack() },
                onOpenHabit = { habitId -> guardedNavigate(HabitDetail(habitId)) },
                onNewHabit = { guardedNavigate(HabitEdit("")) },
            )
        }
        myComposable<NoteEdit> {
            NoteEditScreen(
                noteId = it.toRoute<NoteEdit>().noteId.takeIf { id -> id.isNotBlank() },
                onBack = { navController.popBackStack() },
            )
        }
        myComposable<NotesArchive> {
            NotesArchiveScreen(onBack = { navController.popBackStack() })
        }
        myComposable<HabitEdit> {
            HabitEditScreen(
                habitId = it.toRoute<HabitEdit>().habitId.takeIf { id -> id.isNotBlank() },
                onBack = { navController.popBackStack() },
            )
        }
        myComposable<HabitDetail> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            HabitDetailScreen(
                habitId = it.toRoute<HabitDetail>().habitId,
                onBack = { navController.popBackStack() },
                onEdit = { habitId -> guardedNavigate(HabitEdit(habitId)) },
            )
        }
        myComposable<TodoSettings> {
            TodoSettingsScreen(onBack = { navController.popBackStack() })
        }
        myComposable<TrendDetail> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            val route = it.toRoute<TrendDetail>()
            TrendDetailScreen(
                metricId = route.metricId,
                openRecord = route.openRecord,
                onBack = { navController.popBackStack() },
                onEditMetric = { metricId -> guardedNavigate(TrendEdit(metricId)) },
            )
        }
        myComposable<TrendEdit> {
            TrendEditScreen(
                metricId = it.toRoute<TrendEdit>().metricId.takeIf { id -> id.isNotBlank() },
                onBack = { navController.popBackStack() },
            )
        }
        myComposable<TrendBatchRecord> {
            TrendBatchRecordScreen(onBack = { navController.popBackStack() })
        }
        myComposable<TrendCompare> {
            TrendCompareScreen(onBack = { navController.popBackStack() })
        }
        myComposable<LedgerAccountDetail> {
            LedgerAccountDetailScreen(
                accountId = it.toRoute<LedgerAccountDetail>().accountId,
                onBack = { navController.popBackStack() },
            )
        }
        myComposable<LedgerStats> {
            val routeMonth = it.toRoute<LedgerStats>().month
            LedgerStatsScreen(
                initialMonth = runCatching { YearMonth.parse(routeMonth) }.getOrElse { YearMonth.now() },
                onBack = { navController.popBackStack() },
            )
        }
        myComposable<LedgerCategories> {
            LedgerCategoriesScreen(onBack = { navController.popBackStack() })
        }
    }
}
