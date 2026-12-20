package hunoia.luno.capability.inpaint

import android.graphics.Bitmap

/**
 * 一次内容感知填充的结果：合成位图 + 它在原图中的位置（图片像素坐标）。
 *
 * 位图分辨率可以低于 [right]-[left]（由 [PatchMatchInpaintEngine] 按工作尺寸封顶），
 * 调用方绘制时按目标矩形缩放即可；位图外圈 alpha 已羽化，可直接叠在原图上。
 */
data class InpaintPatch(
    val bitmap: Bitmap,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
)

/**
 * 内容感知填充能力（去物）。
 *
 * [mask] 与 [bitmap] 尺寸可以不相等（按比例拉伸到整图）；mask 的 alpha > 127 视为要填充的洞。
 * 引擎内部切后台线程并做工作尺度封顶（长边 ≤ 512），调用方不得在主线程阻塞等待，
 * 也不应依赖返回位图的分辨率等于 [InpaintPatch] 的矩形尺寸。
 *
 * 同一时刻只允许一个填充任务（Provider 层互斥）；取消通过协程取消传播。
 */
interface InpaintEngine {
    /** 失败（空掩膜 / 位图已回收 / 尺寸非法 / 取消）返回 null。 */
    suspend fun inpaint(bitmap: Bitmap, mask: Bitmap): InpaintPatch?
}

/**
 * 惰性单例 provider：feature 侧（标注页）通过它取引擎，避免依赖 `:app`。
 * 纯算法实现没有模型资产，恒可用。
 */
object InpaintEngineProvider {
    @Volatile
    private var instance: InpaintEngine? = null

    fun get(): InpaintEngine = instance ?: synchronized(this) {
        instance ?: PatchMatchInpaintEngine().also { instance = it }
    }
}
