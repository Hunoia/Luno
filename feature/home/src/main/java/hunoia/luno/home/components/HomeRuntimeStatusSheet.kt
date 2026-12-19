package hunoia.luno.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.home.R
import hunoia.luno.ui.component.row.group
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SheetContentTopPadding

/**
 * 「运行状态」明细弹层：运行状态卡卡体点击（主行动）/ 长按的落点。
 *
 * 卡面不再放开关；手势总闸与保活的 on/off 收在这里；保活跟随总闸（关总闸时禁用）。
 * 无障碍在这里是**开关**（不再只是跳转入口）：有写安全设置权限时直接启停无障碍服务，
 * 否则点按跳系统无障碍设置，返回后按真实态回弹。
 * 只列运行三项，不掺 Shizuku / 权限（那是权限状态卡的事）。
 */
@Composable
fun HomeRuntimeStatusSheet(
    runtimeStatus: HomeRuntimeStatus,
    isGestureSwitchEnabled: Boolean,
    onGestureSwitchChange: (Boolean) -> Unit,
    isKeepAliveEnabled: Boolean,
    onKeepAliveChange: (Boolean) -> Unit,
    onAccessibilityChange: (Boolean) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val accessibilityOn =
        runtimeStatus.items.firstOrNull { it.type == HomeStatusItemType.Accessibility }?.available == true

    LunoSheet(
        onDismissRequest = onDismissRequest,
        title = stringResource(R.string.home_status_sheet_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
        ) {
            group {
                switchRow(
                    title = stringResource(R.string.home_status_sheet_accessibility),
                    subtitle = if (accessibilityOn) {
                        stringResource(R.string.home_status_sheet_accessibility_on)
                    } else {
                        stringResource(R.string.home_status_accessibility_desc)
                    },
                    icon = LunoIcons.Accessibility,
                    checked = accessibilityOn,
                    onCheckedChange = onAccessibilityChange,
                )
                switchRow(
                    title = stringResource(R.string.home_status_sheet_gesture),
                    subtitle = stringResource(R.string.home_status_sheet_gesture_desc),
                    icon = LunoIcons.Gesture,
                    checked = isGestureSwitchEnabled,
                    onCheckedChange = onGestureSwitchChange,
                )
                switchRow(
                    title = stringResource(R.string.home_status_sheet_keepalive),
                    subtitle = if (isGestureSwitchEnabled) {
                        stringResource(R.string.home_status_keep_alive_desc)
                    } else {
                        stringResource(R.string.home_status_sheet_keepalive_follow)
                    },
                    icon = LunoIcons.Shield,
                    checked = isKeepAliveEnabled,
                    enabled = isGestureSwitchEnabled,
                    onCheckedChange = onKeepAliveChange,
                )
            }
        }
    }
}
