package hunoia.luno.runtime.floatball.alert

/**
 * 一次到达提示播放的落点：调用方据此决定失败提示 / 返回 handle。
 *
 * 播放入口（[AlertPlayPlan] 的调度方）与胶囊槽位共用这一份结局表，
 * 所以放在 alert 包而不是 Service 里——槽位需要区分「已接受」与「没播」。
 */
enum class PlayOutcome {
    /** 正在播。 */
    Played,

    /** 冲突策略下排到后面，稍后补播。 */
    Queued,

    /** 已有播放占着，本次让位。 */
    Busy,

    /** 计划里没有可播的层。 */
    Empty,

    /** 调度或窗口层失败。 */
    Failed,
}
