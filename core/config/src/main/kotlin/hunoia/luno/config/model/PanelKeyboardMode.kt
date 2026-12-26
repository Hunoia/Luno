package hunoia.luno.config.model

import androidx.annotation.Keep

/**
 * 面板打开时的键盘行为（每个面板单独设置）。
 *
 * - [Dismiss]：默认。面板窗口获焦，系统收起底层应用的键盘。
 * - [Keep]：面板仍可获焦（返回键照常由面板处理），但不成为输入法目标，
 *   系统键盘保持在后台 / 面板下方，关闭面板后仍保留。
 */
@Keep
enum class PanelKeyboardMode {
    Dismiss,
    Keep,
}
