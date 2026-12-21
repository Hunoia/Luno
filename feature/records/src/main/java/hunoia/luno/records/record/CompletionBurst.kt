package hunoia.luno.records.record

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** 粒子数（热烈版）。 */
private const val BurstParticleCount = 20

/** 扩散环层数。 */
private const val BurstRingCount = 2

/**
 * 打卡完成的粒子扩散（热烈版）：20 个粒子（圆点 + 矩形彩带）+ 2 圈扩散环 + 勾选弹跳，
 * 颜色取记录项色与主题三色。纯装饰：不拦截触摸、不影响布局，`progress.value` 只在绘制期读取
 * （逐帧重绘不重组）。触发与结束由宿主 [EntryCheckDial] 控制。
 */
@Composable
internal fun CompletionBurst(
    progress: Animatable<Float, AnimationVector1D>,
    colors: List<Color>,
    modifier: Modifier = Modifier,
) {
    val particles = remember(colors) { buildBurstParticles() }
    Canvas(modifier = modifier) {
        val p = progress.value
        if (p <= 0f || p >= 1f || colors.isEmpty()) return@Canvas
        val center = Offset(size.width / 2f, size.height / 2f)
        val maxRadius = size.minDimension * 0.95f
        // easeOutQuad：起步快、尾巴收，符合「爆开」的观感。
        val eased = 1f - (1f - p) * (1f - p)

        for (ring in 0 until BurstRingCount) {
            val ringProgress = (p - ring * 0.12f).coerceIn(0f, 1f)
            if (ringProgress <= 0f) continue
            drawCircle(
                color = colors[ring % colors.size].copy(alpha = (1f - ringProgress) * 0.45f),
                radius = size.minDimension * (0.4f + 0.9f * ringProgress),
                center = center,
                style = Stroke(width = size.minDimension * 0.05f * (1f - ringProgress) + 0.5f),
            )
        }

        particles.forEach { particle ->
            val distance = maxRadius * particle.speed * eased
            val pos = Offset(
                x = center.x + cos(particle.angle) * distance,
                y = center.y + sin(particle.angle) * distance + particle.gravity * maxRadius * p * p,
            )
            val alpha = (1f - p).coerceIn(0f, 1f) * particle.alpha
            val base = colors[particle.colorIndex % colors.size]
            val color = base.copy(alpha = base.alpha * alpha)
            if (particle.ribbon) {
                rotate(degrees = particle.spin * p, pivot = pos) {
                    drawRect(
                        color = color,
                        topLeft = Offset(pos.x - particle.size, pos.y - particle.size * 0.4f),
                        size = Size(particle.size * 2f, particle.size * 0.8f),
                    )
                }
            } else {
                drawCircle(
                    color = color,
                    radius = particle.size * (1f - 0.4f * p),
                    center = pos,
                )
            }
        }
    }
}

private class BurstParticle(
    val angle: Float,
    val speed: Float,
    val size: Float,
    val colorIndex: Int,
    val ribbon: Boolean,
    val spin: Float,
    val gravity: Float,
    val alpha: Float,
)

/** 固定种子：同一次爆发的分布可复现，不因重组抖动。 */
private fun buildBurstParticles(): List<BurstParticle> {
    val random = Random(0x5EED)
    return (0 until BurstParticleCount).map { index ->
        val baseAngle = (index.toFloat() / BurstParticleCount) * 2f * PI.toFloat()
        BurstParticle(
            angle = baseAngle + (random.nextFloat() - 0.5f) * 0.6f,
            speed = 0.55f + random.nextFloat() * 0.45f,
            size = 4f + random.nextFloat() * 5f,
            colorIndex = index,
            ribbon = index % 3 == 0,
            spin = (if (random.nextBoolean()) 1f else -1f) * (120f + random.nextFloat() * 240f),
            gravity = 0.12f + random.nextFloat() * 0.2f,
            alpha = 0.7f + random.nextFloat() * 0.3f,
        )
    }
}
