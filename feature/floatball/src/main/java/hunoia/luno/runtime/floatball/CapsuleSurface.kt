package hunoia.luno.runtime.floatball

/**
 * 胶囊底色的**不透明度**换算：纯函数，不碰 Compose。
 *
 * 三处底色共用一条系数（收起圆 / 行底色 / 形变面），否则同一颗胶囊里会出现
 * 「圆是实的、行是半透的」这种自相矛盾的画面。
 *
 * **只调底色**：文字 / 图标的 alpha 各自独立（见 `CapsuleRender`），不受这里的系数影响。
 */
internal object CapsuleSurface {

    /**
     * 底色不透明度系数（0..1）：把设置里的百分数换算成系数。
     *
     * 越界值夹取到 0..1（手改数据 / 旧备份都走这里）。
     */
    fun opacityFactor(percent: Int): Float = (percent.coerceIn(0, 100)) / 100f

    /**
     * 底色最终 alpha = 强调色自身 alpha × 不透明度系数。
     *
     * 强调色自带 alpha 时按比例缩放（不覆盖），否则用户选的半透明色会被拉成不透明。
     */
    fun surfaceAlpha(accentAlpha: Float, percent: Int): Float = (accentAlpha * opacityFactor(percent)).coerceIn(0f, 1f)
}
