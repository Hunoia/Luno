package hunoia.luno.runtime.floatball

/**
 * 胶囊布局 / 内容就绪的兜底时限——**不是动效时长**。
 *
 * 动效时长一律走 Motion 家族 spec（`tween(motionMillis(...))`）；这里只放
 * 「等不到布局 / 组合回调也要继续收敛」的安全网，避免裸数字散落在窗口类里。
 */
internal object CapsuleFallbacks {
    /** 形变几何的安全网：布局回调缺席时强制套一次几何并起形变。 */
    const val GeometryMs = 420L

    /** 内容就绪的安全网：超时后按 [BallCapsuleWindow] 的内容状态决定就绪 / 不可用。 */
    const val ContentReadyMs = 600L
}
