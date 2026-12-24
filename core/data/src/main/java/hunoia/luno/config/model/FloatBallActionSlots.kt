package hunoia.luno.config.model.data

import hunoia.luno.config.model.FloatBallSettings
import hunoia.luno.core.domain.StoredAction

/**
 * 悬浮球的全部动作槽：单击 / 长按 / 拖入判定区松手。
 *
 * 引用统计（LibraryReferences / PanelReferences）与清理（LibraryCleaner / PanelCleaner）
 * 必须共用这一份枚举，避免只处理 tapAction 而漏掉其它槽留下悬空引用。
 */
fun FloatBallSettings.actionSlots(): List<StoredAction?> = listOf(tapAction, longPressAction, dropAction)
