package hunoia.luno.ui.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Luno 单色标记（与 launcher 前景同路径）。
 *
 * 识别提示的默认图标在通知里用 `ic_notification_luno` drawable；Compose 侧（图标选择器
 * 的「默认」项、行内预览）需要同一个形状，这里用同一份 pathData 建 `ImageVector`。
 */
object LunoIcons {

    val Mark: ImageVector by lazy {
        ImageVector
            .Builder(
                name = "LunoMark",
                defaultWidth = 24.dp,
                defaultHeight = 24.dp,
                viewportWidth = 108f,
                viewportHeight = 108f,
            )
            .apply {
                addGroup(
                    name = "mark",
                    scaleX = 2.4f,
                    scaleY = 2.4f,
                    translationX = 25.2f,
                    translationY = 25.2f,
                )
                addPath(
                    pathData = PathParser().parsePathString(PATH_DATA).toNodes(),
                    fill = SolidColor(Color.Black),
                )
                clearGroup()
            }
            .build()
    }

    private const val PATH_DATA = "M 4.59 6.89 c 0.7 -0.71, 1.4 -1.35, 1.71 -1.22 " +
        "c 0.5 0.2, 0 1.03, -0.3 1.52 c -0.25 0.42, -2.86 3.89, -2.86 6.31 " +
        "c 0 1.28, 0.48 2.34, 1.34 2.98 c 0.75 0.56, 1.74 0.73, 2.64 0.46 " +
        "c 1.07 -0.31, 1.95 -1.4, 3.06 -2.77 c 1.21 -1.49, 2.83 -3.44, 4.08 -3.44 " +
        "c 1.63 0, 1.65 1.01, 1.76 1.79 c -3.78 0.64, -5.38 3.67, -5.38 5.37 " +
        "c 0 1.7, 1.44 3.09, 3.21 3.09 c 1.63 0, 4.29 -1.33, 4.69 -6.1 " +
        "L 21 14.88 v -2.5 h -2.47 c -0.15 -1.65, -1.09 -4.2, -4.03 -4.2 " +
        "c -2.25 0, -4.18 1.91, -4.94 2.84 c -0.58 0.73, -2.06 2.48, -2.29 2.72 " +
        "c -0.25 0.3, -0.68 0.84, -1.11 0.84 c -0.45 0, -0.72 -0.83, -0.36 -1.92 " +
        "c 0.35 -1.09, 1.4 -2.86, 1.85 -3.52 c 0.78 -1.14, 1.3 -1.92, 1.3 -3.28 " +
        "C 8.95 3.69, 7.31 3, 6.44 3 C 5.12 3, 3.97 4, 3.72 4.25 " +
        "c -0.36 0.36, -0.66 0.66, -0.88 0.93 l 1.75 1.71 Z " +
        "M 13.88 18.55 c -0.31 0, -0.74 -0.26, -0.74 -0.72 c 0 -0.6, 0.73 -2.2, 2.87 -2.76 " +
        "c -0.3 2.69, -1.43 3.48, -2.13 3.48 Z"
}
