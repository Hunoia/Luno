package hunoia.luno.facade

import android.content.Context
import android.net.Uri

/** 识别规则对一段文本的命中摘要（facade 层 DTO，不暴露 `:core:runtime` 类型）。 */
data class ClipboardRecognitionSuggestion(
    val ruleId: String,
    val label: String,
    val value: String,
)

/**
 * 剪贴板页面需要的 `:app` 侧能力（UI 只认这份契约）。
 *
 * 页面本身在 `:feature:clipboard`，读写历史走 `ClipboardCenter`；必须留在组装根的是：
 * 平台剪贴板写入的敏感标记口径、OCR / 分词结果页、快速搜索入口，以及识别器
 * （architecture：UI 不得直接引用 `:core:runtime` 的 Recognizer / RecognitionExecutor）。
 */
interface ClipboardFacade {
    /** 写文本到系统剪贴板；返回是否写入成功。 */
    suspend fun copyText(
        text: String,
        label: String,
    ): Boolean

    /**
     * 对图片条目拉起 OCR 结果页（引擎在 `:app` 侧懒加载，结果页后台识别）。
     * 返回是否成功拉起；模型未就绪 / 解码失败返回 false，页面给轻提示。
     */
    suspend fun ocrImage(
        context: Context,
        uri: Uri,
        mimeType: String,
    ): Boolean

    /** 文本分词：把文本送进 OCR 结果页的分词视图；返回是否成功弹起。 */
    fun segmentText(context: Context, text: String): Boolean

    /** 文本送进快速搜索；返回是否成功发起。 */
    fun searchText(context: Context, text: String): Boolean

    /** 按 Clipboard 来源跑识别规则，返回命中摘要（页面只负责展示 / 选择）。 */
    suspend fun recognitionSuggestions(text: String): List<ClipboardRecognitionSuggestion>

    /** 执行某条识别规则命中（按 ruleId + 原文重新匹配，执行仍走唯一的 RecognitionExecutor）。 */
    suspend fun executeRecognitionSuggestion(
        context: Context,
        text: String,
        ruleId: String,
    ): Boolean
}
