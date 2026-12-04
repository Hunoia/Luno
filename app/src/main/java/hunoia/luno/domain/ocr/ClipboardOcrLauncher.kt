package hunoia.luno.domain.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import hunoia.luno.capability.ocr.OcrText
import hunoia.luno.config.model.recognition.OcrScript
import hunoia.luno.core.domain.ActionFailure
import hunoia.luno.core.domain.ActionResult
import hunoia.luno.ui.ocr.OcrResultActivity
import hunoia.luno.ui.ocr.OcrResultPayload
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 剪贴板分词 / OCR 的 `:app` 侧实现：`GestureCoordinator.executeSurfaces` 与
 * `SurfaceActionRuntime.surfaces` 共用，避免两处复制模型检查 / 解码 / loader 逻辑。
 *
 * 与识屏路径不同：这里不持有 `ScreenPickOverlay` 的 a11y 取词，只处理剪贴板内容。
 *
 * **进程边界**：结果页 `OcrResultActivity` 住在 `:service`，而剪贴板页在主进程。
 * 因此内容一律随 Intent 交给结果页（文本走 `EXTRA_TEXT`、图片走 `EXTRA_IMAGE_URI`，
 * 由结果页在自己的进程里解码），不能用 `OcrResultHandoff` —— 它是进程内单例，跨进程
 * `take()` 只会拿到 null，结果页会立刻 finish，看起来就是「点了没反应」。
 * [payloadFor] 只给同进程（`:service`）调用方与结果页自己用。
 */
object ClipboardOcrLauncher {
    /** 解码长边上限：够看清内容，又不把几十 MB 位图塞进结果页（与识屏裁剪同口径）。 */
    private const val MAX_DECODE_PX = 1600

    /**
     * 分词：把文本送进结果页分词视图。调用方已校验非空。
     * 返回是否成功弹起。
     */
    fun launchSegmentText(
        context: Context,
        text: String,
    ): Boolean = OcrResultActivity.startText(context, text)

    /**
     * 剪贴板 OCR：把图片 URI 交给结果页，由它在 `:service` 进程里解码 + 懒加载识别。
     *
     * 解码失败由结果页提示并自行结束（解码不再发生在调用方进程里，跨进程也能用）。
     */
    suspend fun launchImage(
        context: Context,
        uri: Uri,
        mimeType: String,
    ): ActionResult = if (OcrResultActivity.startImage(context, uri)) {
        ActionResult.Success()
    } else {
        ActionResult.Failed(ActionFailure.ExecutionFailed)
    }

    /**
     * 解码 + 组装结果页 payload（图片 + 懒加载 OCR）。
     * 解码失败返回 null；同进程调用方（识屏 / 结果页自己）使用。
     */
    suspend fun payloadFor(context: Context, uri: Uri): OcrResultPayload? {
        val bitmap = withContext(Dispatchers.IO) { decode(context, uri) } ?: return null
        val engine = OcrEngineHolder.get(context)
        val loader: suspend (Bitmap) -> String? = { input ->
            val source =
                withContext(Dispatchers.IO) {
                    runCatching {
                        if (input.isRecycled) null else input.copy(Bitmap.Config.ARGB_8888, false)
                    }.getOrNull()
                }
            if (source == null) {
                null
            } else {
                try {
                    val result = engine.recognize(source, listOf(OcrScript.Chinese))
                    OcrText.join(result.blocks).ifBlank { null }
                } catch (_: Throwable) {
                    null
                } finally {
                    if (!source.isRecycled) source.recycle()
                }
            }
        }
        return OcrResultPayload(
            image = bitmap,
            ocrLoader = loader,
            preferOcr = true,
            preferImage = true,
        )
    }

    /** 按长边上限解码剪贴板图片；失败返回 null（URI 失效 / 解码异常）。 */
    private fun decode(
        context: Context,
        uri: Uri,
    ): Bitmap? = runCatching {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, bounds)
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
        var sample = 1
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        while (longest / sample > MAX_DECODE_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
    }.getOrNull()
}
