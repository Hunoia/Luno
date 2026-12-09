package hunoia.luno.arch

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 记账管理入口分离（结构断言，不判断意图）：
 *
 * - 分类页只管分类：不得出现账户管理符号与 CSV 导入导出实现；
 * - 账户的新建 / 编辑 / 归档只在资产页与账户详情；
 * - CSV 文件读写只有 `LedgerDataTransfer` 一处实现，避免分类页 / 资产页各长一套。
 *
 * 判据按「能力归属」取符号，不做全文关键词扫一遍了事：每条断言都对应一个真实入口。
 */
class LedgerManagementSplitGateTest {

    private val categories = "feature/records/src/main/java/hunoia/luno/records/ledger/LedgerCategoriesScreen.kt"
    private val assets = "feature/records/src/main/java/hunoia/luno/records/ledger/LedgerAssetsScreen.kt"
    private val dataTransfer = "feature/records/src/main/java/hunoia/luno/records/ledger/LedgerDataTransfer.kt"
    private val ledgerCsv = "feature/records/src/main/java/hunoia/luno/records/ledger/LedgerCsv.kt"

    @Test
    fun `分类页只管分类`() {
        val code = codeOf(categories)
        val accountSymbols = listOf(
            "LedgerDefinitionKind.ACCOUNT",
            "accountBalances(",
            "activeAccounts(",
            "ledger_add_account",
            "ledger_accounts_title",
            "ledger_archive_last_account",
        )
        val offenders = accountSymbols.filter { code.contains(it) }
        assertTrue(
            "$categories 出现了账户管理符号 $offenders：账户只在资产页 / 账户详情",
            offenders.isEmpty(),
        )
    }

    @Test
    fun `分类页不承载导入导出`() {
        val code = codeOf(categories)
        val offenders = listOf(
            "ActivityResultContracts",
            "parseLedgerCsv(",
            "encodeLedgerCsv(",
            "LedgerImportPlan",
        ).filter { code.contains(it) }
        assertFalse(
            "$categories 仍包含导入导出实现 $offenders：入口是记账页顶栏 ⋮",
            offenders.isNotEmpty(),
        )
    }

    @Test
    fun `账户新建入口在资产页`() {
        val code = codeOf(assets)
        assertTrue(
            "$assets 没有新建账户入口（ledger_add_account）：账户页要能直接加账户",
            code.contains("ledger_add_account"),
        )
        assertTrue(
            "$assets 没有复用 LedgerDefinitionDialog：新建账户应走同一套定义弹层",
            code.contains("LedgerDefinitionDialog("),
        )
    }

    @Test
    fun `CSV 文件读写只有一份实现`() {
        val offenders = productionFiles
            .filter { it.repoPath() != dataTransfer && it.repoPath() != ledgerCsv }
            .filter { file ->
                val code = file.codeText()
                code.contains("parseLedgerCsv(") || code.contains("encodeLedgerCsv(")
            }
            .map { "${it.repoPath()} 复制了 CSV 导入导出实现（只允许 LedgerDataTransfer 调用）" }
        assertTrue(offenders.joinToString("\n"), offenders.isEmpty())
    }

    private fun codeOf(path: String): String = productionFiles
        .firstOrNull { it.repoPath() == path }
        ?.codeText()
        ?: throw AssertionError("找不到 $path，门禁失效")
}
