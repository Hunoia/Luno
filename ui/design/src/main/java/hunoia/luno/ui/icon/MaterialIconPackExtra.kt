package hunoia.luno.ui.icon

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.sharp.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CurrencyExchange
import androidx.compose.material.icons.filled.LocalAtm
import androidx.compose.material.icons.filled.RequestQuote
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.AttachMoney
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.LocalAtm
import androidx.compose.material.icons.outlined.RequestQuote
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.LocalAtm
import androidx.compose.material.icons.rounded.RequestQuote
import androidx.compose.material.icons.sharp.AccountBalance
import androidx.compose.material.icons.sharp.AttachMoney
import androidx.compose.material.icons.sharp.CurrencyExchange
import androidx.compose.material.icons.sharp.LocalAtm
import androidx.compose.material.icons.sharp.RequestQuote
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * 记账新增的银行语义图标，单独一份。
 *
 * `MaterialIconPack.kt` 已是体量棘轮存量文件（只减不增），新增映射放在这里再由它 `.plus(...)`
 * 合并；`IconPackBoundaryTest` 会把本文件与主文件一起纳入 Material 基线覆盖检查。
 */
internal object MaterialIconPackExtra {

    val filled: Map<String, ImageVector> = hashMapOf(
        "account_balance" to Icons.Filled.AccountBalance,
        "attach_money" to Icons.Filled.AttachMoney,
        "currency_exchange" to Icons.Filled.CurrencyExchange,
        "local_atm" to Icons.Filled.LocalAtm,
        "receipt_long" to Icons.AutoMirrored.Filled.ReceiptLong,
        "request_quote" to Icons.Filled.RequestQuote,
    )

    val outlined: Map<String, ImageVector> = hashMapOf(
        "account_balance" to Icons.Outlined.AccountBalance,
        "attach_money" to Icons.Outlined.AttachMoney,
        "currency_exchange" to Icons.Outlined.CurrencyExchange,
        "local_atm" to Icons.Outlined.LocalAtm,
        "receipt_long" to Icons.AutoMirrored.Outlined.ReceiptLong,
        "request_quote" to Icons.Outlined.RequestQuote,
    )

    val rounded: Map<String, ImageVector> = hashMapOf(
        "account_balance" to Icons.Rounded.AccountBalance,
        "attach_money" to Icons.Rounded.AttachMoney,
        "currency_exchange" to Icons.Rounded.CurrencyExchange,
        "local_atm" to Icons.Rounded.LocalAtm,
        "receipt_long" to Icons.AutoMirrored.Rounded.ReceiptLong,
        "request_quote" to Icons.Rounded.RequestQuote,
    )

    val sharp: Map<String, ImageVector> = hashMapOf(
        "account_balance" to Icons.Sharp.AccountBalance,
        "attach_money" to Icons.Sharp.AttachMoney,
        "currency_exchange" to Icons.Sharp.CurrencyExchange,
        "local_atm" to Icons.Sharp.LocalAtm,
        "receipt_long" to Icons.AutoMirrored.Sharp.ReceiptLong,
        "request_quote" to Icons.Sharp.RequestQuote,
    )
}
