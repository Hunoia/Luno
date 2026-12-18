package hunoia.luno.floatball.settings.alert

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.graphics.createBitmap
import hunoia.luno.bridge.system.ImageOutput
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.alert.AlertLimits
import hunoia.luno.config.model.alert.AlertPalette
import hunoia.luno.config.model.alert.GradientEasing
import hunoia.luno.config.model.alert.GradientGrainContrastDefault
import hunoia.luno.config.model.alert.GradientGrainContrastMax
import hunoia.luno.config.model.alert.GradientGrainSizeDefault
import hunoia.luno.config.model.alert.GradientMode
import hunoia.luno.config.model.alert.GradientShape
import hunoia.luno.config.model.alert.gradientStops
import hunoia.luno.config.model.appearance.PageBackgroundDefaultGradientAngle
import hunoia.luno.config.model.relativeLuminance
import hunoia.luno.ui.component.PressButton
import hunoia.luno.ui.component.row.LunoDropdownRow
import hunoia.luno.ui.component.sheet.LunoSheet
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.GrainNoise
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.SheetContentTopPadding
import hunoia.luno.ui.theme.SmallShape
import hunoia.luno.ui.theme.gradientEndpoints
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot
import kotlin.math.roundToInt
import hunoia.luno.floatball.R as FloatBallR

/** 导出尺寸：长边固定 1080，比例只改高。 */
enum class PaletteCardSize(val aspect: Float) {
    Square(1f),
    Portrait45(1.25f),
    Portrait916(16f / 9f),
}

/** 导出哪一页：整套（等高分横带）、渐变（按角度插值）或某个颜色（整屏单色）。 */
sealed interface PaletteCardPage {
    data object All : PaletteCardPage

    data object Gradient : PaletteCardPage

    data class Single(val index: Int) : PaletteCardPage
}

/**
 * 色卡图片（photoo 口径）：整张图由调色板自身构成——每种颜色一条等高分横带，
 * HEX 居中并按该带亮度自动黑 / 白；近白色带补细描边；名称压左上角小胶囊，右下角落字标。
 */
internal object AlertPaletteExport {

    private const val Width = 1080
    private const val Margin = 40f

    fun render(
        palette: AlertPalette,
        page: PaletteCardPage,
        size: PaletteCardSize,
        gradientAngleDeg: Int = PageBackgroundDefaultGradientAngle,
        gradientShape: GradientShape = GradientShape.Linear,
        gradientEasing: GradientEasing = GradientEasing.Linear,
        gradientDither: Boolean = false,
        gradientGrain: Int = 0,
        gradientGrainSize: Int = GradientGrainSizeDefault,
        gradientGrainContrast: Int = GradientGrainContrastDefault,
    ): Bitmap {
        val height = (Width * size.aspect).roundToInt()
        val bitmap = createBitmap(Width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val colors = palette.colors.take(AlertLimits.MaxPaletteColors).ifEmpty { listOf(FallbackColor) }
        when (page) {
            PaletteCardPage.All -> drawAll(canvas, colors, height)

            PaletteCardPage.Gradient -> drawGradient(
                canvas = canvas,
                colors = colors,
                angleDeg = gradientAngleDeg,
                shape = gradientShape,
                mode = palette.gradientMode,
                easing = gradientEasing,
                height = height,
            )

            is PaletteCardPage.Single -> drawSingle(
                canvas = canvas,
                argb = colors.getOrElse(page.index) { colors.first() },
                name = palette.name,
                width = Width,
                height = height,
            )
        }
        // 颗粒 / 防色带叠在画面内容之上、文字标识之下（保持文字清晰）。
        val ditherActive = gradientDither && page is PaletteCardPage.Gradient
        if (gradientGrain > 0 || ditherActive) {
            drawNoiseOverlay(
                canvas = canvas,
                width = Width.toFloat(),
                height = height.toFloat(),
                grain = gradientGrain,
                grainSize = gradientGrainSize,
                grainContrast = gradientGrainContrast,
                dither = ditherActive,
            )
        }
        if (page is PaletteCardPage.All || page is PaletteCardPage.Gradient) {
            drawNameBadge(canvas, palette.name, contrastFor(colors.first()))
        }
        drawWordmark(canvas, width = Width, height = height, argb = colors.last())
        return bitmap
    }

    /** 纹理叠加：与 Compose 侧共用同一份确定性颗粒瓦片 / Bayer 抖动瓦片。 */
    private fun drawNoiseOverlay(
        canvas: Canvas,
        width: Float,
        height: Float,
        grain: Int,
        grainSize: Int,
        grainContrast: Int,
        dither: Boolean,
    ) {
        val grainAlpha = GrainNoise.grainAlpha(grain)
        if (grainAlpha > 0f) {
            val contrast = GrainNoise.grainContrast(grainContrast)
            val filter = if (contrast >= GradientGrainContrastMax) {
                null
            } else {
                ColorMatrixColorFilter(ColorMatrix(GrainNoise.grainContrastMatrix(contrast)))
            }
            drawTile(
                canvas = canvas,
                width = width,
                height = height,
                tile = GrainNoise.grainBitmap(grainSize),
                alpha = grainAlpha,
                blendMode = android.graphics.BlendMode.OVERLAY,
                colorFilter = filter,
            )
        }
        if (dither) drawTile(canvas, width, height, GrainNoise.ditherBitmap, GrainNoise.DitherAlpha)
    }

    private fun drawTile(
        canvas: Canvas,
        width: Float,
        height: Float,
        tile: Bitmap,
        alpha: Float,
        blendMode: android.graphics.BlendMode? = null,
        colorFilter: android.graphics.ColorFilter? = null,
    ) {
        val shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.shader = shader
            this.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
            if (blendMode != null) this.blendMode = blendMode
            if (colorFilter != null) this.colorFilter = colorFilter
        }
        canvas.drawRect(0f, 0f, width, height, paint)
    }

    /** 渐变卡：与查看页 / 页面背景共用 [gradientEndpoints] 的角度定义与 [GradientShape]/[GradientMode]。 */
    private fun drawGradient(
        canvas: Canvas,
        colors: List<Int>,
        angleDeg: Int,
        shape: GradientShape,
        mode: GradientMode,
        easing: GradientEasing,
        height: Int,
    ) {
        if (colors.isEmpty()) return
        if (colors.size == 1) {
            canvas.drawColor(colors.first())
            return
        }
        val w = Width.toFloat()
        val h = height.toFloat()
        val cx = w / 2f
        val cy = h / 2f
        val argb = gradientStops(
            colors = colors,
            mode = mode,
            easing = easing,
            samples = 64,
            ring = shape == GradientShape.Sweep,
        ).toIntArray()
        val gradientShader = when (shape) {
            GradientShape.Linear -> {
                val (start, end) = gradientEndpoints(angleDeg, w, h)
                LinearGradient(start.x, start.y, end.x, end.y, argb, null, Shader.TileMode.CLAMP)
            }

            GradientShape.Mirror -> {
                val (start, end) = gradientEndpoints(angleDeg, w, h)
                // 半跨度 + MIRROR 平铺：颜色在卡内来回反射，与 Compose 侧同口径。
                val sX = cx + (start.x - cx) * 0.5f
                val sY = cy + (start.y - cy) * 0.5f
                val eX = cx + (end.x - cx) * 0.5f
                val eY = cy + (end.y - cy) * 0.5f
                LinearGradient(sX, sY, eX, eY, argb, null, Shader.TileMode.MIRROR)
            }

            GradientShape.Radial -> RadialGradient(cx, cy, hypot(w / 2f, h / 2f), argb, null, Shader.TileMode.CLAMP)

            GradientShape.Sweep -> SweepGradient(cx, cy, argb, null)
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = gradientShader
        }
        canvas.drawRect(0f, 0f, w, h, paint)
    }

    private fun drawAll(
        canvas: Canvas,
        colors: List<Int>,
        height: Int,
    ) {
        val band = height.toFloat() / colors.size
        val hexPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = (band * 0.26f).coerceIn(22f, 48f)
            isFakeBoldText = true
        }
        colors.forEachIndexed { index, argb ->
            val top = band * index
            val bottom = if (index == colors.lastIndex) height.toFloat() else top + band
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = argb
            }
            canvas.drawRect(0f, top, Width.toFloat(), bottom, fill)
            if (relativeLuminance(argb) >= 0.95) {
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 2f
                    color = 0x34000000
                }
                canvas.drawRect(0f, top, Width.toFloat(), bottom, border)
            }
            hexPaint.color = contrastFor(argb).toArgb()
            val text = "#%06X".format(argb and 0xFFFFFF)
            val baseline = (top + bottom) / 2f - (hexPaint.ascent() + hexPaint.descent()) / 2f
            canvas.drawText(text, Width / 2f, baseline, hexPaint)
        }
    }

    private fun drawSingle(
        canvas: Canvas,
        argb: Int,
        name: String,
        width: Int,
        height: Int,
    ) {
        canvas.drawColor(argb)
        val textColor = contrastFor(argb).toArgb()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = textColor
        }
        paint.textSize = 92f
        paint.isFakeBoldText = true
        val hex = "#%06X".format(argb and 0xFFFFFF)
        canvas.drawText(hex, Margin, height * 0.52f, paint)
        paint.textSize = 30f
        paint.isFakeBoldText = false
        val rgb = "RGB  ${(argb ushr 16) and 0xFF}, ${(argb ushr 8) and 0xFF}, ${argb and 0xFF}"
        canvas.drawText(rgb, Margin, height * 0.52f + 54f, paint)
        drawNameBadge(canvas, name, contrastFor(argb))
    }

    private fun drawNameBadge(canvas: Canvas, name: String, textColor: androidx.compose.ui.graphics.Color) {
        if (name.isBlank()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 34f
            isFakeBoldText = true
            color = textColor.toArgb()
        }
        val maxWidth = Width - Margin * 2 - 32f
        val shown = fitText(name, paint, maxWidth)
        val textWidth = paint.measureText(shown)
        val rect = RectF(
            Margin,
            Margin,
            Margin + textWidth + 32f,
            Margin + 66f,
        )
        val lightText = relativeLuminance(textColor.toArgb()) > 0.5
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (lightText) 0x66000000 else 0x66FFFFFF
        }
        canvas.drawRoundRect(rect, 18f, 18f, bg)
        canvas.drawText(shown, Margin + 16f, Margin + 45f, paint)
    }

    private fun drawWordmark(canvas: Canvas, width: Int, height: Int, argb: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 26f
            letterSpacing = 0.18f
            color = contrastFor(argb).copy(alpha = 0.86f).toArgb()
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("LUNO", width - Margin, height - Margin, paint)
    }

    private fun fitText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) end--
        return text.substring(0, end) + "…"
    }

    private fun contrastFor(argb: Int): androidx.compose.ui.graphics.Color = contentColorFor(argb)

    private const val FallbackColor = 0xFF9E9E9E.toInt()
}

/**
 * 导出尺寸 / 出口 sheet：色卡页、编辑页共用。保存到图库与分享都走 [ImageOutput]。
 */
@Composable
internal fun PaletteExportSheet(
    palette: AlertPalette,
    page: PaletteCardPage,
    onDismiss: () -> Unit,
    gradientAngleDeg: Int = PageBackgroundDefaultGradientAngle,
    gradientShape: GradientShape = GradientShape.Linear,
    gradientEasing: GradientEasing = GradientEasing.Linear,
    gradientDither: Boolean = false,
    gradientGrain: Int = 0,
    gradientGrainSize: Int = GradientGrainSizeDefault,
    gradientGrainContrast: Int = GradientGrainContrastDefault,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var size by remember { mutableStateOf(PaletteCardSize.Square) }
    val savedHint = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_export_saved)
    val failedHint = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_export_failed)
    val shareFailedHint = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_share_failed)

    fun export(share: Boolean) {
        scope.launch {
            val savedUri = withContext(Dispatchers.IO) {
                val bitmap = AlertPaletteExport.render(
                    palette = palette,
                    page = page,
                    size = size,
                    gradientAngleDeg = gradientAngleDeg,
                    gradientShape = gradientShape,
                    gradientEasing = gradientEasing,
                    gradientDither = gradientDither,
                    gradientGrain = gradientGrain,
                    gradientGrainSize = gradientGrainSize,
                    gradientGrainContrast = gradientGrainContrast,
                )
                try {
                    if (share) {
                        ImageOutput.savePngToCache(context, bitmap, "palette")
                    } else {
                        ImageOutput.savePngToGallery(context, bitmap, "palette")
                    }
                } finally {
                    bitmap.recycle()
                }
            }
            // startActivity 必须在主线程：渲染 / 写盘留在 IO，分享回到当前 scope。
            val ok = if (share) {
                savedUri != null && ImageOutput.share(context, savedUri, "palette", mime = "image/png")
            } else {
                savedUri != null
            }
            showToast(
                if (ok) {
                    savedHint
                } else if (share) {
                    shareFailedHint
                } else {
                    failedHint
                },
            )
            if (ok) onDismiss()
        }
    }

    LunoSheet(
        onDismissRequest = onDismiss,
        title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_export_title),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = SheetContentTopPadding, bottom = PageGutter),
            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
        ) {
            val sizeOptions = PaletteCardSize.entries.map { it.label() }
            LunoDropdownRow(
                title = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_export_size),
                options = sizeOptions,
                selectedIndex = PaletteCardSize.entries.indexOf(size),
                onSelect = { size = PaletteCardSize.entries[it] },
                shape = SmallShape,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            ) {
                PressButton(
                    onClick = { export(share = false) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(FloatBallR.string.float_ball_capsule_alert_palette_export_save))
                }
                PressButton(
                    onClick = { export(share = true) },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(FloatBallR.string.float_ball_capsule_alert_palette_export_share))
                }
            }
            Text(
                text = stringResource(FloatBallR.string.float_ball_capsule_alert_palette_export_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun PaletteCardSize.label(): String = when (this) {
    PaletteCardSize.Square -> "1:1"
    PaletteCardSize.Portrait45 -> "4:5"
    PaletteCardSize.Portrait916 -> "9:16"
}
