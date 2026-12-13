package hunoia.luno.runtime.floatball.alert.host

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import hunoia.luno.bridge.system.canDrawOverlays
import hunoia.luno.bridge.ui.DensityProvider
import hunoia.luno.config.model.ColorSpec
import hunoia.luno.config.model.alert.AlertLibrary
import hunoia.luno.config.model.alert.AlertPlaybackPolicy
import hunoia.luno.config.model.alert.AlertPreset
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.runtime.floatball.alert.AlertAnchor
import hunoia.luno.runtime.floatball.alert.AlertPlayPlan
import hunoia.luno.runtime.floatball.alert.engine.AlertPlanFactory
import hunoia.luno.runtime.floatball.alert.engine.CoverPlanFactory
import hunoia.luno.runtime.floatball.alert.engine.toPlayPlan
import hunoia.luno.ui.theme.MotionTuning
import hunoia.luno.ui.theme.toMotionFamily
import kotlin.random.Random
import hunoia.luno.core.LunoLog as Log

/**
 * 悬浮球服务未运行时的“时刻动效”兜底宿主（同进程一次性舞台）。
 *
 * 只画舞台层：锁屏 / 触钮动效里如果有胶囊层会被跳过——调用进程没有胶囊窗。
 * 并发策略仍按预设自己的 `playbackPolicy`；待播上限 1 条。锁屏回调在“可以锁屏”时
 * 只调一次；锁屏态窗口保持黑屏，等 `ACTION_SCREEN_OFF`（或 1.5s 兜底）再拆。
 */
internal object MomentLocalHost {

    private class AnchorHolder(@Volatile var anchor: AlertAnchor)

    private class Pending(
        val plan: AlertPlayPlan,
        val anchorProvider: () -> AlertAnchor,
        val onFinished: (() -> Unit)?,
        val colorSpec: ColorSpec,
    )

    private var stage: AlertStageWindow? = null
    private var pending: Pending? = null
    private var onFinished: (() -> Unit)? = null
    private var touchAnchor: AnchorHolder? = null

    private val handler = Handler(Looper.getMainLooper())
    private var holdReceiver: BroadcastReceiver? = null
    private var holdRelease: Runnable? = null
    private var holdContext: Context? = null

    private const val LockHoldMs = 1_500L
    private const val LockLogTag = "MomentLocalHost"

    fun playScreenOff(context: Context, onFinished: () -> Unit) {
        val action = TuneConfig.latestAction().floatBall
        val config = action.lockAlert
        if (!config.playable) {
            Log.i(
                LockLogTag,
                "local lock skipped enabled=${config.enabled} presets=${config.presets.size}",
            )
            return onFinished()
        }
        val preset = config.resolvePreset() ?: return onFinished()
        val profile = MotionTuning.profile
        val tier = profile.speedOf(
            hunoia.luno.config.model.alert.AlertLayerCategory.Screen.toMotionFamily(),
        ).factor
        val plan = CoverPlanFactory.build(
            preset = preset,
            tier = tier,
            seed = Random.nextInt(),
        )
        if (plan.stageLayers.isEmpty()) {
            Log.i(LockLogTag, "local lock unavailable preset=${preset.id}")
            return onFinished()
        }
        // 锁屏优先：不排在到达动效后面；结束点由 closing 的压黑时刻决定。
        start(
            context = context,
            plan = plan.copy(closing = true, playbackPolicy = AlertPlaybackPolicy.Replace),
            provider = {
                AlertAnchor(
                    centerX = DensityProvider.screenWidthPx / 2f,
                    centerY = DensityProvider.screenHeightPx / 2f,
                    capsulePx = 0,
                )
            },
            finished = onFinished,
            colorSpec = ColorSpec.Unset,
        )
    }

    fun playTouch(context: Context, buttonId: String, x: Float, y: Float) {
        val action = TuneConfig.latestAction().floatBall
        val config = action.buttonAlert
        if (!config.enabled) return
        val selection = config.presetFor(buttonId) ?: return
        val library = action.notificationCapsule.alertLibrary
        val preset = AlertPlanFactory.resolvePreset(library, selection, Random.nextInt()) ?: return
        val holder = AnchorHolder(AlertAnchor(centerX = x, centerY = y, capsulePx = 0))
        touchAnchor = holder
        val (plan, provider) = build(
            context = context,
            library = library,
            preset = preset,
            intensityPercent = config.intensityPercent,
            speedPercent = config.speedPercent,
        ) {
            holder.anchor
        } ?: return
        start(
            context = context,
            plan = plan,
            provider = provider,
            finished = null,
            colorSpec = action.notificationCapsule.alert.color,
        )
    }

    fun moveTouch(x: Float, y: Float) {
        touchAnchor?.anchor = AlertAnchor(centerX = x, centerY = y, capsulePx = 0)
    }

    private fun build(
        context: Context,
        library: AlertLibrary,
        preset: AlertPreset,
        intensityPercent: Int,
        speedPercent: Int,
        provider: () -> AlertAnchor,
    ): Pair<AlertPlayPlan, () -> AlertAnchor>? {
        val appContext = context.applicationContext
        if (!appContext.canDrawOverlays()) return null
        val profile = MotionTuning.profile
        val plan = AlertPlanFactory.buildFromPreset(
            preset = preset,
            presetId = preset.id,
            library = library,
            intensityScale = intensityPercent / 100f,
            speedScale = speedPercent / 100f,
            tierFor = { category -> profile.speedOf(category.toMotionFamily()).factor },
            seed = Random.nextInt(),
        ).toPlayPlan()
        if (plan.stageLayers.isEmpty()) return null
        return plan to provider
    }

    private fun start(
        context: Context,
        plan: AlertPlayPlan,
        provider: () -> AlertAnchor,
        finished: (() -> Unit)?,
        colorSpec: ColorSpec,
    ) {
        val appContext = context.applicationContext
        val host = stage ?: AlertStageWindow(appContext).also { stage = it }
        if (host.isShowing) {
            when (plan.playbackPolicy) {
                AlertPlaybackPolicy.Skip -> {
                    finished?.invoke()
                    return
                }

                AlertPlaybackPolicy.Queue -> {
                    if (pending != null) {
                        finished?.invoke()
                        return
                    }
                    pending = Pending(plan, provider, finished, colorSpec)
                    return
                }

                AlertPlaybackPolicy.Replace -> {
                    host.cancel()
                    onFinished?.invoke()
                    onFinished = null
                    pending = null
                }
            }
        }
        onFinished = finished
        val shown = host.show(
            plan = plan,
            anchor = provider(),
            colorSpec = colorSpec,
            onFinished = {
                val done = onFinished
                onFinished = null
                done?.invoke()
                if (plan.closing) {
                    // 回调 = 已全黑，可锁屏；窗口继续压黑，等息屏广播再拆。
                    holdUntilScreenOff(appContext)
                    return@show
                }
                val next = pending ?: return@show
                pending = null
                start(
                    appContext,
                    next.plan,
                    next.anchorProvider,
                    next.onFinished,
                    next.colorSpec,
                )
            },
            anchorProvider = provider,
        )
        if (!shown) {
            onFinished = null
            finished?.invoke()
        }
    }

    /**
     * 锁屏黑屏保持：息屏广播一到就拆窗；广播丢失 / 锁屏失败由 1.5s 兜底拆除，
     * 绝不让一个全屏黑窗盖住锁屏或桌面。
     */
    private fun holdUntilScreenOff(context: Context) {
        releaseHold()
        holdContext = context.applicationContext
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(receiverContext: Context?, intent: Intent?) {
                releaseHold()
            }
        }
        runCatching {
            context.applicationContext.registerReceiver(
                receiver,
                IntentFilter(Intent.ACTION_SCREEN_OFF),
            )
        }.onSuccess {
            holdReceiver = receiver
        }
        val release = Runnable { releaseHold() }
        holdRelease = release
        handler.postDelayed(release, LockHoldMs)
    }

    private fun releaseHold() {
        holdRelease?.let(handler::removeCallbacks)
        holdRelease = null
        val context = holdContext
        holdContext = null
        holdReceiver?.let { receiver ->
            runCatching { context?.unregisterReceiver(receiver) }
        }
        holdReceiver = null
        stage?.cancel()
    }
}
