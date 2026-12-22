package hunoia.luno.gridpanel.internal

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Process
import hunoia.luno.bridge.system.BatteryStatsReader
import hunoia.luno.bridge.system.UsageForegroundEntry
import hunoia.luno.bridge.system.UsageStatsPowerReader
import hunoia.luno.config.model.system.ChargeSession
import java.util.concurrent.ConcurrentHashMap

/** 估算路径在会话未知时回退的统计窗口：24 小时。 */
private const val PowerEstimateFallbackMs = 24L * 60 * 60 * 1000

/** 数据来源，决定表头徽标文案与数字口径。 */
internal enum class PowerSource { MEASURED, ESTIMATED, NONE }

/** 一次刷新的结果包。 */
internal class PowerSnapshot(
    val source: PowerSource,
    val usageAccess: Boolean,
    val rows: List<PowerRow>,
    val totalMah: Float,
    val capacityMah: Float,
    val components: List<PowerComponent>,
    val split: PowerSplit,
)

internal class PowerOrderState {
    var order: Map<String, Int> = emptyMap()
}

/**
 * 加载一次快照：Shizuku 系统统计优先，失败退回 usage stats 估算，都没有则 NONE。
 *
 * 必须在 IO 线程调用。
 */
internal suspend fun loadPowerSnapshot(
    dumpReader: BatteryStatsReader,
    usageReader: UsageStatsPowerReader,
    cache: PowerPackageCache,
    session: ChargeSession?,
): PowerSnapshot {
    val dump = dumpReader.readPowerSection()
    if (dump != null) {
        val parsed = parseBatteryStatsPower(dump)
        if (parsed != null) {
            // uid 分项之和可能略高于 Computed drain（框架分项存在重叠）。取两者较大值做分母，
            // 保证列表 + 「系统与其它」的占比合计回到 100%，而不是 103%。
            val entriesSum = parsed.entries.sumOf { it.powerMah.toDouble() }.toFloat()
            val denominator = maxOf(parsed.computedDrainMah, entriesSum)
            val rows = resolvePowerRows(parsed.entries, denominator, cache)
            if (rows.isNotEmpty()) {
                return PowerSnapshot(
                    source = PowerSource.MEASURED,
                    // 实测路径不显示授权提示；但曲线图标仍需要 appop 才能读前台事件。
                    usageAccess = usageReader.hasUsageAccess(),
                    rows = rows,
                    totalMah = denominator,
                    capacityMah = parsed.capacityMah,
                    components = parsed.components,
                    split = parsed.split(),
                )
            }
        }
    }

    // 降级：usage stats 前台时长估算。只用于相对占比，不产生 mAh。
    val usageAccess = usageReader.hasUsageAccess()
    if (usageAccess) {
        // 会话已知 → 用会话起点，与「自上次充电」文案一致；会话未知 → 回退 24h。
        val sinceMillis = session?.startedAtMillis
            ?: (System.currentTimeMillis() - PowerEstimateFallbackMs)
        val foreground = usageReader.readForegroundSince(sinceMillis)
        if (foreground.isNotEmpty()) {
            val estimated = foreground.map { usageReader.estimateMah(it.foregroundMs) }
            val total = estimated.sum()
            val rows = resolveEstimatedRows(foreground, estimated, total, cache)
            if (rows.isNotEmpty()) {
                return PowerSnapshot(
                    source = PowerSource.ESTIMATED,
                    usageAccess = true,
                    rows = rows,
                    totalMah = total,
                    capacityMah = 0f,
                    components = emptyList(),
                    // 估算没有能量计量，四段拆分只保留「前台」一段。
                    split = PowerSplit(fgMah = total),
                )
            }
        }
    }

    return PowerSnapshot(
        source = PowerSource.NONE,
        usageAccess = usageAccess,
        rows = emptyList(),
        totalMah = 0f,
        capacityMah = 0f,
        components = emptyList(),
        split = PowerSplit(),
    )
}

/** 整机四段拆分：把每个 uid 的 fg/bg/fgs/cached 汇总。 */
private fun PowerStatsSnapshot.split(): PowerSplit = PowerSplit(
    fgMah = entries.sumOf { it.fgMah.toDouble() }.toFloat(),
    fgsMah = entries.sumOf { it.fgsMah.toDouble() }.toFloat(),
    bgMah = entries.sumOf { it.bgMah.toDouble() }.toFloat(),
    cachedMah = entries.sumOf { it.cachedMah.toDouble() }.toFloat(),
)

/** uid 条目 → 带标签的行。查不到包名的 uid（isolated / 内核）由「系统与其它」行兜底。 */
private fun resolvePowerRows(
    entries: List<PowerUidEntry>,
    totalMah: Float,
    cache: PowerPackageCache,
): List<PowerRow> {
    val denominator = if (totalMah > 0f) totalMah else entries.sumOf { it.powerMah.toDouble() }.toFloat()
    return entries.mapNotNull { entry ->
        val pkg = cache.packageForUid(entry.uid) ?: return@mapNotNull null
        val meta = cache.meta(pkg) ?: return@mapNotNull null
        val isSystem = meta.isSystem || entry.uid < Process.FIRST_APPLICATION_UID
        PowerRow(
            uid = entry.uid,
            stableKey = "uid:${entry.uid}",
            userId = entry.uid / 100_000,
            label = meta.label,
            packageName = pkg,
            isSystem = isSystem,
            powerMah = entry.powerMah,
            sharePct = if (denominator > 0f) entry.powerMah / denominator * 100f else 0f,
            fgMah = entry.fgMah,
            bgMah = entry.bgMah,
            fgsMah = entry.fgsMah,
            cachedMah = entry.cachedMah,
            fgMs = entry.fgMs,
            fgsMs = entry.fgsMs,
            cachedMs = entry.cachedMs,
            componentsMah = entry.componentsMah,
        )
    }
}

/** 估算路径：包名 → 行。userId 固定 0；图标与「应用信息」都按真实用户 0 处理。 */
private fun resolveEstimatedRows(
    foreground: List<UsageForegroundEntry>,
    estimatedMah: List<Float>,
    totalMah: Float,
    cache: PowerPackageCache,
): List<PowerRow> = foreground.mapIndexedNotNull { index, entry ->
    val meta = cache.meta(entry.packageName) ?: return@mapIndexedNotNull null
    val mah = estimatedMah.getOrElse(index) { 0f }
    PowerRow(
        uid = 0,
        stableKey = "pkg:${entry.packageName}",
        userId = 0,
        label = meta.label,
        packageName = entry.packageName,
        isSystem = meta.isSystem,
        powerMah = mah,
        sharePct = if (totalMah > 0f) mah / totalMah * 100f else 0f,
        fgMah = mah,
        fgMs = entry.foregroundMs,
    )
}

/** 包名 / 标签 / 是否系统应用的进程级缓存：5 分钟刷新不再重复打几百次 PackageManager。 */
internal data class AppMeta(val label: String, val isSystem: Boolean)

internal class PowerPackageCache(context: Context) {

    private val pm = context.packageManager

    // 两个线程会同时碰它们：快照在 IO 线程里查（`loadPowerSnapshot`），安装广播在主线程
    // `clear()`。普通 `HashMap` 在这种并发下会读到半更新的桶链，轻则查不到、重则死循环。
    private val uidPackages = ConcurrentHashMap<Int, String>()
    private val packageMeta = ConcurrentHashMap<String, AppMeta>()

    /**
     * 只缓存命中项。安装竞态 / 冻结应用查不到时不能写负缓存，否则新装应用
     * 在进程重启前永远不会出现在排行里。
     */
    fun packageForUid(uid: Int): String? {
        uidPackages[uid]?.let { return it }
        val pkg = runCatching {
            pm.getPackagesForUid(uid)?.firstOrNull { it.isNotBlank() }
        }.getOrNull() ?: return null
        uidPackages[uid] = pkg
        return pkg
    }

    fun meta(packageName: String): AppMeta? {
        packageMeta[packageName]?.let { return it }
        val meta = runCatching {
            val info = pm.getApplicationInfo(packageName, 0)
            AppMeta(
                label = pm.getApplicationLabel(info).toString().takeIf { it.isNotBlank() } ?: packageName,
                isSystem = (
                    info.flags and (
                        ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
                        )
                    ) != 0,
            )
        }.getOrNull() ?: return null
        packageMeta[packageName] = meta
        return meta
    }

    /** 安装 / 卸载 / 更新后整体作废：比逐条对账简单，且最多多打几次 PackageManager。 */
    fun clear() {
        uidPackages.clear()
        packageMeta.clear()
    }
}
