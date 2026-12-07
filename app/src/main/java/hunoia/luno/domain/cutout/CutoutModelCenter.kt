package hunoia.luno.domain.cutout

import android.content.Context
import hunoia.luno.capability.cutout.CutoutEngineProvider
import hunoia.luno.capability.cutout.CutoutModelStore
import hunoia.luno.core.common.ModelDownloader
import hunoia.luno.facade.CutoutModelFacade
import hunoia.luno.facade.CutoutModelUiState
import hunoia.luno.facade.ModelDownloadState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

/**
 * 主体分割（一键抠图）模型展示 / 下载实现（主进程）。
 *
 * 模型**按需下载**到应用私有目录（见 [CutoutModelStore]），不再随 APK 打包。
 * 下载 / 删除后丢弃旧引擎单例，下次取用重新加载。
 */
object CutoutModelCenter : CutoutModelFacade {
    @Volatile
    private var appContext: Context? = null

    private val _state = MutableStateFlow(CutoutModelUiState())
    override val state: StateFlow<CutoutModelUiState> = _state.asStateFlow()

    fun init(context: Context) {
        appContext = context.applicationContext
        refresh()
    }

    private fun refresh() {
        val ctx = appContext ?: return
        val present = CutoutModelStore.isPresent(ctx)
        _state.value =
            CutoutModelUiState(
                state = if (present) ModelDownloadState.Ready else ModelDownloadState.NotDownloaded,
                sizeBytes = CutoutModelStore.sizeBytes(ctx),
            )
    }

    override suspend fun download() {
        val ctx = appContext ?: return
        _state.value = _state.value.copy(state = ModelDownloadState.Downloading(0f))
        val ok =
            ModelDownloader.ensure(CutoutModelStore.dir(ctx), listOf(CutoutModelStore.SPEC)) { progress ->
                _state.value = _state.value.copy(state = ModelDownloadState.Downloading(progress))
            }
        if (ok) {
            CutoutEngineProvider.invalidate()
            refresh()
        } else {
            _state.value = _state.value.copy(state = ModelDownloadState.Failed("下载失败"))
        }
    }

    override suspend fun delete() {
        val ctx = appContext ?: return
        withContext(Dispatchers.IO) {
            runCatching { CutoutModelStore.dir(ctx).deleteRecursively() }
        }
        CutoutEngineProvider.invalidate()
        refresh()
    }
}
