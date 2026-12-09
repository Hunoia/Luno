package hunoia.luno.floatball.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.FloatBallDefaults
import hunoia.luno.floatball.R
import hunoia.luno.ui.component.row.LunoGroupScope
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.theme.MarkColorSize
import hunoia.luno.ui.theme.toMarkColor

/**
 * 胶囊外观的颜色行：球色与胶囊背景色，两颗胶囊共用（同一语义组件只留一份）。
 *
 * 行为对齐主球取色：色板行点击开取色板（sheet 由宿主挂在 `LunoPage` 的 sheets 槽，
 * 这里只回调 [onBallClick] / [onBackgroundClick]）。副标题实时显示来源；色板显示
 * **当前生效色**（未设置时即 [defaultColor]，渲染端回落主题主色，与悬浮球解耦）。
 */
@Composable
internal fun LunoGroupScope.CapsuleColorRows(
    ballSpec: ColorSpec,
    backgroundSpec: ColorSpec,
    defaultColor: androidx.compose.ui.graphics.Color,
    onBallClick: () -> Unit,
    onBackgroundClick: () -> Unit,
) {
    row(
        title = stringResource(R.string.float_ball_capsule_ball_color),
        icon = LunoIcons.Palette,
        subtitle = stringResource(
            if (ballSpec.isUnset) {
                R.string.float_ball_capsule_color_default
            } else {
                R.string.float_ball_capsule_color_custom
            },
        ),
        leading = { ColorSwatch(color = ballSpec.effectiveColor(defaultColor)) },
        onClick = onBallClick,
    )
    row(
        title = stringResource(R.string.float_ball_capsule_background_color),
        icon = LunoIcons.Palette,
        subtitle = stringResource(
            if (backgroundSpec.isUnset) {
                R.string.float_ball_capsule_color_default
            } else {
                R.string.float_ball_capsule_color_custom
            },
        ),
        leading = { ColorSwatch(color = backgroundSpec.effectiveColor(defaultColor)) },
        onClick = onBackgroundClick,
    )
}

/** 行尾色板：圆形色块，默认态显示 [defaultColor]（主题主色），自定义态显示所选色。 */
@Composable
private fun ColorSwatch(color: androidx.compose.ui.graphics.Color) {
    Box(
        modifier = Modifier
            .size(MarkColorSize)
            .background(color = color, shape = CircleShape),
    )
}

/**
 * 胶囊底色不透明度行：两颗胶囊共用（同一语义组件只留一份）。
 *
 * 只调**底色**的 alpha（收起圆 / 行底色 / 形变面同源），文字与图标不跟着变淡。
 */
@Composable
internal fun LunoGroupScope.CapsuleOpacityRow(
    percent: Float,
    onPercentChange: (Float) -> Unit,
    onPercentChangeFinished: () -> Unit,
) {
    sliderRow(
        value = percent,
        onValueChange = onPercentChange,
        onValueChangeFinished = onPercentChangeFinished,
        text = stringResource(R.string.float_ball_capsule_opacity),
        valueDisplay = { "${it.toInt()}%" },
        valueRange = FloatBallDefaults.CapsuleOpacityPercentMin.toFloat()..FloatBallDefaults.CapsuleOpacityPercentMax.toFloat(),
    )
}

/**
 * 胶囊最大宽度行：两颗胶囊共用（同一语义组件只留一份）。
 *
 * 语义是**上限**不是固定宽：内容短就贴内容，超过上限才省略 / 滚动；上限仍受屏宽硬夹。
 */
@Composable
internal fun LunoGroupScope.CapsuleMaxWidthRow(
    widthDp: Float,
    onWidthChange: (Float) -> Unit,
    onWidthChangeFinished: () -> Unit,
) {
    sliderRow(
        value = widthDp,
        onValueChange = onWidthChange,
        onValueChangeFinished = onWidthChangeFinished,
        text = stringResource(R.string.float_ball_capsule_max_width),
        valueDisplay = { "${it.toInt()} dp" },
        valueRange = FloatBallDefaults.CapsuleMaxWidthDpMin.toFloat()..FloatBallDefaults.CapsuleMaxWidthDpMax.toFloat(),
    )
}

/** 当前生效色：未设置（默认主色）→ [defaultColor]，否则自定义 / 主题色。 */
@Composable
private fun ColorSpec.effectiveColor(defaultColor: androidx.compose.ui.graphics.Color) = if (isUnset) defaultColor else toMarkColor()
