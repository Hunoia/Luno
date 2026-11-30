package hunoia.luno.ui.theme

import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor

/**
 * 输入指示令牌：光标（caret）与选区（手柄 + 选区底）的唯一口径。
 *
 * 全站文本框（`BasicTextField` / M3 `TextField` / `OutlinedTextField`）都用这里的一个值，
 * 不在站点各写 `SolidColor(...)`——散写就会各自漂移（此前十六进制色输入框漏设，
 * 暗色主题下光标是默认黑、几乎看不见）。
 *
 * 由 `app/src/test/java/hunoia/luno/arch/InputIndicatorGateTest` 守住：生产代码只允许这里
 * 出现光标 / 选区的颜色构造，其余站点只能引用 [lunoCursorBrush] 或经 `AppTheme` 下发的
 * 选区色（§1 第 9 条「门禁优先」）。
 *
 * **选区手柄隐藏态**：[lunoSelectionColors] 的 `hidden` 用于 sheet 弹起 / 收起的 reshape
 * 动画期间把**选区手柄 + 选区底**暂时藏掉。卡片在动画里逐帧缩放（transformOrigin 在底边），
 * 选区手柄按窗口坐标单独定位、每帧随图层变换重算 → 抖 / 闪。**光标不藏**：它画在输入框
 * 自己的 canvas 里，随图层平滑缩放，不会抖；保留光标可见，打字反馈不丢。
 */

/** 选区底色相对主色的不透明度：手柄实色 `primary`，选区底压一层淡 `primary`。 */
const val SelectionAlpha: Float = 0.25f

/** 文本框光标（caret）唯一画笔：主色实色，暗 / 亮主题都靠 `colorScheme.primary` 保证对比。 */
@Composable
fun lunoCursorBrush(): Brush = SolidColor(MaterialTheme.colorScheme.primary)

/**
 * 文本选区（手柄 + 选区底）唯一色：手柄 `primary`，选区底 `primary` × [SelectionAlpha]；
 * `hidden = true` 时全透明（sheet reshape 动画期间藏手柄，光标不受影响）。
 */
@Composable
fun lunoSelectionColors(hidden: Boolean = false): TextSelectionColors {
    if (hidden) {
        return TextSelectionColors(
            handleColor = Color.Transparent,
            backgroundColor = Color.Transparent,
        )
    }
    val primary = MaterialTheme.colorScheme.primary
    return TextSelectionColors(
        handleColor = primary,
        backgroundColor = primary.copy(alpha = SelectionAlpha),
    )
}
