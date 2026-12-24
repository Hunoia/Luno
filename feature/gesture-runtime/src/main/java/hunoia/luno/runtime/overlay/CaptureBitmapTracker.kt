package hunoia.luno.runtime.overlay

import android.graphics.Bitmap
import java.util.IdentityHashMap

/**
 * 截屏位图的使用计数：异步裁剪 / OCR / 条码识别持有期间，close() 或换图不能回收，
 * 等最后一个使用者释放时再回收。按位图实例计数，避免新旧会话交错时漏回收旧图。
 */
internal class CaptureBitmapTracker {
    private var current: Bitmap? = null
    private val users = IdentityHashMap<Bitmap, Int>()

    fun current(): Bitmap? = current?.takeIf { !it.isRecycled }

    /** 接管一张新位图；旧图若仍有使用者，等最后一个释放时回收。 */
    fun replace(next: Bitmap?) {
        val old = current
        if (old === next) return
        current = next
        if (old != null) retire(old)
    }

    /**
     * 给当前图占一个使用计数；传入 [expected] 时还要求当前图仍是它（防并发换图）。
     * 每个非 null 返回值必须配对一次 [release]。
     */
    fun acquire(expected: Bitmap? = null): Bitmap? {
        val b = current() ?: return null
        if (expected != null && b !== expected) return null
        users[b] = (users[b] ?: 0) + 1
        return b
    }

    fun release(bitmap: Bitmap) {
        val left = (users[bitmap] ?: 1) - 1
        if (left > 0) {
            users[bitmap] = left
        } else {
            users.remove(bitmap)
            if (current !== bitmap && !bitmap.isRecycled) bitmap.recycle()
        }
    }

    /** 关闭 / 清空：当前图无使用者时立即回收，否则交给最后一个使用者。 */
    fun clear() {
        val old = current ?: return
        current = null
        retire(old)
    }

    private fun retire(bitmap: Bitmap) {
        if ((users[bitmap] ?: 0) <= 0) {
            users.remove(bitmap)
            if (!bitmap.isRecycled) bitmap.recycle()
        }
    }
}
