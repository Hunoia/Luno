package hunoia.luno.runtime.overlay.core

import android.content.Context
import java.lang.ref.WeakReference

/**
 * 无障碍服务提供的 overlay 宿主 context。
 *
 * `TYPE_ACCESSIBILITY_OVERLAY` 只能由连着的无障碍服务挂；悬浮球服务（同进程）需要一个
 * 可借用它的窗口 context 来做“锁屏全屏黑幕 / 关闭动画”。服务销毁后自动失效，调用方
 * 回落到普通 `TYPE_APPLICATION_OVERLAY`。
 *
 * **不论借出去多久，token 都可能已经死了**：系统解绑无障碍服务时窗口 token 立刻作废
 * （logcat `BadTokenException ... token android.os.BinderProxy@… is not valid`），而
 * `onDestroy` 里的 [detach] 要晚几十毫秒才到。所以 `addView` 失败必须由调用方
 * **用普通 app 上下文重挂一次**，并顺手 [invalidate] 掉死引用——只判 `!= null` 不够。
 */
object AccessibilityOverlayHost {

    @Volatile private var overlayContext: WeakReference<Context>? = null

    fun attach(context: Context) {
        overlayContext = WeakReference(context)
    }

    fun detach() {
        overlayContext = null
    }

    /**
     * 借用方发现 [context] 的窗口 token 已失效时调用：按引用相等清掉，避免下次再借。
     *
     * 用 `===` 而不是无条件 `detach()`：并发场景下可能已经有新的服务实例重新 [attach]，
     * 无条件清空会把**活着**的新服务一起摘掉。
     */
    fun invalidate(dead: Context) {
        val current = overlayContext?.get()
        if (current == null || current === dead) {
            overlayContext = null
        }
    }

    val context: Context? get() = overlayContext?.get()
}
