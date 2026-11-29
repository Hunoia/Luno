package hunoia.luno.floatball.settings.alert

import android.graphics.Bitmap
import android.os.Environment
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import hunoia.luno.bridge.system.PaletteExtractor
import hunoia.luno.bridge.ui.showToast
import hunoia.luno.config.model.AlertLimits
import hunoia.luno.config.model.AlertPalette
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.floatball.R
import hunoia.luno.ui.component.PressIconButton
import hunoia.luno.ui.component.page.LunoPage
import hunoia.luno.ui.theme.CanvasStrokeWidth
import hunoia.luno.ui.theme.CardInnerSpacing
import hunoia.luno.ui.theme.LargeShape
import hunoia.luno.ui.theme.PageGutter
import hunoia.luno.ui.theme.PalettePhotoSwatchSize
import hunoia.luno.ui.theme.trackSurfaceColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.math.min
import hunoia.luno.design.R as DesignR

/**
 * 从照片创建调色板：自动提取 10 色 → 点图替换选中色 / 重新提取 / 数量步进器裁色 → 保存。
 *
 * 相册走 PickVisualMedia（免权限）；壁纸直读需「所有文件访问」，未授权时入口置灰。
 * 量化与解码在 [PaletteExtractor]（IO 线程），点图取色用同一张预览位图。
 */
@Composable
fun AlertPalettePhotoScreen(
    onBack: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val editor = rememberAlertEditor()
    var uri by remember { mutableStateOf<android.net.Uri?>(null) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var extracted by remember { mutableStateOf<List<Int>>(emptyList()) }
    var count by remember { mutableIntStateOf(0) }
    var selected by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var container by remember { mutableStateOf(IntSize.Zero) }
    val failedHint = stringResource(R.string.float_ball_capsule_alert_palette_extract_failed)
    val photoPaletteName = stringResource(R.string.float_ball_capsule_alert_palette_photo_name)
    val wallpaperHint = stringResource(DesignR.string.color_picker_extract_wallpaper_hint)

    val wallpaperAllowed = remember { Environment.isExternalStorageManager() }

    DisposableEffect(bitmap) {
        val preview = bitmap
        onDispose {
            if (preview != null && !preview.isRecycled) preview.recycle()
        }
    }

    fun applyExtraction(sourceUri: android.net.Uri?) {
        if (sourceUri == null || busy) return
        uri = sourceUri
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val preview = PaletteExtractor.decodePreview(context, sourceUri)
                // 复用预览位图做量化，避免同一张图解码两次。
                preview to (preview?.let(PaletteExtractor::extractFromBitmap)).orEmpty()
            }
            bitmap = result.first
            extracted = result.second
            count = extracted.size.coerceAtMost(AlertLimits.MaxPaletteColors)
            selected = 0
            busy = false
            if (extracted.isEmpty()) showToast(failedHint)
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia(),
    ) { picked -> applyExtraction(picked) }

    fun extractWallpaper() {
        if (!wallpaperAllowed || busy) return
        busy = true
        scope.launch {
            val colors = withContext(Dispatchers.IO) { PaletteExtractor.extractFromWallpaper(context) }
            bitmap = null
            uri = null
            extracted = colors
            count = colors.size.coerceAtMost(AlertLimits.MaxPaletteColors)
            selected = 0
            busy = false
            if (colors.isEmpty()) showToast(failedHint)
        }
    }

    fun replaceSelected(argb: Int) {
        if (extracted.isEmpty()) return
        val index = selected.coerceIn(0, extracted.lastIndex)
        extracted = extracted.toMutableList().also { it[index] = argb }
    }

    fun save() {
        if (extracted.isEmpty()) return
        val colors = extracted.take(count.coerceAtLeast(1))
        // 走组合期解析好的 stringResource：LocalContext 的 getString 不是 configuration-aware。
        val baseName = photoPaletteName
        val names = editor.library.palettes.map { it.name }.toSet()
        var name = baseName
        var suffix = 2
        while (name in names) {
            name = "$baseName ($suffix)"
            suffix++
        }
        val palette = AlertPalette(
            id = "custom_${UUID.randomUUID()}",
            name = name,
            colors = colors,
        )
        scope.launch {
            persistLibraryNow { it.copy(palettes = it.palettes + palette) }
            TuneConfig.syncActionSnapshot()
            editor.refresh()
            onSaved(palette.id)
        }
    }

    LunoPage(
        title = stringResource(R.string.float_ball_capsule_alert_palette_from_photo),
        onBack = onBack,
        actions = {
            if (extracted.isNotEmpty()) {
                PressIconButton(onClick = ::save) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = stringResource(
                            R.string.float_ball_capsule_alert_palette_photo_save,
                        ),
                    )
                }
                PressIconButton(onClick = { if (uri != null) applyExtraction(uri) else extractWallpaper() }) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = stringResource(
                            R.string.float_ball_capsule_alert_palette_photo_retry,
                        ),
                    )
                }
            }
        },
    ) {
        raw { env ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = env.topPadding, bottom = env.bottomPadding)
                    .padding(horizontal = PageGutter),
                verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(LargeShape)
                        .background(trackSurfaceColor())
                        .onSizeChanged { container = it },
                    contentAlignment = Alignment.Center,
                ) {
                    val shown = bitmap
                    if (shown != null) {
                        Image(
                            bitmap = shown.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(shown) {
                                    detectTapGestures { offset ->
                                        if (container.width <= 0 || container.height <= 0) {
                                            return@detectTapGestures
                                        }
                                        val scale = min(
                                            container.width.toFloat() / shown.width,
                                            container.height.toFloat() / shown.height,
                                        )
                                        val drawWidth = shown.width * scale
                                        val drawHeight = shown.height * scale
                                        val left = (container.width - drawWidth) / 2f
                                        val top = (container.height - drawHeight) / 2f
                                        val x = ((offset.x - left) / scale).toInt()
                                        val y = ((offset.y - top) / scale).toInt()
                                        PaletteExtractor.pixelAt(shown, x, y)?.let(::replaceSelected)
                                    }
                                },
                        )
                    } else if (extracted.isEmpty()) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                        ) {
                            Text(
                                text = stringResource(R.string.float_ball_capsule_alert_palette_photo_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing)) {
                                PressIconButton(
                                    onClick = {
                                        photoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                        )
                                    },
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Image,
                                        contentDescription = stringResource(
                                            R.string.float_ball_capsule_alert_palette_photo_album,
                                        ),
                                    )
                                }
                                PressIconButton(
                                    enabled = wallpaperAllowed && !busy,
                                    onClick = ::extractWallpaper,
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Wallpaper,
                                        contentDescription = stringResource(
                                            DesignR.string.color_picker_extract_wallpaper,
                                        ),
                                    )
                                }
                            }
                            if (!wallpaperAllowed) {
                                Text(
                                    text = wallpaperHint,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    } else {
                        // 壁纸取色没有可点的预览位图：告诉用户颜色已经提取，可在下方继续裁 / 换色。
                        Text(
                            text = stringResource(R.string.float_ball_capsule_alert_palette_photo_wallpaper),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (busy) {
                        Text(
                            text = stringResource(DesignR.string.color_picker_extract_busy),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (extracted.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.float_ball_capsule_alert_palette_color_count_value,
                                count,
                                AlertLimits.MaxPaletteColors,
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        PressIconButton(
                            enabled = count > 1,
                            onClick = {
                                count = (count - 1).coerceAtLeast(1)
                                if (selected >= count) selected = count - 1
                            },
                        ) {
                            Text("−", style = MaterialTheme.typography.titleLarge)
                        }
                        PressIconButton(
                            enabled = count < extracted.size.coerceAtMost(AlertLimits.MaxPaletteColors),
                            onClick = { count = (count + 1).coerceAtMost(extracted.size) },
                        ) {
                            Text("+", style = MaterialTheme.typography.titleLarge)
                        }
                        PressIconButton(
                            onClick = {
                                photoPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                        ) {
                            Icon(
                                imageVector = Icons.Default.Image,
                                contentDescription = stringResource(
                                    R.string.float_ball_capsule_alert_palette_photo_album,
                                ),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(CardInnerSpacing),
                    ) {
                        extracted.take(count).forEachIndexed { index, argb ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                PaletteSwatch(
                                    color = androidx.compose.ui.graphics.Color(argb),
                                    locked = false,
                                    onClick = { selected = index },
                                    modifier = Modifier
                                        .size(PalettePhotoSwatchSize)
                                        .then(
                                            if (index == selected) {
                                                Modifier.border(
                                                    width = CanvasStrokeWidth,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    shape = LargeShape,
                                                )
                                            } else {
                                                Modifier
                                            },
                                        ),
                                )
                                Text(
                                    text = "#%06X".format(argb and 0xFFFFFF),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(R.string.float_ball_capsule_alert_palette_photo_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
