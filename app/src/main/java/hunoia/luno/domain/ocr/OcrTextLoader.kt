package hunoia.luno.domain.ocr

import android.graphics.Bitmap
import hunoia.luno.capability.ocr.OcrEngine
import hunoia.luno.capability.ocr.OcrText
import hunoia.luno.config.model.recognition.OcrScript
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * OCR 结果页的懒加载识别 lambda：先复制一份 ARGB_8888 软件位图再识别，
 * 结果拼接成文本，结束时回收副本。剪贴板 OCR 与拍照 / 相册 OCR 共用。
 */
fun ocrTextLoader(
    engine: OcrEngine,
    scripts: List<OcrScript>,
): suspend (Bitmap) -> String? = { input ->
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
            val result = engine.recognize(source, scripts)
            OcrText.join(result.blocks).ifBlank { null }
        } catch (_: Throwable) {
            null
        } finally {
            if (!source.isRecycled) source.recycle()
        }
    }
}
