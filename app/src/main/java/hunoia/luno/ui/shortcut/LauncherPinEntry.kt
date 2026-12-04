package hunoia.luno.ui.shortcut

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import hunoia.luno.R
import hunoia.luno.bridge.system.AppIconPacks
import hunoia.luno.config.model.appearance.LauncherPinSettings
import hunoia.luno.core.LunoLog
import hunoia.luno.ui.MainActivity
import hunoia.luno.ui.icon.LunoIcons
import hunoia.luno.ui.icon.toIconBitmap

/**
 * 自定义桌面入口（pin 快捷方式）：alias 矩阵之外的图标与任意名称。
 *
 * pin 必须由用户手势发起（[requestPin]，系统弹确认框）；建好之后配置是事实源，
 * 改名 / 换图经 [applyUpdate] 静默 `updateShortcuts`，删除配置时移除快捷方式。
 * 图标取已安装图标包里的 drawable（与「应用图标包」同一只读口），包被卸载或取不到
 * 时回退深色圆底 + Mark 位图。不修改系统桌面里其他 App 的图标。
 */
object LauncherPinEntry {

    private const val LOG_TAG = "LauncherPinEntry"
    private const val SHORTCUT_ID = "luno.pin_entry"
    private const val ICON_SIZE_PX = 192

    fun buildInfo(
        context: Context,
        pin: LauncherPinSettings,
    ): ShortcutInfoCompat {
        val label = pin.name.ifBlank { "Luno" }
        return ShortcutInfoCompat.Builder(context, SHORTCUT_ID)
            .setShortLabel(label)
            .setLongLabel(label)
            .setIcon(iconCompat(context, pin))
            .setIntent(
                Intent(context, MainActivity::class.java)
                    .setAction(Intent.ACTION_VIEW)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            .build()
    }

    /** 发起系统 pin 确认；返回 false = 当前系统 / 权限不允许发起（调用方提示用户）。 */
    fun requestPin(
        context: Context,
        pin: LauncherPinSettings,
    ): Boolean {
        val info = buildInfo(context, pin)
        return runCatching { ShortcutManagerCompat.requestPinShortcut(context, info, null) }
            .onFailure { LunoLog.w(LOG_TAG, "requestPinShortcut failed: ${it.message}") }
            .isSuccess
    }

    /**
     * 配置 → 已钉入口的静默对齐：改名 / 换图走 `updateShortcuts`（未钉过则系统拒绝，
     * 静默——首次创建必须经 [requestPin] 的用户确认）；配置删除时移除快捷方式。
     */
    fun applyUpdate(
        context: Context,
        pin: LauncherPinSettings?,
    ) {
        if (pin == null) {
            runCatching { ShortcutManagerCompat.removeLongLivedShortcuts(context, listOf(SHORTCUT_ID)) }
                .onFailure { LunoLog.w(LOG_TAG, "remove pinned entry failed: ${it.message}") }
            return
        }
        val info = buildInfo(context, pin)
        runCatching { ShortcutManagerCompat.updateShortcuts(context, listOf(info)) }
            .onFailure { LunoLog.d(LOG_TAG, "update pinned entry skipped (not pinned yet): ${it.message}") }
    }

    private fun iconCompat(
        context: Context,
        pin: LauncherPinSettings,
    ): IconCompat {
        val pack = pin.packPackage
        val drawableName = pin.drawableName
        if (pack != null && drawableName != null) {
            val drawable = AppIconPacks.drawable(context, pack, drawableName)
            val bitmap = drawable?.toIconBitmap(ICON_SIZE_PX)?.asAndroidBitmap()
            if (bitmap != null) return IconCompat.createWithBitmap(bitmap)
            // 包被卸载 / drawable 失效：回退默认标记（与图标包覆盖回退规则一致）。
        }
        return fallbackIcon(context)
    }

    /** 圆底 + 白色 Mark（跟随系统深浅色，与长按快捷方式同一画法），任何桌面都可见。 */
    private fun fallbackIcon(context: Context): IconCompat {
        val bitmap = ShortcutIconPainter.draw(context, LunoIcons.Mark)
            ?: return IconCompat.createWithResource(context, R.mipmap.ic_launcher)
        return IconCompat.createWithBitmap(bitmap)
    }
}
