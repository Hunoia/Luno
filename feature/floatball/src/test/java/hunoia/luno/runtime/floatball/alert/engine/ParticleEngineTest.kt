package hunoia.luno.runtime.floatball.alert.engine

import hunoia.luno.config.model.alert.ParticleArea
import hunoia.luno.config.model.alert.ParticleDirection
import hunoia.luno.config.model.alert.ParticleEmitter
import hunoia.luno.config.model.alert.ParticleFreeMotion
import hunoia.luno.config.model.alert.ParticleMotion
import hunoia.luno.config.model.alert.ParticlePath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/**
 * 粒子引擎的物理口径：重力加速、阻力终端速度、风向、轨道/螺旋、反弹、路径端点与可复现性。
 * 这些都是纯函数，调参回归先在这里卡住，再上真机看观感。
 */
class ParticleEngineTest {

    private val frame = ParticleFrame(aspect = 0.5f)
    private val anchor = NormPoint(0.25f, 0.5f)

    private fun state(x: Float, y: Float, vx: Float = 0f, vy: Float = 0f, life: Float = 1f) = ParticleState(
        x = x, y = y, vx = vx, vy = vy, age = 0f, life = life,
        delay = 0f, spinDeg = 0f, phase = 0f, seed = 7,
    )

    private fun step(state: ParticleState, motion: ParticleMotion, seconds: Float, frames: Int = 30): ParticleState {
        var s = state
        val dt = seconds / frames
        repeat(frames) { s = advanceParticle(s, dt, motion, frame, anchor) }
        return s
    }

    @Test
    fun `gravity pulls particles down`() {
        val start = state(0.2f, 0.1f)
        val end = step(start, ParticleMotion(free = ParticleFreeMotion(gravity = 1f, drag = 0f, sway = 0f)), seconds = 0.5f)
        assertTrue("应向下移动", end.y > start.y)
        assertTrue("速度应向下", end.vy > 0f)
        assertEquals(0.2f, end.x, 0.02f)
    }

    @Test
    fun `drag reduces terminal speed`() {
        val motionFree = ParticleMotion(free = ParticleFreeMotion(gravity = 1f, drag = 0f, sway = 0f))
        val motionDrag = ParticleMotion(free = ParticleFreeMotion(gravity = 1f, drag = 0.6f, sway = 0f))
        val a = step(state(0.25f, 0.2f), motionFree, seconds = 0.8f)
        val b = step(state(0.25f, 0.2f), motionDrag, seconds = 0.8f)
        assertTrue("有阻力时速度更小", b.vy < a.vy)
        assertTrue("终端速度为正", terminalVelocity(1f, 0.6f) > 0f)
    }

    @Test
    fun `wind pushes horizontally in both directions`() {
        val right = step(state(0.25f, 0.5f), ParticleMotion(free = ParticleFreeMotion(gravity = 0f, sway = 0f, wind = 0.8f)), 0.5f)
        val left = step(state(0.25f, 0.5f), ParticleMotion(free = ParticleFreeMotion(gravity = 0f, sway = 0f, wind = -0.8f)), 0.5f)
        assertTrue("正风向右", right.x > 0.25f)
        assertTrue("负风向左", left.x < 0.25f)
    }

    @Test
    fun `orbit keeps radius and spiral pulls inward`() {
        val start = state(0.45f, 0.5f)
        val orbit = step(
            start,
            ParticleMotion(free = ParticleFreeMotion(gravity = 0f, drag = 0f, sway = 0f, orbit = 1f)),
            seconds = 0.4f,
        )
        val radiusOrbit = hypot(orbit.x - anchor.x, orbit.y - anchor.y)
        assertEquals(0.2f, radiusOrbit, 0.03f)

        val spiral = step(
            start,
            ParticleMotion(free = ParticleFreeMotion(gravity = 0f, drag = 0f, sway = 0f, spiral = 1f)),
            seconds = 0.6f,
        )
        val radiusSpiral = hypot(spiral.x - anchor.x, spiral.y - anchor.y)
        assertTrue("螺旋应向锚点收拢", radiusSpiral < 0.2f)
    }

    @Test
    fun `bounce keeps particle inside the frame and flips velocity`() {
        val start = state(0.25f, 0.98f, vy = 1.2f)
        val end = step(
            start,
            ParticleMotion(free = ParticleFreeMotion(gravity = 1f, drag = 0f, sway = 0f, bounce = 0.6f)),
            seconds = 0.3f,
            frames = 12,
        )
        assertTrue("不出下边界", end.y <= 1.001f)
        assertTrue("反弹后向上", end.vy < 0f)
        assertTrue("不出左右边界", end.x in -0.001f..frame.aspect + 0.001f)
    }

    @Test
    fun `path evaluation hits start and end points`() {
        val start = NormPoint(0.2f, 0.1f)
        val dir = NormPoint(0f, 1f)
        listOf(ParticlePath.Bezier, ParticlePath.Arc, ParticlePath.Sine, ParticlePath.ZigZag)
            .forEach { path ->
                val begin = pathPosition(path, 0f, start, dir, travel = 0.6f, aspect = frame.aspect)
                assertEquals("$path 起点 x", start.x, begin.x, 0.001f)
                assertEquals("$path 起点 y", start.y, begin.y, 0.001f)
                val end = pathPosition(path, 1f, start, dir, travel = 0.6f, aspect = frame.aspect)
                assertTrue("$path 终点应向下移动", end.y > start.y)
            }
    }

    @Test
    fun `path travel follows speed so the speed knob is not dead`() {
        val start = NormPoint(0.2f, 0.1f)
        val dir = NormPoint(0f, 1f)
        val slow = pathPosition(ParticlePath.Sine, 1f, start, dir, travel = 0.3f, aspect = 0.5f)
        val fast = pathPosition(ParticlePath.Sine, 1f, start, dir, travel = 0.9f, aspect = 0.5f)
        assertEquals(start.y + 0.3f, slow.y, 0.001f)
        assertEquals(start.y + 0.9f, fast.y, 0.001f)
    }

    @Test
    fun `path direction flips vertical travel for sine`() {
        val start = NormPoint(0.2f, 0.5f)
        val down = pathPosition(ParticlePath.Sine, 1f, start, NormPoint(0f, 1f), 0.4f, 0.5f)
        val up = pathPosition(ParticlePath.Sine, 1f, start, NormPoint(0f, -1f), 0.4f, 0.5f)
        assertTrue("向下路径向下", down.y > start.y)
        assertTrue("向上路径向上", up.y < start.y)
    }

    @Test
    fun `bounce does not trap particles spawned below the screen`() {
        // 底部喷泉回归：出生点 y = 1.06（屏外）+ bounce 不能把粒子钉在底边。
        var s = state(0.25f, 1.06f, vy = -2.2f)
        val motion = ParticleMotion(free = ParticleFreeMotion(gravity = 2f, drag = 0.2f, sway = 0f, bounce = 0.2f))
        repeat(24) { s = advanceParticle(s, 1f / 60f, motion, frame, anchor) }
        assertTrue("应抬进屏幕", s.y < 1f)
        assertTrue("仍在向上", s.vy < 0f)
        assertTrue("不应被夹在底边", s.y < 0.98f)
    }

    @Test
    fun `noise is deterministic and seed dependent`() {
        assertEquals(noise01(7, 0.3f), noise01(7, 0.3f), 1e-6f)
        assertTrue(noise01(7, 0.3f) in 0f..1f)
        assertTrue(abs(noise01(7, 0.3f) - noise01(8, 0.3f)) > 1e-4f)
    }

    @Test
    fun `spawner follows emitters and anchors`() {
        val top = spawnParticle(
            ParticleEmitter(area = ParticleArea.TopEdge, count = 1),
            frame,
            anchor = null,
            random = Random(1),
        )
        assertTrue("顶缘初始在屏幕上方", top.y < 0f)

        val point = spawnParticle(
            ParticleEmitter(area = ParticleArea.Point, count = 1, spreadDeg = 0f),
            frame,
            anchor = anchor,
            random = Random(1),
        )
        assertEquals(anchor.x, point.x, 0.001f)
        assertEquals(anchor.y, point.y, 0.001f)
    }

    @Test
    fun `same seed produces the same spawn`() {
        val a = spawnParticle(ParticleEmitter(count = 1), frame, null, Random(42))
        val b = spawnParticle(ParticleEmitter(count = 1), frame, null, Random(42))
        assertEquals(a, b)
    }

    @Test
    fun `tilt scale stays visible`() {
        assertEquals(1f, tiltScale(0f), 0.001f)
        assertEquals(1f, tiltScale(180f), 0.001f)
        assertTrue(tiltScale(90f) >= 0.15f)
        assertTrue(tiltScale(270f) >= 0.15f)
    }

    @Test
    fun `inward direction points at the screen center`() {
        val p = spawnParticle(
            ParticleEmitter(
                area = ParticleArea.EdgePerimeter,
                direction = ParticleDirection.Inward,
                spreadDeg = 0f,
                speed = 1f,
                speedJitter = 0f,
            ),
            frame,
            anchor = null,
            random = Random(2),
            origin = NormPoint(0.25f, 0f),
            center = NormPoint(0.25f, 0.5f),
        )
        assertTrue("从顶缘向内应向下", p.vy > 0.5f)
        assertEquals(0f, p.vx, 0.05f)
    }

    @Test
    fun `radial direction ignores the spread and covers all quadrants`() {
        val random = Random(9)
        val vx = mutableListOf<Float>()
        val vy = mutableListOf<Float>()
        repeat(40) {
            val p = spawnParticle(
                ParticleEmitter(
                    area = ParticleArea.Point,
                    direction = ParticleDirection.Radial,
                    spreadDeg = 0f,
                    speed = 1f,
                    speedJitter = 0f,
                ),
                frame,
                anchor = NormPoint(0.25f, 0.5f),
                random = random,
                origin = NormPoint(0.25f, 0.5f),
            )
            vx += p.vx
            vy += p.vy
        }
        assertTrue("应有向右", vx.any { it > 0.3f })
        assertTrue("应有向左", vx.any { it < -0.3f })
        assertTrue("应有向下", vy.any { it > 0.3f })
        assertTrue("应有向上", vy.any { it < -0.3f })
    }

    @Test
    fun `explicit origin overrides the emitter area`() {
        val p = spawnParticle(
            ParticleEmitter(area = ParticleArea.TopEdge, count = 1),
            frame,
            anchor = null,
            random = Random(3),
            origin = NormPoint(0.1f, 0.2f),
        )
        assertEquals(0.1f, p.x, 0.001f)
        assertEquals(0.2f, p.y, 0.001f)
    }

    @Test
    fun `tilt alone advances the flip phase`() {
        val start = state(0.2f, 0.5f)
        val end = step(
            start,
            ParticleMotion(free = ParticleFreeMotion(gravity = 0f, drag = 0f, sway = 0f), spin = 0f, tilt = 1f),
            seconds = 0.2f,
        )
        assertTrue("tilt 打开时 spinDeg 应推进", end.spinDeg > 1f)
    }
}
