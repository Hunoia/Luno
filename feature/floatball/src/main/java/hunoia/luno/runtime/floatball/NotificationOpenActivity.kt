package hunoia.luno.runtime.floatball

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ResultReceiver
import hunoia.luno.core.LOG_TAG
import hunoia.luno.core.LunoLog as Log

/**
 * 透明跳板：把通知的 contentIntent 挪到前台来发送。
 *
 * 通知胶囊在 `:service`（overlay 窗口），直接 `pi.send()` 属于后台 Activity 启动，
 * Android 14+ 的后台启动限制会**静默**拦截——表现是「点了没反应、条目还消失」。
 * 这个 Activity 只是把 `PendingIntent` 带到前台一次：进入 resumed（窗口真正可见）后发送、
 * 立刻 `finish`，全程无界面、无动画。失败经 [EXTRA_RESULT_RECEIVER] 回传，由服务走应用启动回退。
 *
 * 发送放在 [onResume] 而不是 [onCreate]：`send` 成功只代表 PendingIntent 被受理，跨应用
 * Activity 的真正启动仍要看发送时本应用是否在前台；在 `onCreate` 里发送并立即 `finish`
 * 会让跳板从未进入 resumed，部分应用的目标页因此被判成后台启动而丢弃。
 *
 * 进程跟 `:service`（见 manifest）：胶囊只可能在服务活着时出现，跳板跟着服务走，
 * 避免主进程冷启动的几百毫秒延迟。
 */
class NotificationOpenActivity : Activity() {

    private var pendingIntent: PendingIntent? = null
    private var resultReceiver: ResultReceiver? = null
    private var dispatched = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingIntent = intent?.getParcelableExtra(EXTRA_PENDING_INTENT, PendingIntent::class.java)
        resultReceiver = intent?.getParcelableExtra(EXTRA_RESULT_RECEIVER, ResultReceiver::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    override fun onResume() {
        super.onResume()
        if (dispatched) return
        dispatched = true
        val pi = pendingIntent
        val ok = pi != null && sendPendingIntent(pi)
        Log.i(LOG_TAG, "NotificationOpenActivity send ok=$ok hasPi=${pi != null}")
        resultReceiver?.send(if (ok) RESULT_OK else RESULT_FAILED, null)
        finish()
    }

    @Suppress("DEPRECATION")
    private fun sendPendingIntent(pendingIntent: PendingIntent): Boolean = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // 显式授权「PendingIntent 触发的后台 Activity 启动」：跳板是透明、noHistory 的，
            // 系统不保证把它当作前台发送方；不授权时部分目标会被静默丢弃。
            val options = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED,
                )
                .toBundle()
            pendingIntent.send(this, 0, null, null, null, null, options)
        } else {
            // 前台 Activity 发送不受后台启动限制；无需 ActivityOptions。
            pendingIntent.send(this, 0, null)
        }
    }.isSuccess

    companion object {
        private const val EXTRA_PENDING_INTENT = "hunoia.luno.notification.extra.PENDING_INTENT"
        private const val EXTRA_RESULT_RECEIVER = "hunoia.luno.notification.extra.RESULT_RECEIVER"
        internal const val RESULT_OK = 1
        private const val RESULT_FAILED = 0

        /**
         * 起跳板发送 [pendingIntent]。返回 false = 起跳板这一步就失败（无界面 / 被拦），
         * 调用方直接走应用启动回退；true = 结果经 [onResult] 异步回来（主线程）。
         */
        fun start(
            context: Context,
            pendingIntent: PendingIntent,
            onResult: (Boolean) -> Unit,
        ): Boolean {
            val intent = Intent(context, NotificationOpenActivity::class.java).apply {
                putExtra(EXTRA_PENDING_INTENT, pendingIntent)
                putExtra(
                    EXTRA_RESULT_RECEIVER,
                    OpenResultReceiver(Handler(Looper.getMainLooper()), onResult),
                )
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            }
            return runCatching { context.startActivity(intent) }.isSuccess
        }
    }
}

/** 跳板回执：跨进程把发送结果带回 `:service`（[ResultReceiver] 是 Parcelable）。 */
private class OpenResultReceiver(
    handler: Handler,
    private val onResult: (Boolean) -> Unit,
) : ResultReceiver(handler) {
    override fun onReceiveResult(resultCode: Int, resultData: Bundle?) {
        onResult(resultCode == NotificationOpenActivity.RESULT_OK)
    }
}
