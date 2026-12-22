package hunoia.luno.ui.component

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.design.R
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.delay

/**
 * 破坏性 icon 按钮的**两段式内联确认**（ui-guidelines §4.4「破坏性动作自担二次确认」）。
 *
 * 给 sheet / 页面顶栏这类**不能再叠弹层**的位置用：第一次点只把图标从 [icon]（默认删除）
 * 换成 [armedIcon]（确认 ✓，`error` 色）**武装**，再点一次才执行 [onConfirm]；期间不弹任何
 * 弹层，避开「弹层内再开确认弹层」的禁令。
 *
 * [disarmMillis] 内没有二次确认就自动复位回原图标，避免按钮一直停在「待确认」被误触。
 */
@Composable
fun ConfirmDestructiveIconButton(
    contentDescription: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: LunoIcon = LunoIcons.Delete,
    armedIcon: LunoIcon = LunoIcons.Check,
    disarmMillis: Long = 3000L,
) {
    var armed by remember { mutableStateOf(false) }
    // 武装后自动复位：一直亮着「确认」会被误当成普通删除按钮再点一次。
    LaunchedEffect(armed) {
        if (armed) {
            delay(disarmMillis)
            armed = false
        }
    }
    val colors: IconButtonColors = if (armed) {
        IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.error)
    } else {
        IconButtonDefaults.iconButtonColors()
    }
    PressIconButton(
        onClick = {
            if (armed) {
                armed = false
                onConfirm()
            } else {
                armed = true
            }
        },
        modifier = modifier,
        enabled = enabled,
        colors = colors,
    ) {
        Icon(
            imageVector = (if (armed) armedIcon else icon).vector,
            contentDescription = if (armed) {
                stringResource(R.string.confirm)
            } else {
                contentDescription
            },
        )
    }
}
