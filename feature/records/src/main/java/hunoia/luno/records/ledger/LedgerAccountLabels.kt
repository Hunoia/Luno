package hunoia.luno.records.ledger

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.records.LedgerAccountType
import hunoia.luno.records.R

/**
 * 账户类型的中文标签：资产页与账户管理页共用一份，避免两处 `when` 漂移（ui-guidelines §1 第 1 条）。
 */
@Composable
fun accountTypeLabel(type: LedgerAccountType): String = stringResource(
    when (type) {
        LedgerAccountType.CASH -> R.string.ledger_account_type_cash
        LedgerAccountType.BANK -> R.string.ledger_account_type_bank
        LedgerAccountType.CREDIT -> R.string.ledger_account_type_credit
        LedgerAccountType.INVEST -> R.string.ledger_account_type_invest
        LedgerAccountType.OTHER -> R.string.ledger_account_type_other
    },
)
