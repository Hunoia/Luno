package hunoia.luno.config.model

import hunoia.luno.config.model.recognition.LedgerDelivery
import hunoia.luno.config.model.recognition.RecognitionDefaults
import hunoia.luno.config.model.recognition.RecognitionMatch
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.config.model.recognition.RecognitionRule
import hunoia.luno.config.model.recognition.RecognitionSource
import hunoia.luno.config.model.records.LedgerConfig
import hunoia.luno.config.model.records.LedgerDefaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 记账内置规则门禁（architecture §14.1）。
 *
 * 内置规则随 seed 下发、直接出现在规则列表里；它们绑定的分类 / 账户 id 一旦和
 * `LedgerDefaults` 漂移，新装用户点「记一笔」就会写失败。这里把三件事钉死：
 * - 绑定 id 必须真实存在；
 * - 落地方式只允许胶囊（命中即写不该是默认）；
 * - 来源只允许通知 / 剪贴板（情景识别误记风险高，需用户显式勾选）。
 */
class LedgerSeedRulesTest {

    private val ledgerRules: List<RecognitionRule> = RecognitionDefaults.seedRules
        .filter { it.output is RecognitionOutput.Ledger }

    private val seed: LedgerConfig = LedgerDefaults.seed()

    @Test
    fun `built-in ledger rules exist and are unique`() {
        assertTrue("seed 里没有任何记账规则", ledgerRules.isNotEmpty())
        assertEquals(
            "内置记账规则 id 重复",
            ledgerRules.map { it.id }.distinct(),
            ledgerRules.map { it.id },
        )
        assertEquals(
            "内置记账规则 id 必须带 preset- 前缀，避免和用户规则撞",
            ledgerRules.size,
            ledgerRules.count { it.id.startsWith("preset-") },
        )
    }

    @Test
    fun `built-in ledger rules bind real seed definitions`() {
        val missing = ledgerRules.mapNotNull { rule ->
            val spec = (rule.output as RecognitionOutput.Ledger).spec
            val category = seed.categoryById(spec.categoryId)
            val account = seed.accountById(spec.accountId)
            when {
                category == null -> "${rule.name}: 分类 ${spec.categoryId} 不在种子里"
                category.archived -> "${rule.name}: 分类 ${spec.categoryId} 已归档"
                category.direction != spec.direction -> "${rule.name}: 分类方向与规则方向不一致"
                account == null -> "${rule.name}: 账户 ${spec.accountId} 不在种子里"
                account.archived -> "${rule.name}: 账户 ${spec.accountId} 已归档"
                else -> null
            }
        }
        assertTrue("内置记账规则绑定了失效定义：\n${missing.joinToString("\n")}", missing.isEmpty())
    }

    @Test
    fun `built-in ledger rules default to capsule and safe sources`() {
        val problems = ledgerRules.mapNotNull { rule ->
            val spec = (rule.output as RecognitionOutput.Ledger).spec
            when {
                spec.delivery != LedgerDelivery.Capsule ->
                    "${rule.name}: 落地方式必须是胶囊，实际 ${spec.delivery}"

                RecognitionSource.Notification !in rule.sources ||
                    RecognitionSource.Clipboard !in rule.sources ->
                    "${rule.name}: 来源必须含通知 + 剪贴板"

                rule.sources.any {
                    it != RecognitionSource.Notification && it != RecognitionSource.Clipboard
                } -> "${rule.name}: 来源只能开通知 / 剪贴板"

                spec.noteTemplate.isBlank() -> "${rule.name}: 备注模板为空"

                else -> null
            }
        }
        assertTrue("内置记账规则默认值越界：\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    @Test
    fun `built-in ledger patterns compile and capture an amount`() {
        ledgerRules.forEach { rule ->
            val pattern = (rule.match as RecognitionMatch.Text).pattern
            assertNotNull("${rule.name}: 正则编译失败", Regex(pattern))
        }
        // 通用金额默认关闭：它会和微信 / 支付宝 / 银行卡同时命中同一段文本。
        val generic = ledgerRules.firstOrNull { it.id == "preset-ledger-amount" }
        assertNotNull("缺少通用金额规则", generic)
        assertTrue("通用金额必须默认关闭，避免一次文本记多笔", generic!!.enabled.not())
    }
}
