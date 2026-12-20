package hunoia.luno.capability.cutout

import android.content.Context
import hunoia.luno.core.common.ModelDownloader
import java.io.File

/**
 * 主体分割模型（U²-Net-lite / u2netp）的下载来源与本地路径（唯一事实源）。
 *
 * 模型**不随 APK 打包**，改为在「模型管理」页按需下载到 `filesDir/models/cutout/`。
 * 来源：huggingface.co/wasi-master/u2netp-tflite（Apache-2.0，onnx2tf 转换，未量化），
 * sha256 / 字节数与 `scripts/fetch-models.sh` 同源。
 */
object CutoutModelStore {
    const val MODEL = "u2netp_320.tflite"

    val SPEC: ModelDownloader.Spec = ModelDownloader.Spec(
        name = MODEL,
        urls = listOf(
            "https://hf-mirror.com/wasi-master/u2netp-tflite/resolve/main/u2netp.tflite",
            "https://huggingface.co/wasi-master/u2netp-tflite/resolve/main/u2netp.tflite",
        ),
        sha256 = "558136589a47e97f53944ac3f65ba56f4efb5f6bae8e92b573e7c463d20fdb58",
        bytes = 4_575_464L,
    )

    fun dir(context: Context): File = File(context.filesDir, "models/cutout")

    fun modelFile(context: Context): File = File(dir(context), MODEL)

    fun isPresent(context: Context): Boolean = modelFile(context).let { it.isFile && it.length() > 0L }

    fun sizeBytes(context: Context): Long? = modelFile(context).let { if (it.isFile && it.length() > 0L) it.length() else null }
}
