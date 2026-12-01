package hunoia.luno.ui.shortcut

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.net.toUri
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import hunoia.luno.R
import hunoia.luno.action.model.ActionDeepLink
import hunoia.luno.actions.resolvedIcon
import hunoia.luno.domain.tune.TuneConfig
import hunoia.luno.config.model.LauncherIconSettings
import hunoia.luno.config.model.LauncherShortcutPreset
import hunoia.luno.config.model.LauncherShortcutSlot
import hunoia.luno.core.LunoLog
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.quickaccess.QuickSearchActivity
import hunoia.luno.ui.ActionDeepLinkActivity
import hunoia.luno.ui.MainActivity
import hunoia.luno.ui.icon.IconPacks
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Luno 自己的长按快捷方式：内置搜索 / 设置 / 识屏 + 动作库自定义项。
 *
 * 用动态快捷方式（`ShortcutManagerCompat.setDynamicShortcuts`）而不是静态 `shortcuts.xml`：
 * 静态 XML 不支持 extras，搜索与设置都需要带一次性导航参数。
 * 只在主进程发布；`:service` 进程不需要，避免重复。
 *
 * MIUI / 澎湃系桌面在 launcher 组件（activity-alias）变更后会丢弃挂在旧组件上的动态
 * 快捷方式，所以 alias 切换后必须**延时重发一次**（见 [publishAfterAliasSwitch]），
 * 并且失败要落日志——静默 `runCatching` 会让「不生效」无从排查。
 */
object LauncherShortcuts {

    private const val LOG_TAG = "LauncherShortcuts"

    /** 长按快捷方式发布上限：系统允许更多，但 MIUI / HyperOS 长按菜单只画 4 个。 */
    const val MAX_SLOTS = 4

    /** alias 切换后重发动态快捷方式的等待：给桌面进程时间处理组件变更广播。 */
    private const val RE_PUBLISH_DELAY_MS = 800L

    /** 打开设置 tab 的一次性 extra（MainActivity 消费后转 [hunoia.luno.ui.navigation.PendingHomeTab]）。 */
    const val EXTRA_OPEN_SETTINGS = "hunoia.luno.extra.OPEN_SETTINGS"

    private const val ID_SEARCH = "luno.shortcut.search"
    private const val ID_SETTINGS = "luno.shortcut.settings"
    private const val ID_SCREEN_PICK = "luno.shortcut.screen_pick"

    /** 空槽位 = 内置三件套（改造前的默认形态）。 */
    private val defaultSlots =
        LauncherShortcutPreset.entries.map { LauncherShortcutSlot(preset = it) }

    @JvmName("publishSettings")
    fun publish(
        context: Context,
        settings: LauncherIconSettings,
    ) {
        publish(context, slotsFor(settings))
    }

    @SuppressLint("ReportShortcutUsage")
    fun publish(
        context: Context,
        slots: List<LauncherShortcutSlot>,
    ) {
        // 两进程都会跑 App.onCreate；只在主进程发布。
        if (Application.getProcessName() != context.packageName) return
        val appContext = context.applicationContext ?: context
        val shortcuts = build(appContext, slots)
        val result = runCatching { ShortcutManagerCompat.setDynamicShortcuts(appContext, shortcuts) }
        result.exceptionOrNull()?.let {
            LunoLog.w(LOG_TAG, "setDynamicShortcuts failed: ${it.message}")
        }
        if (shortcuts.size > MAX_SLOTS || result.isFailure) {
            LunoLog.w(LOG_TAG, "published=${shortcuts.size} slots=${slots.size} ok=${result.isSuccess}")
        }
    }

    /**
     * alias 切换后在 IO 上等桌面处理完组件变更再重发；与 [publish] 同一入口收口。
     */
    suspend fun publishAfterAliasSwitch(
        context: Context,
        settings: LauncherIconSettings,
    ) {
        withContext(Dispatchers.IO) {
            delay(RE_PUBLISH_DELAY_MS)
            publish(context, settings)
        }
    }

    /** 按设置解析要发布的槽位（开关关 = 清空；开且无自定义 = 内置三件套）。 */
    fun slotsFor(settings: LauncherIconSettings): List<LauncherShortcutSlot> =
        when {
            !settings.showShortcuts -> emptyList()
            else -> settings.shortcutSlots.ifEmpty { defaultSlots }
        }

    private fun build(
        context: Context,
        slots: List<LauncherShortcutSlot>,
    ): List<ShortcutInfoCompat> {
        val library = TuneConfig.latestActionLibrary().entries
        val result = ArrayList<ShortcutInfoCompat>(slots.size)
        for (slot in slots) {
            val preset = slot.preset
            if (preset != null) {
                result += presetShortcut(context, preset)
                continue
            }
            val entryId = slot.entryId ?: continue
            val entry = library.firstOrNull { it.id == entryId }
            if (entry == null) {
                // 动作库条目已删除：跳过该槽位，不清配置（恢复条目即恢复槽位）。
                continue
            }
            val label = entry.name.ifBlank { entry.typeId }            // 自定义项图标跟随动作库解析结果；文字 / 应用图标类回退统一播放标记。
            val icon = entry.resolvedIcon() as? LunoIcon ?: LunoIcons.PlayArrow
            result += shortcut(
                context = context,
                id = "luno.shortcut.action.$entryId",
                label = label,
                icon = icon,
                intent = Intent(context, ActionDeepLinkActivity::class.java)
                    .setData(ActionDeepLink.ofAction(entry.storedAction).toUri()),
            )
        }
        return result.take(MAX_SLOTS)
    }

    private fun presetShortcut(
        context: Context,
        preset: LauncherShortcutPreset,
    ): ShortcutInfoCompat =
        when (preset) {
            LauncherShortcutPreset.Search -> shortcut(
                context = context,
                id = ID_SEARCH,
                label = context.getString(R.string.launcher_icon_shortcut_search),
                icon = LunoIcons.Search,
                intent = Intent(context, QuickSearchActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )

            LauncherShortcutPreset.Settings -> shortcut(
                context = context,
                id = ID_SETTINGS,
                label = context.getString(R.string.launcher_icon_shortcut_settings),
                icon = LunoIcons.Settings,
                intent = Intent(context, MainActivity::class.java)
                    .putExtra(EXTRA_OPEN_SETTINGS, true),
            )

            LauncherShortcutPreset.ScreenPick -> shortcut(
                context = context,
                id = ID_SCREEN_PICK,
                label = context.getString(R.string.launcher_icon_shortcut_screen_pick),
                icon = LunoIcons.Screenshot,
                intent = Intent(context, ActionDeepLinkActivity::class.java)
                    .setData(
                        ActionDeepLink
                            .ofAction(StoredAction.of("accessibility.screenPick"))
                            .toUri(),
                    ),
            )
        }

    private fun shortcut(
        context: Context,
        id: String,
        label: String,
        icon: LunoIcon,
        intent: Intent,
    ): ShortcutInfoCompat =
        ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(iconCompat(context, icon))
            // ShortcutService 硬要求 intent 带 action（否则 setDynamicShortcuts 整体失败：
            // "intent's action must be set"）。显式组件 intent 补一个 VIEW 即可。
            .setIntent(if (intent.action != null) intent else intent.setAction(Intent.ACTION_VIEW))
            .build()

    /** 圆底 + 白色单色图标（跟随系统深浅色）：快捷方式图标没有自适应底板，必须自带背景。 */
    private fun iconCompat(
        context: Context,
        icon: LunoIcon,
    ): IconCompat {
        val bitmap = ShortcutIconPainter.draw(context, IconPacks.current(icon))
            ?: return IconCompat.createWithResource(context, R.mipmap.ic_launcher)
        return IconCompat.createWithBitmap(bitmap)
    }
}
