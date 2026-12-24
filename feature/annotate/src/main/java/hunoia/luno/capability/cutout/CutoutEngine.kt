package hunoia.luno.capability.cutout

import android.content.Context
import android.graphics.Bitmap

/**
 * 主体分割结果。[alpha] 是前景主体的 alpha 掩码（opaque = 主体），尺寸与输入一致。
 *
 * 调用方若要「去背景」，用 [backgroundMask] 得到反相掩码（opaque = 背景，用于擦除）。
 */
data class CutoutMask(val alpha: Bitmap) {
    /** 反相：opaque = 背景（去背景擦除用）。 */
    fun backgroundMask(): Bitmap {
        val w = alpha.width
        val h = alpha.height
        val src = IntArray(w * h)
        alpha.getPixels(src, 0, w, 0, 0, w, h)
        val out = IntArray(w * h)
        for (i in src.indices) {
            val a = (src[i] ushr 24) and 0xFF
            out[i] = ((255 - a) shl 24) // 背景区域不透明、主体透明
        }
        return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888)
    }
}

/**
 * 主体分割能力（一键抠图）。实现内部切后台线程，调用方不得在主线程阻塞等待。
 *
 * 契约只暴露纯数据（[CutoutMask]），不泄漏 LiteRT 类型；换后端时调用方不改。
 */
interface CutoutEngine : AutoCloseable {
    /** 模型是否可用（模型已下载且加载成功）。false 时 [segment] 恒返回 null，UI 应隐藏入口。 */
    val isAvailable: Boolean

    /** 分割 [bitmap] 的主体，返回前景 alpha 掩码；失败返回 null。 */
    suspend fun segment(bitmap: Bitmap): CutoutMask?

    /** 释放模型 / native 资源；默认无操作。 */
    override fun close() = Unit
}

/** 模型缺失 / 加载失败时的占位实现。 */
object UnavailableCutoutEngine : CutoutEngine {
    override val isAvailable: Boolean = false

    override suspend fun segment(bitmap: Bitmap): CutoutMask? = null
}

/**
 * 惰性单例 provider：feature 侧（图片编辑页）通过它取引擎，避免依赖 `:app`。
 * 模型缺失时返回 [UnavailableCutoutEngine]，调用方据此隐藏「一键抠图」入口。
 */
object CutoutEngineProvider {
    @Volatile
    private var instance: CutoutEngine? = null

    /** 轻量可用性判断（只探测本地模型文件，不加载模型），供 UI 决定是否显示入口。 */
    fun isAvailable(context: Context): Boolean = CutoutModelStore.isPresent(context)

    fun get(context: Context): CutoutEngine = instance ?: synchronized(this) {
        instance ?: create(context.applicationContext).also { instance = it }
    }

    /** 模型下载完成后调用：丢弃旧单例并释放其 native 资源，下次 [get] 重新加载。 */
    fun invalidate() {
        synchronized(this) {
            instance?.let { old -> runCatching { old.close() } }
            instance = null
        }
    }

    private fun create(context: Context): CutoutEngine = if (CutoutModelStore.isPresent(context)) {
        LiteRtCutoutEngine.createOrNull(context) ?: UnavailableCutoutEngine
    } else {
        UnavailableCutoutEngine
    }
}
