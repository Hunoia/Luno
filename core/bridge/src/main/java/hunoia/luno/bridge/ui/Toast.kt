package hunoia.luno.bridge.ui

import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.widget.Toast
import androidx.annotation.StringRes
import hunoia.luno.core.AppContext

private val handler = Handler(Looper.getMainLooper())

/**
 * 动作执行等非页面提示的呈现器（由组装根注入）。
 *
 * Toast 是呈现方式（`NotificationMode.TOAST`），任意通知类型都能选；动作提示
 * （`NotificationKind.PROMPT`）的呈现方式完全由通知预设决定，调用方只声明文本与图标。
 * 契约放在 bridge（平台边界），实现在 `:app`（组装根，走通知门面）。
 */
fun interface ToastPresenter {
    /**
     * 呈现一条提示。
     *
     * [iconPath] 非空 = 用该 PNG 作为通知小图标 / 岛 logo。
     * [long] = 长提示（通知侧用更长的自动收起时间；系统 Toast 回退用 LENGTH_LONG）。
     */
    fun present(
        text: String,
        iconPath: String?,
        long: Boolean,
    )
}

/** 注入点：组装根启动时设置；null = 保持系统 Toast。 */
@Volatile
private var toastPresenter: ToastPresenter? = null

fun setToastPresenter(presenter: ToastPresenter?) {
    toastPresenter = presenter
}

/**
 * presenter 的通知投递失败时回退：直接弹系统 Toast。
 * 供 [ConfigurableToastPresenter] 在没有通知权限 / 投递被跳过时使用。
 */
fun showSystemToastCompat(
    text: String,
    long: Boolean = false,
) {
    showSystemToast(text, long)
}

/**
 * 系统 Toast 浮层的公开入口（通知门面的 Toast 模式走这里）。
 *
 * 系统只有短 / 长两档：[seconds] ≤ 3 映射 [Toast.LENGTH_SHORT]，≥ 5 映射 [Toast.LENGTH_LONG]。
 * 悬浮窗 / 无障碍 overlay 收起时也能显示；调用方可能来自任意线程，内部切主线程再弹。
 */
fun showToastOverlay(
    text: String,
    seconds: Int = 3,
) {
    showSystemToast(text, long = seconds >= 5)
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
 * 动作提示的统一入口：优先走可配置呈现器（通知类型 Toast）；未注入时回退系统 Toast。
 */
private fun presentToast(
    text: String,
    long: Boolean,
    iconPath: String? = null,
) {
    val presenter = toastPresenter
    if (presenter != null) {
        presenter.present(text, iconPath, long)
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

/**
 * 页面操作反馈的统一出口：**恒走系统 Toast**。
 *
 * 页面操作（设置页保存 / 复制 / 失败提示、表单校验、选择器回填……）发生时用户正对着一个
 * 前台页面，而实时 / 岛 / 胶囊通知在页面前台不显示（岛 / 胶囊要 app 退到后台才建），读了
 * 通知设置就会把这类反馈静默丢掉。所以页面操作**不可改、恒系统 Toast**——它悬浮于一切之上、
 * 熄屏丢弃语义也最贴合「瞬时反馈」。
 *
 * 动作执行等**非页面操作**（前台未必有页面）走 [showActionToast]，按 Toast 通知类型的预设呈现。
 */
fun showToast(
    text: String,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
) {
    showSystemToast(text, long = false)
    scheduleContinue(delayMs, continueBlock)
}

fun showToastLong(
    text: String,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
) {
    showSystemToast(text, long = true)
    scheduleContinue(delayMs, continueBlock)
}

fun showToast(
    @StringRes resId: Int,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
) {
    resId.resolveText()?.let { showSystemToast(it, long = false) }
    scheduleContinue(delayMs, continueBlock)
}

fun showToastLong(
    @StringRes resId: Int,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
) {
    resId.resolveText()?.let { showSystemToast(it, long = true) }
    scheduleContinue(delayMs, continueBlock)
}

/**
 * 动作执行等**非页面操作**提示的唯一出口：类型是 [hunoia.luno.config.model.notification.NotificationKind.PROMPT]，
 * 呈现方式由其引用的预设决定（默认 Toast 模式，也可标准 / 实时 / 超级岛），
 * 由 [ConfigurableToastPresenter] 实现。
 *
 * 只给「前台未必有页面」的场景用——动作执行（手势 / 悬浮球 / 快捷方式触发）、浮层 overlay、
 * 后台服务、launcher。这类提示发生在页面前台之外，岛 / 胶囊 / 实时通知才显示得出来，
 * 跟用户设的呈现方式才有意义。页面操作反馈走 [showToast]（恒系统 Toast），不读设置。
 *
 * [iconPath] 非空 = 通知小图标 / 岛 logo。呈现方式不再由调用方覆盖。
 */
fun showActionToast(
    text: String,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
    iconPath: String? = null,
) {
    presentToast(text, long = false, iconPath)
    scheduleContinue(delayMs, continueBlock)
}

fun showActionToastLong(
    text: String,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
    iconPath: String? = null,
) {
    presentToast(text, long = true, iconPath)
    scheduleContinue(delayMs, continueBlock)
}

fun showActionToast(
    @StringRes resId: Int,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
) {
    resId.resolveText()?.let { presentToast(it, long = false) }
    scheduleContinue(delayMs, continueBlock)
}

fun showActionToastLong(
    @StringRes resId: Int,
    delayMs: Long = 0,
    continueBlock: (() -> Unit)? = null,
) {
    resId.resolveText()?.let { presentToast(it, long = true) }
    scheduleContinue(delayMs, continueBlock)
}
