package hunoia.luno.runtime.floatball

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import hunoia.luno.core.domain.TextIcon
import hunoia.luno.runtime.floatball.inbox.BadgeState
import hunoia.luno.ui.component.TextIconGlyph
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.theme.CapsuleShape

/**
 * 收起态圆面：胶囊自己的「按钮」形态——底色圆 + 图标 + 未读数。
 *
 * 纯参数驱动（不读窗口状态），从 `BallCapsuleWindow` 拆出。
 *
 * **圆面不画描边**：层级只靠底色与底下应用区分（ui-guidelines §4.6：窗口 == 内容时不得加阴影）。
 *
 * **应用图标不垫底色**：通知胶囊收起态显示的是通知来源应用图标，图标本身已是完整图形
 * （自适应图标四角透明），再垫一层底色只会在裁切边缘漏出一圈背景色。单色图标 / 文字图标
 * 是「图形 + 空白」，必须垫底色才看得出形状。
 */
@Composable
internal fun CapsuleCollapsedCircle(
    sizeDp: Dp,
    icon: Any?,
    badge: BadgeState?,
    accent: Color,
    alpha: Float,
    sideRight: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.size(sizeDp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // 圆面的形与**内容**（图标 / 裁切）都用胶囊角色：1:1 时它是连续曲率的圆面，
                // 与形变面的 [CapsuleShape] 同一条曲线。混用 `CircleShape` 会让里面的
                // 正圆比外面方一点，收起态看着就是“壳是 squircle、心是圆”。
                .then(
                    if (icon is ImageBitmap) {
                        Modifier
                    } else {
                        Modifier.background(
                            Brush.radialGradient(
                                listOf(
                                    lerp(accent.copy(alpha = alpha), Color.White, 0.16f),
                                    accent.copy(alpha = alpha),
                                ),
                            ),
                            CapsuleShape,
                        )
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            when (icon) {
                is LunoIcon -> Image(
                    imageVector = icon.vector,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimary),
                    modifier = Modifier.size(sizeDp / 2),
                )

                is ImageBitmap -> Image(
                    bitmap = icon,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(CapsuleShape),
                )

                is TextIcon -> TextIconGlyph(
                    text = icon.text,
                    size = sizeDp / 2,
                    color = MaterialTheme.colorScheme.onPrimary,
                )

                else -> Unit
            }
        }
        if (badge != null && badge.visible) {
            // 圆形角标在**远离屏缘**那一侧的上角：右贴边 → 圆的左上，左贴边 → 右上。
            // 横向不越出窗口（收起态窗口 == 圆），所以贴在内侧弧上而不是往外挂。
            CountBadge(
                label = badgeLabel(badge),
                modifier = Modifier
                    .align(if (sideRight) Alignment.TopStart else Alignment.TopEnd)
                    .offset(x = if (sideRight) 2.dp else (-2).dp, y = 2.dp),
            )
        }
    }
}
