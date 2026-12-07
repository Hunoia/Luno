package hunoia.luno.facade

import kotlinx.coroutines.flow.StateFlow

/** 模型下载运行态（OCR / 抠图共用）。 */
sealed interface ModelDownloadState {
    /** 尚未下载：需要用户触发下载。 */
    data object NotDownloaded : ModelDownloadState

    /** 正在下载，[progress] 为 0..1。 */
    data class Downloading(
        val progress: Float,
    ) : ModelDownloadState

    data object Ready : ModelDownloadState

    data class Failed(
        val message: String,
    ) : ModelDownloadState
}

/**
 * OCR 模型门面（UI 唯一入口）。
 *
 * PP-OCRv6 模型**按需下载**到应用私有目录（见 `:capability:ocr` 的 `OcrModelStore`），
 * 首次使用或用户选择档位时联网拉取、sha256 校验。UI 通过 `AppGraph.ocrModels` 取得。
 */
interface OcrModelFacade {
    val state: StateFlow<OcrModelUiState>

    /**
     * 确保 [strategy] 对应的模型齐备：缺失则联网下载，已有则跳过，并清理不在该策略里的
     * rec 档位（保证「已下载集合 == 策略」）。失败时 [state] 落到 [ModelDownloadState.Failed]。
     */
    suspend fun download(strategy: OcrRecStrategy)

    /** 删除所有已下载模型，释放占用（[state] 回到 [ModelDownloadState.NotDownloaded]）。 */
    suspend fun delete()
}

/** 主体分割（一键抠图）模型门面。 */
interface CutoutModelFacade {
    val state: StateFlow<CutoutModelUiState>

    /** 下载抠图模型；失败时 [state] 落到 [ModelDownloadState.Failed]。 */
    suspend fun download()

    /** 删除抠图模型。 */
    suspend fun delete()
}

/** rec 输入宽度档位策略（枚举值即需要下载的 rec 宽度集合）。 */
enum class OcrRecStrategy(val widths: Set<Int>) {
    SINGLE_320(setOf(320)),
    SINGLE_640(setOf(640)),
    SINGLE_960(setOf(960)),
    AUTO_320_640(setOf(320, 640)),
    ;

    companion object {
        /** 由已下载档位反推策略；无法对应时返回 null。 */
        fun fromWidths(widths: Set<Int>): OcrRecStrategy? = entries.firstOrNull { it.widths == widths }
    }
}

data class PpModelUiState(
    val state: ModelDownloadState = ModelDownloadState.NotDownloaded,
    val sizeBytes: Long? = null,
    /** 已下载的 rec 输入宽度档位。 */
    val recWidths: List<Int> = emptyList(),
    /** 由已下载档位反推的策略；无法对应时为 null。 */
    val strategy: OcrRecStrategy? = null,
)

data class OcrModelUiState(
    val gpuSupported: Boolean = true,
    val socModel: String = "",
    val pp: PpModelUiState = PpModelUiState(),
)

data class CutoutModelUiState(
    val state: ModelDownloadState = ModelDownloadState.NotDownloaded,
    val sizeBytes: Long? = null,
)
