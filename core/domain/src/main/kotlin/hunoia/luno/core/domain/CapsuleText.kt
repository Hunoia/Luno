package hunoia.luno.core.domain

/**
 * 结果胶囊文案的占位符替换（纯函数，容器侧只负责取标签）。
 *
 * 只认两个占位符：`{app}`（前台应用 / 界面名）与 `{screen}`（界面维度）。
 * 未识别的占位符原样保留——用户写坏了大括号不该把整段文案吃掉。
 */
object CapsuleText {
    const val APP = "{app}"
    const val SCREEN = "{screen}"

    fun render(template: String, app: String, screen: String): String = template.replace(APP, app).replace(SCREEN, screen)
}
