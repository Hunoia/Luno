package hunoia.luno.capability.ocr

import android.content.Context
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.common.ModelDownloader
import java.io.File
import hunoia.luno.core.LunoLog as Log

/**
 * PP-OCRv6 模型按需下载：把 det + dict + 所选 rec 档位拉到 [OcrModelStore.dir]，
 * 逐个 sha256 校验后原子落盘（下载细节由 [ModelDownloader] 统一实现）。
 *
 * 目录里多余的 rec 档位会被删掉，保证「已下载集合 == 用户选择的档位策略」。
 */
object OcrModelDownloader {

    /**
     * 确保 [recWidths] 对应的模型齐备。返回 true = 结束时就绪。
     * 已有的同 sha 文件跳过；[onProgress] 传 0..1 的总进度。
     */
    suspend fun ensure(
        context: Context,
        recWidths: Set<Int>,
        onProgress: (Float) -> Unit = {},
    ): Boolean {
        val dir = OcrModelStore.dir(context)
        // 只保留目标档位，避免「切换策略后旧档位仍占空间 / 误判档位」。
        OcrModelStore.downloadedRecWidths(context)
            .filter { it !in recWidths }
            .forEach { runCatching { OcrModelStore.recFile(context, it).delete() } }

        val specs = OcrModelStore.specsFor(recWidths).map {
            ModelDownloader.Spec(it.name, it.urls, it.sha256, it.bytes)
        }
        val ok = ModelDownloader.ensure(dir, specs, onProgress)
        if (!ok) Log.w(LOG_TAG, "ocr model download failed")
        return ok && OcrModelStore.isReady(context)
    }

    /** 流式计算文件 sha256（转发到共享实现，供单测直接用）。 */
    internal fun sha256(file: File): String = ModelDownloader.sha256(file)
}
