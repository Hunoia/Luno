package hunoia.luno.home.shortcut

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.core.graphics.createBitmap
import hunoia.luno.ui.component.IconRasterizer

/**
 * 长按快捷方式 / pin 入口的图标位图：透明底 + 单色标记。
 *
 * 快捷方式图标由桌面自己给底板（多数桌面会垫白 / 浅色圆角块），这里只画标记本身，
 * 不再自绘圆底；标记颜色跟随系统深浅色（浅色深标 / 深色白标），保证在桌面默认底板上可见。
 */
internal object ShortcutIconPainter {

    private const val SIZE_PX = 192

    private const val LIGHT_GLYPH = 0xFF1B1B1F.toInt()
    private const val DARK_GLYPH = 0xFFFFFFFF.toInt()

    /** 画透明底 + 标记；[image] 取不到位图时返回 null（调用方自行回退）。 */
    fun draw(
        context: Context,
        image: ImageVector,
    ): Bitmap? {
        val night =
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        val glyph =
            IconRasterizer.vector(
                image,
                sizePx = SIZE_PX,
                color = if (night) DARK_GLYPH else LIGHT_GLYPH,
            ) ?: return null
        val bitmap = createBitmap(SIZE_PX, SIZE_PX)
        Canvas(bitmap).drawBitmap(glyph, 0f, 0f, null)
        return bitmap
    }
}
