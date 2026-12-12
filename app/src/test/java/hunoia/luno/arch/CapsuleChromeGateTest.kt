package hunoia.luno.arch

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 胶囊 chrome 外观门禁（ui-guidelines §4.6「触发球 / 胶囊」）。
 *
 * 胶囊是**窗口 == 内容**的 overlay：平台按窗口边界裁阴影，溢出内容矩形的部分全被剪掉，
 * 层级只能用「底色差」表达，**不得加阴影**；本轮进一步把胶囊自身的描边也去掉
 * （行 1dp / 收起圆 2dp / 形变面 1dp），层级只靠底色与底下应用区分。
 *
 * 判据（结构断言，不判意图）：
 * 1. 胶囊 chrome 的三个文件不得再出现 `Modifier.border` 调用（含拖到底部删除的目标圆）；
 * 2. 被删掉的两个硬编码 alpha 常量（胶囊底色 / 胶囊描边）不得复活；
 * 3. 底色 alpha 必须走 [CapsuleSurface] 的单一入口，不再有各自的字面量；
 * 4. 结果行只显示主要内容：不再有行尾动作胶囊的文案映射，也不画对勾徽标；
 * 5. 应用图标（位图）不垫底色：收起圆不铺底色、形变面在收起态让位；
 * 6. 滚动栈内容按**全部条目**测量：视口只负责裁剪，同屏条数不得把队列里多出来的行压成 0 高。
 *
 * 到达提示动效的 Canvas 描边（描边呼吸 / 扫光）**不是** chrome 描边：
 * 它是用户选的动效形态，画在胶囊轮廓上，由预设参数驱动，不在本门禁范围。
 */
class CapsuleChromeGateTest {

    /** 胶囊 chrome 的绘制文件：收起圆 / 形变面 / 行底色，以及拖到底部删除的目标圆。 */
    private val capsuleChromeFiles =
        setOf(
            "feature/floatball/src/main/java/hunoia/luno/runtime/floatball/BallCapsuleWindow.kt",
            "feature/floatball/src/main/java/hunoia/luno/runtime/floatball/CapsuleRender.kt",
            "feature/floatball/src/main/java/hunoia/luno/runtime/floatball/CapsuleCollapsedCircle.kt",
            "feature/floatball/src/main/java/hunoia/luno/runtime/floatball/CapsuleDismissTargetWindow.kt",
        )

    @Test
    fun `胶囊 chrome 不画描边`() {
        val problems =
            productionFiles
                .filter { it.repoPath() in capsuleChromeFiles }
                .flatMap { file ->
                    file.codeText().lines().mapIndexedNotNull { index, line ->
                        if (".border(" in line) {
                            "${file.repoPath()}:${index + 1} 胶囊 chrome 画了描边；层级只靠底色差（§4.6）"
                        } else {
                            null
                        }
                    }
                }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `胶囊底色与描边的硬编码 alpha 常量已废除`() {
        // 这两个常量是「描边 / 底色各写一套 alpha」的来源；底色 alpha 现在由用户设置驱动。
        val retired = listOf("BubbleBackgroundAlpha", "RowBorderAlpha")
        val problems =
            productionFiles.flatMap { file ->
                file.codeText().lines().mapIndexedNotNull { index, line ->
                    val hit = retired.firstOrNull { it in line }
                    if (hit != null) {
                        "${file.repoPath()}:${index + 1} 复用了已废除的常量 $hit；底色 alpha 走 CapsuleSurface.surfaceAlpha"
                    } else {
                        null
                    }
                }
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `底色 alpha 走单一入口`() {
        // 收起圆 / 行底色 / 形变面三处底色都画在窗口里，必须共用 CapsuleSurface.surfaceAlpha，
        // 否则同一颗胶囊里会出现「圆是实的、行是半透的」。
        val window =
            productionFiles.firstOrNull {
                it.repoPath() == "feature/floatball/src/main/java/hunoia/luno/runtime/floatball/BallCapsuleWindow.kt"
            }
        assertTrue("找不到 BallCapsuleWindow.kt，门禁失效", window != null)
        assertTrue(
            "胶囊三处底色没走 CapsuleSurface.surfaceAlpha（底色 alpha 必须单一来源）",
            "CapsuleSurface.surfaceAlpha(" in window!!.codeText(),
        )
    }

    @Test
    fun `收起圆的应用图标不垫底色`() {
        // 应用图标（位图）自带完整图形：垫底色会在裁切边缘漏出一圈底色。
        // 判据是「铺底色受 ImageBitmap 判定保护」——去掉那个判定就等于又垫回去了。
        val file =
            productionFiles.firstOrNull {
                it.repoPath() == "feature/floatball/src/main/java/hunoia/luno/runtime/floatball/CapsuleCollapsedCircle.kt"
            }
        assertTrue("找不到 CapsuleCollapsedCircle.kt，门禁失效", file != null)
        assertTrue(
            "收起圆必须在应用图标（ImageBitmap）时不铺底色",
            "icon is ImageBitmap" in file!!.codeText(),
        )
    }

    @Test
    fun `应用图标时形变面在收起态不画底色`() {
        // 收起圆不垫底色后，底下那层形变面 Canvas 成了漏色来源：收起态（相位 0）它
        // 仍以全量 alpha 画着底色，从应用图标的透明四角漏出一圈。判据是「形变面的
        // fade 受 ImageBitmap 判定保护」——删掉那个乘法就等于又垫回去了。
        val window =
            productionFiles.firstOrNull {
                it.repoPath() == "feature/floatball/src/main/java/hunoia/luno/runtime/floatball/BallCapsuleWindow.kt"
            }
        assertTrue("找不到 BallCapsuleWindow.kt，门禁失效", window != null)
        assertTrue(
            "形变面必须在应用图标（ImageBitmap）时让收起态的底色让位（fade 乘相位交接系数）",
            "fixedIconState is ImageBitmap" in window!!.codeText(),
        )
    }

    @Test
    fun `结果行只显示主要内容`() {
        // 行尾动作胶囊（复制 / 打开 / 分享文案）与复制成功对勾徽标都已删除：
        // 动作走「点整行 = 主动作」+「长按 = 操作菜单」。
        val render =
            productionFiles.firstOrNull {
                it.repoPath() == "feature/floatball/src/main/java/hunoia/luno/runtime/floatball/CapsuleRender.kt"
            }
        assertTrue("找不到 CapsuleRender.kt，门禁失效", render != null)
        val text = render!!.codeText()
        val problems =
            buildList {
                if ("resultActionLabel" in text) add("CapsuleRender.kt 仍渲染行尾动作胶囊文案（resultActionLabel）")
                if ("LunoIcons.Check" in text) add("CapsuleRender.kt 仍画复制成功对勾徽标（LunoIcons.Check）")
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `滚动栈内容按全部条目测量`() {
        // 视口高 = 同屏条数，内容 = 队列全部条目。Column 在有界高度里按「剩余空间」给子项
        // max，超出的行会被固定行高夹成 0，offset 又只改放置不改测量 —— 滚动就只剩同屏
        // 条数可见。判据：滚动栈的 Column 必须以 unbounded 测量（Top 对齐），视口仍靠
        // clipToBounds 裁剪；删掉 unbounded 等于把队列压回同屏条数。
        val window =
            productionFiles.firstOrNull {
                it.repoPath() == "feature/floatball/src/main/java/hunoia/luno/runtime/floatball/BallCapsuleWindow.kt"
            }
        assertTrue("找不到 BallCapsuleWindow.kt，门禁失效", window != null)
        // 折叠空白：modifier 链换行 / 缩进变化不该让门禁漏检。
        val text = window!!.codeText().replace(Regex("\\s+"), " ")
        val problems =
            buildList {
                if ("wrapContentHeight(align = Alignment.Top, unbounded = true)" !in text) {
                    add("滚动栈 Column 没有以 unbounded 测量（同屏条数会把队列里多出来的行压成 0 高）")
                }
                if ("clipToBounds()" !in text) {
                    add("滚动栈视口没有 clipToBounds（滚动溢出会画到窗口余量外）")
                }
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
