package hunoia.luno.domain.ocr

import android.content.Context
import android.os.Build
import hunoia.luno.capability.ocr.OcrModelDownloader
import hunoia.luno.capability.ocr.OcrModelStore
import hunoia.luno.facade.ModelDownloadState
import hunoia.luno.facade.OcrModelFacade
import hunoia.luno.facade.OcrModelUiState
import hunoia.luno.facade.OcrRecStrategy
import hunoia.luno.facade.PpModelUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * OCR 模型展示 / 下载实现（主进程）。
 *
 * 模型**按需下载**到应用私有目录（见 [OcrModelStore]），不再随 APK 打包。
 * [init] 只探测本地是否就绪并填充展示态；[download] 触发下载并推进状态。
 */
object OcrModelCenter : OcrModelFacade {
    @Volatile
    private var appContext: Context? = null

    private val _state = MutableStateFlow(OcrModelUiState())
    override val state: StateFlow<OcrModelUiState> = _state.asStateFlow()

    /** 应用启动时调用一次：探测本地模型是否就绪，填充展示态。 */
    fun init(context: Context) {
        appContext = context.applicationContext
        refresh()
    }

    private fun refresh() {
        val ctx = appContext ?: return
        val widths = OcrModelStore.downloadedRecWidths(ctx)
        val ready = OcrModelStore.isReady(ctx)
        _state.value =
            OcrModelUiState(
                gpuSupported = true,
                socModel = socModelName(),
                pp =
                PpModelUiState(
                    state = if (ready) ModelDownloadState.Ready else ModelDownloadState.NotDownloaded,
                    sizeBytes = if (ready) OcrModelStore.downloadedBytes(ctx) else null,
                    recWidths = widths,
                    strategy = OcrRecStrategy.fromWidths(widths.toSet()),
                ),
            )
    }

    override suspend fun download(strategy: OcrRecStrategy) {
        val ctx = appContext ?: return
        _state.value = _state.value.copy(pp = _state.value.pp.copy(state = ModelDownloadState.Downloading(0f)))
        val ok =
            OcrModelDownloader.ensure(ctx, strategy.widths) { progress ->
                val cur = _state.value
                _state.value = cur.copy(pp = cur.pp.copy(state = ModelDownloadState.Downloading(progress)))
            }
        if (ok) {
            refresh()
        } else {
            val cur = _state.value
            _state.value = cur.copy(pp = cur.pp.copy(state = ModelDownloadState.Failed("下载失败")))
        }
    }

    override suspend fun delete() {
        val ctx = appContext ?: return
        withContext(Dispatchers.IO) {
            runCatching { OcrModelStore.dir(ctx).deleteRecursively() }
        }
        refresh()
    }

    private fun socModelName(): String = Build.SOC_MODEL.ifBlank { Build.BOARD.orEmpty() }
}
