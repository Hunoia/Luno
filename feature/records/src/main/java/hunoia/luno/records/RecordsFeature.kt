package hunoia.luno.records

import hunoia.luno.core.extension.FeatureEntry
import hunoia.luno.core.extension.FeatureProcess
import hunoia.luno.core.extension.PageContributor
import hunoia.luno.core.extension.PageEntry
import hunoia.luno.core.extension.PageTarget

/**
 * 记录域的功能插件声明：页面入口 + 功能身份。
 *
 * 这是「模块自声明」的样板：新增页面只改本文件，`:app` 的导航 / 动作 / 首页
 * 都从 [PageContributor] 聚合，不手抄清单。
 */
object RecordsFeature : PageContributor {

    override val entry = FeatureEntry(
        id = "records",
        label = "记录",
        iconId = "today",
        process = FeatureProcess.MAIN,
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
}
