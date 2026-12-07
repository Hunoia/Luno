package hunoia.luno.runtime.floatball

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import hunoia.luno.bridge.ui.DensityProvider
import hunoia.luno.config.model.recognition.RecognitionOutput
import hunoia.luno.floatball.R
import hunoia.luno.runtime.floatball.inbox.BadgeState
import hunoia.luno.runtime.floatball.inbox.CapsuleMenuAction
import hunoia.luno.runtime.floatball.inbox.NotificationItem
import hunoia.luno.runtime.floatball.inbox.ResultItem
import hunoia.luno.runtime.floatball.inbox.ResultPrimaryAction
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.SearchIconCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 胶囊渲染的**叶子**部件与纯映射：不读窗口状态、只依赖入参 / 资源，可从
 * [BallCapsuleWindow] 整体抽出并独立复用 / 测试。
 *
 * 只搬「没有窗口状态依赖」的：角标文案、未读角标、动作图标 / 文案、结果行标题 / 正文 /
 * 按钮文案。深度耦合形变几何与手势状态的主体（`CapsuleMorph` / `CapsuleStack` 等）仍留在
 * 窗口，待状态持有者重构后另行迁出。
 */

/** 未读数角标：正圆（直径固定，数字只占一位），无数字时就是一个红点。 */
@Composable
internal fun CountBadge(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(CountBadgeDiameter)
            .clip(CircleShape)
            .background(Color(0xFFE53935)),
        contentAlignment = Alignment.Center,
    ) {
        if (label.isNotEmpty()) {
            Text(
                text = label,
                color = Color.White,
                fontSize = 9.sp,
                maxLines = 1,
                style = TextStyle(lineHeight = 9.sp),
            )
        }
    }
}

private val CountBadgeDiameter = 16.dp

/** 收起圆角标的文案：1–9 显数字，>9 只显一个圆点；固定项用图钉。 */
internal fun badgeLabel(badge: BadgeState): String {
    if (badge.showPinOnly) return "📌"
    val count = badge.unpinnedCount + badge.pinnedCount
    return if (count in 1..9) count.toString() else ""
}

/** 管理菜单项图标。 */
internal fun manageActionIcon(action: CapsuleMenuAction): LunoIcon = when (action) {
    CapsuleMenuAction.CLEAR_QUEUE -> LunoIcons.ClearAll
    CapsuleMenuAction.IGNORE_CURRENT -> LunoIcons.Block
    CapsuleMenuAction.BLOCK_APP -> LunoIcons.NotificationsOff
    CapsuleMenuAction.APP_NOTIFICATION_SETTINGS -> LunoIcons.NotificationsActive
    CapsuleMenuAction.OPEN_SETTINGS -> LunoIcons.Settings
}

/** 管理菜单项文案（取资源，故走 Compose 资源读取）。 */
@Composable
internal fun manageActionLabel(action: CapsuleMenuAction): String = stringResource(
    when (action) {
        CapsuleMenuAction.CLEAR_QUEUE -> R.string.float_ball_gesture_clear_queue
        CapsuleMenuAction.IGNORE_CURRENT -> R.string.capsule_menu_ignore_current
        CapsuleMenuAction.BLOCK_APP -> R.string.capsule_menu_block_app
        CapsuleMenuAction.APP_NOTIFICATION_SETTINGS -> R.string.capsule_menu_app_notification_settings
        CapsuleMenuAction.OPEN_SETTINGS -> R.string.capsule_menu_open_settings
    },
)

/** 结果行动作图标。 */
internal fun actionIcon(action: ResultAction): LunoIcon = when (action) {
    ResultAction.OPEN -> LunoIcons.OpenInNew
    ResultAction.COPY -> LunoIcons.ContentCopy
    ResultAction.SHARE -> LunoIcons.Share
    ResultAction.RECORD -> LunoIcons.Payments
    ResultAction.IGNORE -> LunoIcons.Block
    ResultAction.CLOSE -> LunoIcons.Close
}

/** 结果行动作的无障碍描述（取资源）。 */
@Composable
internal fun actionDescription(action: ResultAction): String = when (action) {
    ResultAction.OPEN -> stringResource(R.string.result_open)
    ResultAction.COPY -> stringResource(R.string.result_copy)
    ResultAction.SHARE -> stringResource(R.string.result_share)
    ResultAction.RECORD -> stringResource(R.string.result_record)
    ResultAction.IGNORE -> stringResource(R.string.result_ignore)
    ResultAction.CLOSE -> stringResource(R.string.result_close)
}

/**
 * 结果行单行主文案：只留最重要的一条信息，不再拆「标题 + 正文」两行。
 *
 * - 打开应用 / 链接：多条链接只报条数；已解析目标应用显示应用名；否则规则名。
 * - 记账：账户 / 规则名 + 金额（`¥` 前缀）。
 * - 动作：规则名（用户给动作起的名）。
 * - 其余（复制 / 分享）：捕获到的内容本身。
 */
@Composable
internal fun resultPrimaryLine(item: ResultItem): String = when (item.action) {
    ResultPrimaryAction.OPEN -> openPrimaryLine(item)

    ResultPrimaryAction.RECORD -> recordPrimaryLine(item)

    ResultPrimaryAction.RUN_ACTION -> item.title.ifBlank { stringResource(R.string.result_generic) }

    ResultPrimaryAction.COPY, ResultPrimaryAction.SHARE ->
        item.text.ifBlank { item.title.ifBlank { stringResource(R.string.result_generic) } }
}

@Composable
private fun openPrimaryLine(item: ResultItem): String {
    if (item.urls.size > 1) {
        return pluralStringResource(R.plurals.result_link_count, item.urls.size, item.urls.size)
    }
    // 目标应用异步解析：解析到之前先按规则名占位，applyTarget 回来自动换成应用名。
    return item.targetLabel?.takeIf { item.urls.isNotEmpty() && it.isNotBlank() }
        ?: item.title.ifBlank { stringResource(R.string.result_generic) }
}

@Composable
private fun recordPrimaryLine(item: ResultItem): String {
    val spec = (item.recognized?.output as? RecognitionOutput.Ledger)?.spec
    val amount = if (spec != null && !spec.amountFromCapture) {
        formatFixedAmount(spec.fixedAmountMinor)
    } else {
        item.text.trim()
    }
    val label = item.title.ifBlank { stringResource(R.string.result_generic) }
    return if (amount.isEmpty()) label else "$label ¥$amount"
}

/** 固定金额档（minor = 分）转展示文本：整元不带小数，否则两位小数。 */
private fun formatFixedAmount(minor: Long): String {
    val whole = minor / 100
    val cents = (minor % 100).toInt()
    return if (cents == 0) whole.toString() else String.format(java.util.Locale.US, "%d.%02d", whole, cents)
}

@Composable
internal fun resultActionLabel(item: ResultItem): String = when (item.action) {
    ResultPrimaryAction.COPY -> stringResource(R.string.result_copy)

    ResultPrimaryAction.SHARE -> stringResource(R.string.result_share)

    // 主行已经显示应用名，按钮只留动作本身，避免「应用名 + 打开 应用名」重复。
    ResultPrimaryAction.OPEN -> stringResource(R.string.result_open)

    ResultPrimaryAction.RECORD -> stringResource(R.string.result_record)

    // 动作输出：按规则名当按钮标题（用户配的动作自己起过名字）。
    ResultPrimaryAction.RUN_ACTION ->
        item.title
            .ifBlank { stringResource(R.string.result_generic) }
}

/** 管理菜单行：把动作均分成一行图标按钮。 */
@Composable
internal fun ManageMenuRow(
    actions: List<CapsuleMenuAction>,
    contentColor: Color,
    iconSize: Dp,
) {
    Row(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (action in actions) {
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = manageActionIcon(action).vector,
                    contentDescription = manageActionLabel(action),
                    tint = contentColor,
                    modifier = Modifier.size((iconSize.value * 0.8f).dp),
                )
            }
        }
    }
}

/** 通知行菜单：打开 + 系统动作 + 忽略，均分成一行图标按钮。 */
@Composable
internal fun NotificationMenuRow(
    item: NotificationItem,
    contentColor: Color,
    iconSize: Dp,
) {
    val entries = buildNotificationMenuEntries(
        item = item,
        openLabel = stringResource(R.string.notification_menu_open),
        replyLabel = stringResource(R.string.notification_menu_reply),
        actionLabel = stringResource(R.string.notification_menu_action),
        ignoreLabel = stringResource(R.string.result_ignore),
    )
    Row(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (entry in entries) {
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = entry.icon.vector,
                    contentDescription = entry.label,
                    tint = contentColor,
                    modifier = Modifier.size((iconSize.value * 0.8f).dp),
                )
            }
        }
    }
}

/** 结果行菜单：识别器给出的动作，均分成一行图标按钮。 */
@Composable
internal fun ResultMenuRow(
    item: ResultItem,
    contentColor: Color,
    iconSize: Dp,
) {
    Row(
        modifier = Modifier.fillMaxWidth().fillMaxHeight(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (action in resultMenuActions(item)) {
            Box(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = actionIcon(action).vector,
                    contentDescription = actionDescription(action),
                    tint = if (action == ResultAction.IGNORE) contentColor.copy(alpha = 0.7f) else contentColor,
                    modifier = Modifier.size((iconSize.value * 0.8f).dp),
                )
            }
        }
    }
}

/** 结果行图标：优先目标应用图标，否则按捕获 / 链接 / 复制给默认图标。 */
@Composable
internal fun ResultIcon(
    context: Context,
    item: ResultItem,
    contentColor: Color,
    size: Dp,
) {
    val target = item.targetPackage
    if (target != null) {
        AppIcon(context = context, packageName = target, tint = contentColor, size = size)
    } else {
        Icon(
            imageVector = when {
                item.fromCapture -> LunoIcons.Lock.vector
                item.urls.isNotEmpty() -> LunoIcons.Link.vector
                else -> LunoIcons.ContentCopy.vector
            },
            contentDescription = null,
            tint = contentColor.copy(alpha = 0.9f),
            modifier = Modifier.size(size),
        )
    }
}

/** 应用图标：异步加载，失败回落铃铛。 */
@Composable
internal fun AppIcon(
    context: Context,
    packageName: String,
    tint: Color,
    size: Dp,
) {
    // 按实际显示尺寸取位图：行高 48–72dp 时图标 16–24dp，固定 22dp 会被缩放。
    val sizePx = DensityProvider.dp2px(size.value)
    val icon by produceState<ImageBitmap?>(initialValue = null, packageName, sizePx) {
        val cached = SearchIconCache.get(packageName, sizePx)
        if (cached != null) {
            value = cached
        } else {
            value = withContext(Dispatchers.IO) {
                runCatching {
                    SearchIconCache.ensureAll(
                        context,
                        listOf(SearchIconCache.Key(packageName)),
                        sizePx,
                    )
                    SearchIconCache.get(packageName, sizePx)
                }.getOrNull()
            }
        }
    }
    val loaded = icon
    if (loaded != null) {
        Image(
            bitmap = loaded,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size),
        )
    } else {
        Icon(
            imageVector = LunoIcons.Notifications.vector,
            contentDescription = null,
            tint = tint.copy(alpha = 0.85f),
            modifier = Modifier.size(size),
        )
    }
}
