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
import hunoia.luno.notes.NoteEditScreen
import hunoia.luno.notes.NotesArchiveScreen
import hunoia.luno.records.ledger.LedgerAccountDetailScreen
import hunoia.luno.records.ledger.LedgerCategoriesScreen
import hunoia.luno.records.ledger.LedgerRulesScreen
import hunoia.luno.records.ledger.LedgerStatsScreen
import hunoia.luno.records.record.EntryBatchRecordScreen
import hunoia.luno.records.record.EntryDetailScreen
import hunoia.luno.records.record.EntryEditScreen
import hunoia.luno.records.record.EntryListScreen
import hunoia.luno.records.record.EntryReviewScreen
import hunoia.luno.records.todo.TodoGroupsScreen
import hunoia.luno.records.todo.TodoSettingsScreen
import hunoia.luno.records.trend.TrendCompareScreen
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
        myComposable<EntryList> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            EntryListScreen(
                onBack = { navController.popBackStack() },
                onOpenEntry = { entryId -> guardedNavigate(EntryDetail(entryId)) },
                onNewEntry = { guardedNavigate(EntryEdit("")) },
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
        myComposable<EntryEdit> {
            EntryEditScreen(
                entryId = it.toRoute<EntryEdit>().entryId.takeIf { id -> id.isNotBlank() },
                onBack = { navController.popBackStack() },
            )
        }
        myComposable<EntryDetail> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            val route = it.toRoute<EntryDetail>()
            EntryDetailScreen(
                entryId = route.entryId,
                onBack = { navController.popBackStack() },
                onEdit = { entryId -> guardedNavigate(EntryEdit(entryId)) },
                onOpenCompare = { guardedNavigate(TrendCompare) },
                openRecord = route.openRecord,
            )
        }
        myComposable<EntryBatchRecord> {
            EntryBatchRecordScreen(
                onBack = { navController.popBackStack() },
            )
        }
        myComposable<EntryReview> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            EntryReviewScreen(
                onBack = { navController.popBackStack() },
                onOpenEntry = { entryId -> guardedNavigate(EntryDetail(entryId)) },
            )
        }
        myComposable<TodoSettings> {
            val guardedNavigate = rememberGuardedNavigate(navController)
            TodoSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenGroups = { guardedNavigate(TodoGroups) },
            )
        }
        myComposable<TodoGroups> {
            TodoGroupsScreen(onBack = { navController.popBackStack() })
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
        myComposable<LedgerRules> {
            LedgerRulesScreen(onBack = { navController.popBackStack() })
        }
    }
}
