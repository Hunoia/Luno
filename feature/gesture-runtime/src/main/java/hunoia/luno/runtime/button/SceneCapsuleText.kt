package hunoia.luno.runtime.button

import android.content.Context
import hunoia.luno.core.domain.CapsuleText
import hunoia.luno.gesture.R
import hunoia.luno.runtime.core.GestureRuntimeState
/**
 * 场景胶囊文案的占位符渲染（`{app}` / `{screen}`）。
 *
 * 只此一处：Surface 侧的「弹出结果胶囊」与浮球服务侧的「条件胶囊」都走这里，
 * 避免两套标签口径（桌面 / 锁屏 / 熄屏的回落、横竖屏拼接）漂移。
 * [CapsuleText.render] 只做纯替换，这里负责取标签。
 */
object SceneCapsuleText {

    fun render(context: Context, state: GestureRuntimeState?, template: String): String = CapsuleText.render(template, appLabel(context, state), screenLabel(context, state))

    /** `{app}`：前台应用名；桌面 / 锁屏 / 熄屏回落对应界面名。 */
    fun appLabel(context: Context, state: GestureRuntimeState?): String {
        if (state?.isScreenOff == true) return context.getString(R.string.button_visibility_screen_screen_off)
        if (state?.isNowInLockScreenPage == true) return context.getString(R.string.button_visibility_screen_lock)
        val packageName = state?.currentPackageName.orEmpty()
        if (packageName.isBlank() || state?.isInLauncher == true) {
            return context.getString(R.string.button_visibility_screen_launcher)
        }
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }

    /** `{screen}`：熄屏 / 锁屏单独成词；其余按「键盘 · 桌面 · 横竖屏」拼一条。 */
    fun screenLabel(context: Context, state: GestureRuntimeState?): String {
        if (state == null) return context.getString(R.string.button_visibility_screen_unknown)
        if (state.isScreenOff) return context.getString(R.string.button_visibility_screen_screen_off)
        if (state.isNowInLockScreenPage) return context.getString(R.string.button_visibility_screen_lock)
        return buildList {
            if (state.isKeyboardInputActive) add(context.getString(R.string.button_visibility_screen_keyboard))
            if (state.isInLauncher) add(context.getString(R.string.button_visibility_screen_launcher))
            add(
                context.getString(
                    if (state.isLandscape) {
                        R.string.button_visibility_screen_landscape
                    } else {
                        R.string.button_visibility_screen_portrait
                    },
                ),
            )
        }.joinToString(" · ")
    }
}
