package hunoia.luno.domain.clipboard

import android.content.Context
import android.net.Uri
import hunoia.luno.clipboard.ClipboardCenter
import hunoia.luno.config.ConfigProvider
import hunoia.luno.config.model.recognition.RecognitionSource
import hunoia.luno.core.domain.ActionResult
import hunoia.luno.domain.ocr.ClipboardOcrLauncher
import hunoia.luno.facade.ClipboardFacade
import hunoia.luno.facade.ClipboardRecognitionSuggestion
import hunoia.luno.quickaccess.QuickSearchActivity
import hunoia.luno.runtime.recognition.RecognitionHosts
import hunoia.luno.runtime.recognition.RecognitionInput
import hunoia.luno.runtime.recognition.Recognizer

/** `ClipboardFacade` 的默认实现：只做委托，规则全在 `ClipboardCenter` / OCR / 识别器里。 */
object ClipboardUseCases : ClipboardFacade {
    override suspend fun copyText(
        text: String,
        label: String,
    ): Boolean = ClipboardCenter.copyText(text, label = label)

    override suspend fun ocrImage(
        context: Context,
        uri: Uri,
        mimeType: String,
    ): Boolean = ClipboardOcrLauncher.launchImage(context, uri, mimeType) is ActionResult.Success

    override fun segmentText(context: Context, text: String): Boolean = ClipboardOcrLauncher.launchSegmentText(context, text)

    override fun searchText(context: Context, text: String): Boolean = QuickSearchActivity.start(context, text)

    override suspend fun recognitionSuggestions(text: String): List<ClipboardRecognitionSuggestion> {
        if (text.isBlank()) return emptyList()
        val settings = ConfigProvider.getActionSettings().recognition
        return Recognizer.match(
            settings,
            RecognitionInput(RecognitionSource.Clipboard, text),
        ).map { item ->
            ClipboardRecognitionSuggestion(
                ruleId = item.ruleId,
                label = item.ruleName.ifBlank { item.value },
                value = item.value,
            )
        }
    }

    override suspend fun executeRecognitionSuggestion(
        context: Context,
        text: String,
        ruleId: String,
    ): Boolean {
        val settings = ConfigProvider.getActionSettings().recognition
        val item = Recognizer.match(
            settings,
            RecognitionInput(RecognitionSource.Clipboard, text),
        ).firstOrNull { it.ruleId == ruleId } ?: return false
        return RecognitionHosts.executor.execute(
            item = item,
            settings = settings,
            label = "clipboard",
            idempotencyKey = "clipboard-tool:$ruleId:${text.hashCode()}",
        )
    }
}
