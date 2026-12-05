package hunoia.luno.capability.cutout

import android.content.Context
import android.graphics.Bitmap
import androidx.core.graphics.scale
import com.google.ai.edge.litert.Accelerator
import com.google.ai.edge.litert.CompiledModel
import com.google.ai.edge.litert.Environment
import com.google.ai.edge.litert.TensorBuffer
import hunoia.luno.core.LOG_TAG
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import kotlin.math.sqrt
import hunoia.luno.core.LunoLog as Log

/**
 * LiteRT 主体分割引擎（一键抠图）。
 *
 * 默认适配 U²-Net-lite（u2netp）fp32 TFLite（wasi-master/u2netp-tflite）：输入 320×320，
 * NHWC RGB；预处理 = 除以图像最亮值 → ImageNet 均值/方差归一化；输出前景显著度（sigmoid 0..1）。
 * 预处理 / 后处理都做了保守兜底：读不到输入尺寸用 [DEFAULT_SIZE]，输出尺寸按像素数推断；
 * 任何一步失败返回 null，不崩溃。换模型（尺寸 / 归一化 / 输出布局）只需改本文件常量。
 */
class LiteRtCutoutEngine private constructor(
    private val model: CompiledModel,
    private val environment: Environment?,
) : CutoutEngine {

    override val isAvailable: Boolean = true

    private val inputs: List<TensorBuffer> = model.createInputBuffers()
    private val outputs: List<TensorBuffer> = model.createOutputBuffers()

    val inputHeight: Int
    val inputWidth: Int

    init {
        val dims = runCatching {
            model.getInputTensorType(INPUT_NAME).layout?.dimensions
        }.getOrNull().orEmpty()
        // dims 可能是 NHWC [N,H,W,C] 或 NCHW [N,C,H,W]；按最后一维是否为 3 判断通道位置。
        val nhwc = dims.size >= 4 && dims.last() == 3
        val h = when {
            dims.size >= 4 && nhwc -> dims[dims.size - 3]
            dims.size >= 4 -> dims[dims.size - 2]
            else -> DEFAULT_SIZE
        }
        val w = when {
            dims.size >= 4 && nhwc -> dims[dims.size - 2]
            dims.size >= 4 -> dims[dims.size - 1]
            else -> DEFAULT_SIZE
        }
        inputHeight = h.takeIf { it in 32..2048 } ?: DEFAULT_SIZE
        inputWidth = w.takeIf { it in 32..2048 } ?: DEFAULT_SIZE
    }

    override suspend fun segment(bitmap: Bitmap): CutoutMask? = withContext(Dispatchers.Default) {
        runCatching { segmentInternal(bitmap) }
            .onFailure { Log.w(LOG_TAG, "cutout: segment failed: ${it.message}") }
            .getOrNull()
    }

    private fun segmentInternal(bitmap: Bitmap): CutoutMask? {
        if (bitmap.isRecycled || inputs.isEmpty() || outputs.isEmpty()) return null
        val w = inputWidth
        val h = inputHeight
        val scaled = if (bitmap.width == w && bitmap.height == h) {
            bitmap
        } else {
            bitmap.scale(w, h)
        }
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()

        val floats = FloatArray(w * h * 3)
        // u2netp 预处理：先除以图像最亮值，再 ImageNet 均值/方差归一化。
        var brightest = 0f
        for (i in 0 until w * h) {
            val c = pixels[i]
            val r = ((c ushr 16) and 0xFF) / 255f
            val g = ((c ushr 8) and 0xFF) / 255f
            val b = (c and 0xFF) / 255f
            floats[i * 3] = r
            floats[i * 3 + 1] = g
            floats[i * 3 + 2] = b
            brightest = maxOf(brightest, r, g, b)
        }
        val inv = if (brightest > 1e-6f) 1f / brightest else 1f
        for (i in 0 until w * h) {
            floats[i * 3] = (floats[i * 3] * inv - MEAN[0]) / STD[0]
            floats[i * 3 + 1] = (floats[i * 3 + 1] * inv - MEAN[1]) / STD[1]
            floats[i * 3 + 2] = (floats[i * 3 + 2] * inv - MEAN[2]) / STD[2]
        }
        inputs.firstOrNull()?.writeFloat(floats) ?: return null

        model.run(inputs, outputs)
        val out = outputs.firstOrNull()?.readFloat() ?: return null
        if (out.isEmpty()) return null

        // 输出多为 [1,H,W,1] / [H,W]。按像素数推断；多通道时取前 H*W（单通道显著度）近似。
        val outH: Int
        val outW: Int
        when {
            out.size == w * h -> {
                outH = h
                outW = w
            }

            out.size % (w * h) == 0 -> {
                outH = h
                outW = w
            }

            else -> {
                val side = sqrt(out.size.toFloat()).roundToInt().coerceAtLeast(1)
                outH = side
                outW = side
            }
        }
        val count = (outH * outW).coerceAtMost(out.size)
        val alpha = IntArray(outH * outW)
        for (i in 0 until count) {
            var v = out[i]
            // 输出若是 logits（超出 [0,1]）就先 sigmoid。
            if (v < 0f || v > 1f) v = 1f / (1f + kotlin.math.exp(-v))
            val a = (v.coerceIn(0f, 1f) * 255f).toInt()
            alpha[i] = a shl 24
        }
        val raw = Bitmap.createBitmap(alpha, outW, outH, Bitmap.Config.ARGB_8888)
        val mask = if (outW == bitmap.width && outH == bitmap.height) {
            raw
        } else {
            raw.scale(bitmap.width, bitmap.height).also { raw.recycle() }
        }
        return CutoutMask(mask)
    }

    @Volatile
    private var closed = false

    override fun close() {
        if (closed) return
        closed = true
        outputs.forEach { runCatching { it.close() } }
        inputs.forEach { runCatching { it.close() } }
        runCatching { model.close() }
        runCatching { environment?.close() }
    }

    companion object {
        /** 读不到输入尺寸时的回落值（显著主体模型常用 320）。 */
        const val DEFAULT_SIZE = 320

        /** 输入张量名（u2netp 为 input.1）；读不到尺寸时回落 [DEFAULT_SIZE]。 */
        private const val INPUT_NAME = "input.1"

        /** ImageNet 均值/方差归一化（U²-Net / u2netp 官方用法）。 */
        private val MEAN = floatArrayOf(0.485f, 0.456f, 0.406f)
        private val STD = floatArrayOf(0.229f, 0.224f, 0.225f)

        fun createOrNull(context: Context): LiteRtCutoutEngine? = runCatching {
            var environment: Environment? = null
            try {
                environment = Environment.create(context.applicationContext)
                val options = CompiledModel.Options(setOf(Accelerator.GPU, Accelerator.CPU))
                val model = CompiledModel.create(
                    context.assets,
                    BundledCutoutModel.assetPath(),
                    options,
                    environment,
                )
                LiteRtCutoutEngine(model, environment)
            } catch (failure: Throwable) {
                runCatching { environment?.close() }
                throw failure
            }
        }.onFailure { Log.w(LOG_TAG, "cutout: model load failed: ${it.message}") }
            .getOrNull()
    }
}
