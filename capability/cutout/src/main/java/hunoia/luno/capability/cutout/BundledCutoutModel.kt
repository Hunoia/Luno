package hunoia.luno.capability.cutout

import android.content.Context

/**
 * 随 APK 打包的主体分割模型（资产直载）。
 *
 * 模型文件放在 `:app` 的 `assets/cutout/`（由 `syncCutoutModels` 从 `docs/cutout` 同步，
 * 模型二进制不入 git）。缺失时引擎报告不可用，UI 隐藏「一键抠图」入口，不影响其它功能。
 */
object BundledCutoutModel {
    const val ASSET_DIR = "cutout"

    /** 默认模型文件名：U²-Net-lite（u2netp）fp32 TFLite，输入 320×320（NHWC），输出前景 alpha。
     *  来源：huggingface.co/wasi-master/u2netp-tflite（Apache-2.0，onnx2tf 转换，未量化）。 */
    const val MODEL = "u2netp_320.tflite"

    fun assetPath(): String = "$ASSET_DIR/$MODEL"

    @Volatile
    private var present: Boolean? = null

    fun isPresent(context: Context): Boolean = present ?: runCatching {
        context.assets.list(ASSET_DIR)?.any { it == MODEL } == true
    }.getOrDefault(false).also { present = it }
}
