package hunoia.luno.bridge.ui

import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import androidx.annotation.StringRes
import hunoia.luno.config.model.ToastPresentation
import hunoia.luno.core.AppContext

private val handler = Handler(Looper.getMainLooper())

/**
 * 系统 Toast 提示的可配置呈现器（由组装根注入）。
 *
 * 呈现机制（系统 Toast / 通知 / 实时 / 岛 / 胶囊）是平台策略，变化原因与具体 feature
 * 无关（同一轴上的 [hunoia.luno.config.model.ToastPresentation]），所以契约放这里
 * （bridge 是平台边界），实现在 `:app`（组装根，读通知设置 + 用 `:capability:notify`
 * 的 [hunoia.luno.core.domain.NotificationPresenter] 契约呈现）。未注入时保持系统 Toast。
 */
fun interface ToastPresenter {
    /**
     * 呈现一条提示；[mode] 非空 = 强制该呈现方式，null = 读全局配置分派
     * （toast / 标准 / 实时 / 岛 / 胶囊）。实现由组装根注入。
     *
     * [iconPath] 非空 = 用该 PNG 作为通知小图标 / 岛 logo（系统 Toast 无图标，忽略）。
     */
    fun present(
        text: String,
        mode: ToastPresentation?,
        iconPath: String?,
    )
}

/** 注入点：组装根启动时设置；null = 保持系统 Toast。 */
@Volatile
private var toastPresenter: ToastPresenter? = null

fun setToastPresenter(presenter: ToastPresenter?) {
    toastPresenter = presenter
}

/**
 * presenter 的 TOAST 分支用：直接弹系统 Toast（悬浮窗 / 无障碍 overlay 收起时也能显示）。
 * 供 [ConfigurableToastPresenter] 在配置为系统 Toast 时回退。
 */
fun showSystemToastCompat(
    text: String,
    long: Boolean = false,
) {
    showSystemToast(text, long)
}

/**
 * 统一走系统 Toast：悬浮窗 / 无障碍 overlay 收起时也能显示。
 * 调用方可能来自任意线程，这里统一切到主线程再弹。
 *
 * **熄屏丢弃**：系统 Toast 的时长计时跑在 `uptimeMillis` 上，深度睡眠期间不走表——
 * 熄屏瞬间弹的 toast 会挂住串行队列（后续 toast 全排在后面）直到亮屏才显示、
 * 语义早已过期。所以非交互态（熄屏 / AOD）直接丢弃，不进队列。
 * 岛 / 胶囊 / 通知呈现不走这里，不受影响。
 */
private fun showSystemToast(
    text: String,
    long: Boolean,
) {
    handler.post {
        val context = runCatching { AppContext.get() }.getOrNull() ?: return@post
        val interactive =
            runCatching {
                context.getSystemService(PowerManager::class.java)?.isInteractive
            }.getOrNull() ?: true
        if (!interactive) return@post
        runCatching {
            Toast
                .makeText(
                    context,
                    text,
                    if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT,
                ).show()
        }
    }
}

/**
 * 优先走可配置呈现器（用户把 toast 设为其它通知方式时）；
 * 未注入 / 未设置时回退系统 Toast。
 */
private fun presentToast(
    text: String,
    long: Boolean,
    presentation: ToastPresentation? = null,
    iconPath: String? = null,
) {
    val presenter = toastPresenter
    if (presenter != null) {
        presenter.present(text, presentation, iconPath)
        return
    }
    showSystemToast(text, long)
}

private fun @receiver:StringRes Int.resolveText(): String? = runCatching { AppContext.get().getString(this) }.getOrNull()

private fun scheduleContinue(
    delayMs: Long,
    continueBlock: (() -> Unit)?,
) {
    if (delayMs > 0 && continueBlock != null) {
        handler.postDelayed(continueBlock, delayMs)
    }
}

fun showToast(
    text: String,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
    presentation: ToastPresentation? = null,
    iconPath: String? = null,
) {
    presentToast(text, long = false, presentation, iconPath)
    scheduleContinue(delayMs, continueBlock)
}

fun showToastLong(
    text: String,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
    presentation: ToastPresentation? = null,
    iconPath: String? = null,
) {
    presentToast(text, long = true, presentation, iconPath)
    scheduleContinue(delayMs, continueBlock)
}

fun showToast(
    @StringRes resId: Int,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
) {
    resId.resolveText()?.let { presentToast(it, long = false) }
    scheduleContinue(delayMs, continueBlock)
}

fun showToastLong(
    @StringRes resId: Int,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
) {
    resId.resolveText()?.let { presentToast(it, long = true) }
    scheduleContinue(delayMs, continueBlock)
}
