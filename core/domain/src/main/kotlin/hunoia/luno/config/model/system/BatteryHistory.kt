package hunoia.luno.config.model.system

import androidx.annotation.Keep
import kotlinx.serialization.Serializable

/** 电池充放电状态（与 `BatteryManager` 的 status 一一对应）。 */
@Serializable
@Keep
enum class BatteryPowerStatus {
    CHARGING,
    FULL,
    DISCHARGING,
    UNKNOWN,
}

/**
 * 一条电量 / 功率采样。
 *
 * 只记录「当时看到的值」，不做任何推算：电量来自 sticky `ACTION_BATTERY_CHANGED`，
 * 功率来自 `BatteryManager` 的 `CURRENT_NOW × VOLTAGE`（设备不支持时为 null）。
 * 这是瞬态派生数据，不进备份；时间轴由 [BatteryHistory] 自己维护。
 */
@Serializable
@Keep
data class BatterySample(
    /** epoch millis。 */
    val atMillis: Long,
    /** 0..100。 */
    val levelPct: Int,
    val status: BatteryPowerStatus = BatteryPowerStatus.UNKNOWN,
    /** 瞬时功率（mW）；读不到为 null，不要用 0 假装有值。 */
    val powerMw: Float? = null,
    /** 采样瞬间屏幕是否亮着；null = 旧版本样本 / 读不到，不能当作「息屏」参与亮屏速率。 */
    val screenOn: Boolean? = null,
) {
    fun normalized(): BatterySample = copy(
        levelPct = levelPct.coerceIn(0, 100),
        powerMw = powerMw?.takeIf { it.isFinite() && it >= 0f },
    )
}

/**
 * 最近一次放电会话的起点：**应用观测到的**「拔电后第一条放电采样」。
 *
 * 用途只有两个：估算剩余可用时间、给「自上次充电」曲线一个起点。它不参与
 * `batterystats` 的统计窗口（那是系统自己的 `--charged` 口径），也不代表真实拔电时刻——
 * `BatteryHistoryRecorder` 只在服务存活时收到广播，服务没起来时这个起点会缺失，
 * 调用方必须如实显示「会话未知」，不能拿一条更晚的采样假装成拔电时刻。
 *
 * 充电中保留上一段放电，方便继续看「自上次充电」；拔电后的第一条放电采样才开新会话。
 */
@Serializable
@Keep
data class ChargeSession(
    /** 第一条放电采样的时间戳（epoch millis）。 */
    val startedAtMillis: Long,
    /** 该采样的电量（0..100）。 */
    val startLevelPct: Int,
)

/** 电量 / 功率历史：按时间升序的采样列表 + 本次放电会话。 */
@Serializable
@Keep
data class BatteryHistory(
    val samples: List<BatterySample> = emptyList(),
    /** 最近一次放电会话；从未观测到放电时为 null。充电中保留上一段。 */
    val session: ChargeSession? = null,
) {
    /** 最近一条；没有采样时为 null。 */
    val latest: BatterySample? get() = samples.lastOrNull()

    /**
     * 取 [sinceMillis] 之后的采样，用于曲线的时间范围裁剪。
     * 时间升序由 [appended] 保证，这里只按时间过滤，不重排。
     */
    fun since(sinceMillis: Long): List<BatterySample> = samples.filter { it.atMillis >= sinceMillis }

    /**
     * 从采样里反推最近一段放电会话，供**旧版本升级 / 备份重置后没有持久化 [session]** 的历史使用。
     *
     * 规则与 [appended] 的迁移判据一致：从最后一条放电采样往前，遇到充电 / 充满停止；
     * 遇到相邻放电采样电量明显升高（充电期间服务没起来）也停止——那是一个没被观测到的充电边界。
     * 持久化的 [session] 永远优先，本函数只做兜底，不写回。
     */
    fun derivedSession(): ChargeSession? {
        val end = samples.indexOfLast { it.status == BatteryPowerStatus.DISCHARGING }
        if (end < 0) return null
        var start = end
        while (start > 0) {
            val previous = samples[start - 1]
            val current = samples[start]
            when {
                previous.status == BatteryPowerStatus.CHARGING ||
                    previous.status == BatteryPowerStatus.FULL -> break

                previous.status == BatteryPowerStatus.DISCHARGING &&
                    current.levelPct > previous.levelPct + 1 -> break

                previous.status == BatteryPowerStatus.DISCHARGING ||
                    previous.status == BatteryPowerStatus.UNKNOWN -> start--

                else -> break
            }
        }
        val first = samples.subList(start, end + 1)
            .firstOrNull { it.status == BatteryPowerStatus.DISCHARGING }
            ?: return null
        return ChargeSession(first.atMillis, first.levelPct)
    }
}

/** 历史保留窗口：7 天。 */
const val BatteryHistoryRetentionMs: Long = 7L * 24 * 60 * 60 * 1000

/**
 * 采样条数上限：7 天 × 每 5 分钟一条的最坏情况。
 * 电池广播通常几分钟才来一次，这个上限只是防御性边界，避免异常 ROM 刷爆 DataStore。
 */
const val BatteryHistoryMaxSamples: Int = 7 * 24 * 12

/** 同电量 / 同状态的最小记录间隔：5 分钟。状态变化不受此限制。 */
const val BatterySampleMinIntervalMs: Long = 5L * 60 * 1000

/**
 * 追加一条采样（纯函数）。
 *
 * 口径：
 *  - 同电量 + 同状态 + 同屏幕态且距上一条不足 [minIntervalMs] → 不记，避免广播抖动把曲线画成锯齿；
 *  - 电量 / 状态 / 屏幕态任一变化 → 立即记，不受最小间隔限制（亮灭屏标记必须留下，否则亮屏速率算不出）；
 *  - 时钟回拨（`now < last.atMillis`）仍按时间升序插入，不丢数据；
 *  - 写后按 [retentionMs] 与 [maxSamples] 双重裁剪；
 *  - [session] 只在状态迁移时更新：充电中保留上一段，充电后第一次放电重新开一条。
 */
fun BatteryHistory.appended(
    sample: BatterySample,
    now: Long = sample.atMillis,
    minIntervalMs: Long = BatterySampleMinIntervalMs,
    retentionMs: Long = BatteryHistoryRetentionMs,
    maxSamples: Int = BatteryHistoryMaxSamples,
): BatteryHistory {
    val next = sample.normalized()
    val last = samples.lastOrNull()
    if (last != null &&
        last.levelPct == next.levelPct &&
        last.status == next.status &&
        last.screenOn == next.screenOn &&
        next.atMillis >= last.atMillis &&
        next.atMillis - last.atMillis < minIntervalMs
    ) {
        return this
    }

    // 时钟回拨时插入到正确位置，保持升序；正常追加走快路径。
    val inserted = if (last == null || next.atMillis >= last.atMillis) {
        samples + next
    } else {
        val index = samples.indexOfFirst { it.atMillis > next.atMillis }
        if (index < 0) {
            samples + next
        } else {
            samples.toMutableList().also { it.add(index, next) }
        }
    }

    // 会话判据按「时间上紧邻 next 的前一条**已知状态**」算：拔电瞬间可能先来一条 UNKNOWN，
    // 不能因此把上一段充电后的新放电会话漏掉；时钟回拨插到中间时也不能用表尾。
    val previousKnown = samples.lastOrNull {
        it.atMillis <= next.atMillis && it.status != BatteryPowerStatus.UNKNOWN
    }
    val nextSession = sessionAfter(previousKnown, next, session)

    val cutoff = now - retentionMs
    val kept = inserted.filter { it.atMillis >= cutoff }
    val capped = if (kept.size > maxSamples) kept.takeLast(maxSamples) else kept
    return if (capped == samples && nextSession == session) {
        this
    } else {
        BatteryHistory(capped, nextSession)
    }
}

/** 新采样到来后的会话：充电即结束；充电后的第一次放电开新会话；未知状态不推断。 */
private fun sessionAfter(
    previousKnown: BatterySample?,
    next: BatterySample,
    current: ChargeSession?,
): ChargeSession? = when (next.status) {
    // 充电中保留上一段放电：拔电后的第一条放电采样会因为 previousKnown=CHARGING 开新会话。
    BatteryPowerStatus.CHARGING, BatteryPowerStatus.FULL -> current

    BatteryPowerStatus.UNKNOWN -> current

    BatteryPowerStatus.DISCHARGING -> when {
        current == null -> ChargeSession(next.atMillis, next.levelPct)

        next.atMillis < current.startedAtMillis -> ChargeSession(next.atMillis, next.levelPct)

        previousKnown == null -> current

        previousKnown.status == BatteryPowerStatus.CHARGING ||
            previousKnown.status == BatteryPowerStatus.FULL ->
            ChargeSession(next.atMillis, next.levelPct)

        // 充电期间服务没起来（没有 CHARGING 采样）时，电量比上一条明显升高
        // 就是发生过充电；否则会把上一段放电和充电空档一起算进「自上次充电」。
        next.levelPct > previousKnown.levelPct + 1 -> ChargeSession(next.atMillis, next.levelPct)

        else -> current
    }
}

/**
 * 持续亮屏到关机的剩余可用时间（小时）。
 *
 * 口径：只统计**本次放电会话内、屏幕亮着且放电**的样本区间，用这些区间的电量
 * 百分比降幅 ÷ 亮屏时长得到 `%/h` 的亮屏放电速率，`remaining = currentLevel / rate`。
 * 不依赖电池容量，因此在没有 Shizuku 时同样可用。
 *
 * 以下情况返回 null，由 UI 显示「—」，不允许猜：
 *  - 没有放电会话（服务没观测到拔电）、当前不在放电、电量非 0..100；
 *  - 亮屏样本累计不足 [minScreenOnMs]（样本太短，噪声会被放大）；
 *  - 亮屏期间电量没降（含充电校准导致的回升）；
 *  - 推算结果超过 [maxHours]（通常意味着会话起点不可信）。
 */
fun estimateScreenOnRemainingHours(
    samples: List<BatterySample>,
    session: ChargeSession?,
    currentLevelPct: Int,
    nowMillis: Long,
    status: BatteryPowerStatus = BatteryPowerStatus.DISCHARGING,
    minScreenOnMs: Long = 30L * 60 * 1000,
    maxHours: Float = 7f * 24f,
): Float? {
    if (session == null || status != BatteryPowerStatus.DISCHARGING) return null
    if (currentLevelPct !in 0..100) return null
    if (nowMillis <= session.startedAtMillis) return null

    val window = samples.filter { it.atMillis in session.startedAtMillis..nowMillis }
    if (window.size < 2) return null

    var screenOnMs = 0L
    var droppedPct = 0L
    for (index in 0 until window.size - 1) {
        val current = window[index]
        val next = window[index + 1]
        // 区间 [current, next) 的屏幕态取起点样本；旧样本 screenOn=null 一律跳过。
        if (current.screenOn != true) continue
        // 只在放电段统计；充电段电量回升会污染速率。
        if (current.status != BatteryPowerStatus.DISCHARGING) continue
        val intervalMs = next.atMillis - current.atMillis
        if (intervalMs <= 0L) continue
        val drop = current.levelPct - next.levelPct
        if (drop <= 0) continue
        screenOnMs += intervalMs
        droppedPct += drop.toLong()
    }

    if (screenOnMs < minScreenOnMs || droppedPct <= 0L) return null
    val screenOnHours = screenOnMs / 3_600_000f
    val ratePctPerHour = droppedPct / screenOnHours
    if (!ratePctPerHour.isFinite() || ratePctPerHour <= 0f) return null
    val hours = currentLevelPct / ratePctPerHour
    return hours.takeIf { it.isFinite() && it > 0f && it <= maxHours }
}
