package hunoia.luno.settings.notification

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.Dp
import hunoia.luno.actions.icon.IconPalette
import hunoia.luno.bridge.ui.loadNotificationIconBitmap
import hunoia.luno.ui.component.TextIconGlyph
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.RowIconSize

/**
 * 通知图标统一渲染：自定义 PNG → 图标库矢量 → 文字/表情图标 → Luno 默认图标。
 *
 * 预览、设置行共用，避免预览里用圆点占位、和实际通知图标不一致。
 */
@Composable
internal fun NotificationIconBadge(
    iconKey: String?,
    iconPath: String?,
    modifier: Modifier = Modifier,
    size: Dp = RowIconSize,
    tint: Color = LocalContentColor.current,
) {
    val bitmap = remember(iconPath) {
        runCatching { loadNotificationIconBitmap(iconPath) }.getOrNull()
    }
    when {
        bitmap != null -> Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            modifier = modifier.size(size),
        )

        !iconKey.isNullOrBlank() && IconPalette.byKey(iconKey) != null -> Icon(
            imageVector = IconPalette.byKey(iconKey)!!.vector,
            contentDescription = null,
            tint = tint,
            modifier = modifier.size(size),
        )

        !iconKey.isNullOrBlank() -> TextIconGlyph(
            text = iconKey,
            size = size,
            modifier = modifier,
            color = tint,
        )

        else -> Icon(
            imageVector = LunoIcons.Mark,
            contentDescription = null,
            tint = tint,
            modifier = modifier.size(size),
        )
    }
}
