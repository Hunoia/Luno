package hunoia.luno.ui.shortcut

import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import hunoia.luno.R
import hunoia.luno.action.model.ActionDeepLink
import hunoia.luno.core.domain.StoredAction
import hunoia.luno.quickaccess.QuickSearchActivity
import hunoia.luno.ui.ActionDeepLinkActivity
import hunoia.luno.ui.MainActivity
import hunoia.luno.ui.component.IconRasterizer
import hunoia.luno.ui.icon.IconPacks
import hunoia.luno.ui.icon.LunoIcon
import hunoia.luno.ui.icon.LunoIcons

/**
 * Luno 自己的长按快捷方式：搜索 / 设置 / 识屏。
 *
 * 用动态快捷方式（`ShortcutManagerCompat.setDynamicShortcuts`）而不是静态 `shortcuts.xml`：
 * 静态 XML 不支持 extras，搜索与设置都需要带一次性导航参数。
 * 只在主进程发布；`:service` 进程不需要，避免重复。
 */
object LauncherShortcuts {

    /** 打开设置 tab 的一次性 extra（MainActivity 消费后转 [hunoia.luno.ui.navigation.PendingHomeTab]）。 */
    const val EXTRA_OPEN_SETTINGS = "hunoia.luno.extra.OPEN_SETTINGS"

    private const val ID_SEARCH = "luno.shortcut.search"
    private const val ID_SETTINGS = "luno.shortcut.settings"
    private const val ID_SCREEN_PICK = "luno.shortcut.screen_pick"

    @SuppressLint("ReportShortcutUsage")
    fun publish(
        context: Context,
        enabled: Boolean,
    ) {
        // 两进程都会跑 App.onCreate；只在主进程发布。
        if (Application.getProcessName() != context.packageName) return
        val appContext = context.applicationContext ?: context
        val shortcuts = if (enabled) build(appContext) else emptyList()
        runCatching { ShortcutManagerCompat.setDynamicShortcuts(appContext, shortcuts) }
    }

    private fun build(context: Context): List<ShortcutInfoCompat> =
        listOf(
            shortcut(
                context = context,
                id = ID_SEARCH,
                labelRes = R.string.launcher_icon_shortcut_search,
                icon = LunoIcons.Search,
                intent = Intent(context, QuickSearchActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            ),
            shortcut(
                context = context,
                id = ID_SETTINGS,
                labelRes = R.string.launcher_icon_shortcut_settings,
                icon = LunoIcons.Settings,
                intent = Intent(context, MainActivity::class.java)
                    .putExtra(EXTRA_OPEN_SETTINGS, true),
            ),
            shortcut(
                context = context,
                id = ID_SCREEN_PICK,
                labelRes = R.string.launcher_icon_shortcut_screen_pick,
                icon = LunoIcons.Screenshot,
                intent = Intent(context, ActionDeepLinkActivity::class.java)
                    .setData(
                        ActionDeepLink
                            .ofAction(StoredAction.of("accessibility.screenPick"))
                            .toUri(),
                    ),
            ),
        )

    private fun shortcut(
        context: Context,
        id: String,
        labelRes: Int,
        icon: LunoIcon,
        intent: Intent,
    ): ShortcutInfoCompat {
        val label = context.getString(labelRes)
        return ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(iconCompat(context, icon))
            .setIntent(intent)
            .build()
    }

    /** 深色圆底 + 白色单色图标：快捷方式图标没有自适应底板，必须自己画一层才在任何桌面都可见。 */
    private fun iconCompat(
        context: Context,
        icon: LunoIcon,
    ): IconCompat {
        val size = 192
        val glyph =
            IconRasterizer.vector(
                IconPacks.current(icon),
                sizePx = size,
                color = Color.White.toArgb(),
            )
        if (glyph == null) return IconCompat.createWithResource(context, R.mipmap.ic_launcher)
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF1B1B1F.toInt() }
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        canvas.drawBitmap(glyph, 0f, 0f, null)
        return IconCompat.createWithBitmap(bitmap)
    }
}
