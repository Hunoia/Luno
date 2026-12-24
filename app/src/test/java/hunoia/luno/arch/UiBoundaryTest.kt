package hunoia.luno.arch

import com.lemonappdev.konsist.api.declaration.KoFileDeclaration
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * UI 边界门禁：页面只读 domain 门面，不直接触达配置存储、运行态实现或 `:service` 客户端。
 *
 * 允许的 config 包只剩纯契约 / 结果类型（如 `config.backup.RestorePrecheckResult`）；
 * 一旦页面重新 import `ConfigProvider`、`runtime.*`、`service.*`，这里直接失败。
 */
class UiBoundaryTest {
    private val uiRoot = "app/src/main/java/hunoia/luno/ui/"

    private val forbiddenImportPrefixes =
        listOf(
            "hunoia.luno.config.ConfigProvider",
            "hunoia.luno.config.store",
            "hunoia.luno.config.repository",
            "hunoia.luno.runtime",
            "hunoia.luno.service",
        )

    private val uiFiles get() = productionFiles.filter { it.repoPath().startsWith(uiRoot) }

    private val durationCallPattern =
        Regex("""\b(?:tween|setDuration|postDelayed)\s*\(""")

    private val durationValuePattern = Regex("""\bdurationMillis\s*=""")

    private val integerLiteral = Regex("""(?<![\w.$])\d[\d_]*(?:\.\d+)?[fFLdD]?\b""")

    @Test
    fun `no bare duration literals in ui code`() {
        // 判断的是「时长实参里有没有数字字面量」，不是「这一行长什么样」：
        // `durationMillis = if (…) 240 else 140`、跨行 `postDelayed(…, 40L)` 都要拦住。
        val problems =
            productionFiles
                .filter(::isUiCode)
                .flatMap { file ->
                    val code = stripComments(file.text)
                    durationArguments(code).mapNotNull { (index, argument) ->
                        if (integerLiteral.containsMatchIn(argument)) {
                            "${file.repoPath()}:${code.take(index).count { it == '\n' } + 1} 使用了裸时长数字（走 Motion 家族 spec / token）"
                        } else {
                            null
                        }
                    }
                }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** 时长实参文本（起始下标 + 内容）：调用取参数表，`durationMillis =` 取右值表达式。 */
    private fun durationArguments(code: String): List<Pair<Int, String>> {
        val arguments = mutableListOf<Pair<Int, String>>()
        for (match in durationCallPattern.findAll(code)) {
            val open = code.indexOf('(', match.range.first)
            val parts = callArguments(code, open)
            // `postDelayed` 的时长是最后一个实参（前面可能是 lambda / Runnable，内部数字不算）。
            val start = if (match.value.startsWith("postDelayed")) parts.lastOrNull() else parts.firstOrNull()
            if (start != null) arguments += match.range.first to start
        }
        for (match in durationValuePattern.findAll(code)) {
            arguments += match.range.first to valueUntilDelimiter(code, match.range.last + 1)
        }
        return arguments
    }

    /** 从 `(` 起按括号层级切参数；字符串 / 字符字面量里的括号不算。 */
    private fun callArguments(
        code: String,
        open: Int,
    ): List<String> {
        val parts = mutableListOf<String>()
        var depth = 0
        var start = open + 1
        var index = open
        while (index < code.length) {
            when (code[index]) {
                '"' -> index = skipQuoted(code, index, '"')

                '\'' -> index = skipQuoted(code, index, '\'')

                '(' -> depth++

                ')' -> {
                    depth--
                    if (depth == 0) return parts + code.substring(start, index)
                }

                ',' -> if (depth == 1) {
                    parts += code.substring(start, index)
                    start = index + 1
                }
            }
            index++
        }
        return parts
    }

    /** 右值表达式：到顶层 `,` / `)` / 换行为止。 */
    private fun valueUntilDelimiter(
        code: String,
        from: Int,
    ): String {
        var depth = 0
        var index = from
        while (index < code.length) {
            when (code[index]) {
                '"' -> index = skipQuoted(code, index, '"')
                '\'' -> index = skipQuoted(code, index, '\'')
                '(' -> depth++
                ')' -> if (depth == 0) return code.substring(from, index) else depth--
                ',', '\n' -> if (depth == 0) return code.substring(from, index)
            }
            index++
        }
        return code.substring(from)
    }

    /** 跳过字符串 / 字符字面量，返回结束引号之后的下标。 */
    private fun skipQuoted(
        code: String,
        start: Int,
        quote: Char,
    ): Int {
        var index = start + 1
        while (index < code.length) {
            when (code[index]) {
                '\\' -> index++
                quote -> return index
            }
            index++
        }
        return index
    }

    /** 去掉行注释与块注释（保留换行，行号不漂移）。 */
    private fun stripComments(code: String): String {
        val out = StringBuilder(code.length)
        var index = 0
        while (index < code.length) {
            when {
                code.startsWith("//", index) -> {
                    while (index < code.length && code[index] != '\n') index++
                }

                code.startsWith("/*", index) -> {
                    val end = code.indexOf("*/", index + 2).let { if (it < 0) code.length else it + 2 }
                    out.append(code.substring(index, end).replace(Regex("[^\n]"), " "))
                    index = end
                }

                code[index] == '"' -> {
                    val end = skipQuoted(code, index, '"') + 1
                    out.append(code, index, end.coerceAtMost(code.length))
                    index = end
                }

                code[index] == '\'' -> {
                    val end = skipQuoted(code, index, '\'') + 1
                    out.append(code, index, end.coerceAtMost(code.length))
                    index = end
                }

                else -> {
                    out.append(code[index])
                    index++
                }
            }
        }
        return out.toString()
    }

    @Test
    fun `no legacy Anim tokens`() {
        // 动效时长统一由 MotionFamily 承载；`Anim*` 语义 token 已删除，残留会绕过档位。
        val pattern = Regex("""\bAnim[A-Z][A-Za-z0-9]*""")
        val problems =
            productionFiles
                .filter(::isUiCode)
                .flatMap { file ->
                    file.text.lines().mapIndexedNotNull { index, line ->
                        val code = line.substringBefore("//")
                        if (pattern.containsMatchIn(code)) {
                            "${file.repoPath()}:${index + 1} 残留 Anim* 动效 token"
                        } else {
                            null
                        }
                    }
                }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `ui does not reach into storage runtime or service`() {
        assertTrue("缺少 UI 目录：$uiRoot", uiFiles.isNotEmpty())

        val problems =
            uiFiles.flatMap { file ->
                file.imports
                    .map { it.name }
                    .filter { name -> forbiddenImportPrefixes.any { matchesImport(name, it) } }
                    .map { name -> "${file.repoPath()} 引用了 $name" }
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `feature ui does not reach into storage service or shizuku`() {
        // app/ui 之外，feature 里的页面 / ViewModel 同样只读 domain 门面：
        // 不直接 import ConfigProvider / config store/repository / service / ShizukuManager。
        // 运行时实现包（`.../runtime/` 下的浮层 / 窗口组合）不属于页面层，不在此范围。
        val featureUiFiles =
            productionFiles.filter { file ->
                val path = file.repoPath()
                path.startsWith("feature/") &&
                    "/src/main/java/" in path &&
                    "/runtime/" !in path &&
                    (file.text.contains("@Composable") || file.text.contains("UdfViewModel"))
            }
        assertTrue("缺少 feature UI 文件，扫描范围可能失效", featureUiFiles.isNotEmpty())
        val featureForbidden =
            listOf(
                "hunoia.luno.config.ConfigProvider",
                "hunoia.luno.config.store",
                "hunoia.luno.config.repository",
                "hunoia.luno.service",
                "hunoia.luno.shizuku.ShizukuManager",
            )
        val problems =
            featureUiFiles.flatMap { file ->
                file.imports
                    .map { it.name }
                    .filter { name -> featureForbidden.any { matchesImport(name, it) } }
                    .map { name -> "${file.repoPath()} 引用了 $name（页面走 domain 门面）" }
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `ui design 不依赖持久化层`() {
        // :ui:design 只依赖 common / domain / bridge。持久化层的类型不许渗进组件库——按「类型声明在哪个模块」判定，
        // 而不是按包前缀：`hunoia.luno.config.model` 同时横跨 :core:domain 与 :core:data，按前缀会漏。
        val designFiles = productionFiles.filter { it.repoPath().startsWith("ui/design/src/main/") }
        assertTrue("缺少 ui:design 源码，Konsist scope 解析失败", designFiles.isNotEmpty())
        val allowedRoots = listOf("core/common/", "core/domain/", "core/config/", "core/bridge/", "core/extension/", "ui/design/")
        val declaration = Regex("""^\s*(?:(?:public|internal|private|data|sealed|abstract|open|enum|value|inline|annotation|suspend|const|operator|infix|tailrec|external)\s+)*(?:fun\s+interface|class|object|interface|fun|val|var|typealias)\s+(?:<[^>]+>\s*)?([\w.]+)""", RegexOption.MULTILINE)
        val visibleNames =
            productionFiles.filter { f -> allowedRoots.any { f.repoPath().startsWith(it) } }
                .flatMap { f -> declaration.findAll(f.codeText()).map { it.groupValues[1].substringAfterLast('.') } }
                .toSet()
        val storagePrefixes = listOf("hunoia.luno.config.store", "hunoia.luno.config.repository", "hunoia.luno.core.backup", "hunoia.luno.core.data", "hunoia.luno.clipboard")
        val problems =
            designFiles.flatMap { file ->
                val text = file.codeText()
                // 正文里的全限定引用（不走 import）同样按声明位置判定；只查已知跨模块的包根
                val configModelRefs =
                    Regex("""\bhunoia\.luno\.config\.model\.(\w+)""").findAll(text).map { "hunoia.luno.config.model.${it.groupValues[1]}" }.toList()
                val leaked =
                    storagePrefixes.filter { "$it." in text }.map { "$it.*" } +
                        (file.imports.map { it.name }.filter { it.startsWith("hunoia.luno.") } + configModelRefs)
                            .map { it.substringAfterLast('.') }
                            .filter { it !in setOf("R", "BuildConfig") && it !in visibleNames }
                leaked.distinct().map { "${file.repoPath()} 引用了 $it（不在 ui:design 可见模块中声明）" }
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `system animation scale is not applied twice`() {
        // Compose 的 Recomposer 已把系统动画时长缩放注入 MotionDurationScale，tween/spring
        // 会自动跟随；生产代码再读一次设置手乘就是双乘（0.5x 下时长变 1/4）。
        val problems =
            productionFiles.flatMap { file ->
                file.text.lines().mapIndexedNotNull { index, line ->
                    val code = line.substringBefore("//")
                    if ("ANIMATOR_DURATION_SCALE" in code) {
                        "${file.repoPath()}:${index + 1} 手读系统动画缩放会与 Compose 双乘"
                    } else {
                        null
                    }
                }
            }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `theme 不开启平台窗口 dim`() {
        // 平台 dim 不跟退场动画：退场结束、窗口移除那一帧背景会一下子变亮（「关窗最后卡一下」）。
        // 遮罩统一由 `DialogScrim` 画（ui-guidelines §4.4），透明弹窗主题必须 backgroundDimEnabled=false。
        val pattern = Regex("""backgroundDimEnabled"\s*>\s*true""")
        val values = resValuesXml()
        assertTrue(
            "没扫到 res/values XML，路径基准可能变了：${File("..").absolutePath}",
            values.any { it.name == "themes.xml" },
        )
        val offenders =
            values
                .filter { pattern.containsMatchIn(it.readText()) }
                .map { it.path }
                .toList()
        assertTrue(
            offenders.joinToString("\n", postfix = " 开了平台窗口 dim：改由 DialogScrim 画遮罩"),
            offenders.isEmpty(),
        )
    }

    @Test
    fun `ui 不自建 M3 AlertDialog`() {
        // 默认居中 AlertDialog 走平台窗口与窗口 dim，不跟 AnchoredDialog 的遮罩 / 退场动画
        // （ui-guidelines §4.4）：统一走 AnchoredDialog / ConfirmDialog / LunoSheet。
        val problems =
            productionFiles
                .filter(::isUiCode)
                .flatMap { file ->
                    m3References(file, listOf("androidx.compose.material3.AlertDialog"))
                        .map { "${file.repoPath()} 直接引用 M3 AlertDialog" }
                }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `下拉菜单只在 ui design 封装里实现`() {
        // 所有下拉 / 长按菜单走 LunoDropdownMenu / LunoDropdownMenuItem（ui-guidelines §4.4.1）：
        // 按下即开 + carry 滑选由自绘 Popup 实现，M3 菜单（抬起才选中、窗口收不到滑出后的 MOVE）
        // 在任何模块都不再允许——包括 ui:design 自己，防止有人绕回去。
        val forbidden =
            setOf(
                "androidx.compose.material3.DropdownMenu",
                "androidx.compose.material3.DropdownMenuItem",
                "androidx.compose.material3.CheckableDropdownMenuItem",
            )
        val problems =
            productionFiles
                .flatMap { file ->
                    m3References(file, forbidden)
                        .map {
                            "${file.repoPath()} 直接引用 M3 菜单组件（走 LunoDropdownMenu / LunoDropdownMenuItem）"
                        }
                }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `底部弹层只在 ui design 封装里实现`() {
        // 所有底部弹层走 LunoSheet（ui-guidelines §4.4）：M3 弹层只有 Hidden / Expanded
        // 两个锚点，做不出「medium → large」两段式与浮卡；直接引 M3 会绕开停靠点 / 遮罩 /
        // 滚动优先的契约。
        val forbidden =
            setOf(
                "androidx.compose.material3.ModalBottomSheet",
                "androidx.compose.material3.BottomSheet",
                "androidx.compose.material3.BottomSheetScaffold",
                "androidx.compose.material3.BottomSheetDefaults",
                "androidx.compose.material3.SheetState",
                "androidx.compose.material3.SheetValue",
                "androidx.compose.material3.rememberModalBottomSheetState",
                "androidx.compose.material3.rememberBottomSheetState",
            )
        val problems =
            productionFiles
                .flatMap { file ->
                    m3References(file, forbidden)
                        .map {
                            "${file.repoPath()} 直接引用 M3 弹层组件（走 LunoSheet）"
                        }
                }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `加载与进度指示器只在 ui design 封装里实现`() {
        // 所有加载 / 进度指示器走 LunoLoadingIndicator / LunoLinearProgress（ui-guidelines §4.5）：
        // 页面 / feature 直接引 M3 指示器会又出现「一处圆环、一处波浪」。实验性的
        // LoadingIndicator / MaterialShapes 也只允许在 ui design 出现（UiBoundaryTest 拦截泄漏）。
        val designRoot = "ui/design/src/main/java/"
        val forbidden =
            setOf(
                "androidx.compose.material3.CircularProgressIndicator",
                "androidx.compose.material3.LinearProgressIndicator",
                "androidx.compose.material3.CircularWavyProgressIndicator",
                "androidx.compose.material3.LinearWavyProgressIndicator",
                "androidx.compose.material3.LoadingIndicator",
                "androidx.compose.material3.ContainedLoadingIndicator",
                "androidx.compose.material3.MaterialShapes",
            )
        val problems =
            productionFiles
                .filterNot { it.repoPath().startsWith(designRoot) }
                .flatMap { file ->
                    m3References(file, forbidden)
                        .map { "${file.repoPath()} 直接引用 M3 指示器 / 实验组件（走 LunoLoadingIndicator / LunoLinearProgress）" }
                }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `滑杆手势只在 ui design 封装里实现`() { // 所有滑杆必须走 LunoSlider：只认横向拖动、点按不跳值、纵向交给父级滚动
        // （ui-guidelines §4.10）。页面直接引 M3 Slider 会绕过这层手势。
        // 设计系统内部可以组合 M3 Slider（如颜色滑块），页面 / feature 不得绕过封装。
        val designRoot = "ui/design/src/main/java/"
        val problems =
            productionFiles
                .filterNot { it.repoPath().startsWith(designRoot) }
                .flatMap { file ->
                    m3References(file, listOf("androidx.compose.material3.Slider"))
                        .map { "${file.repoPath()} 直接引用 M3 Slider" }
                }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `配置流的首帧兜底必须是真实值`() {
        // ui-guidelines §3.2-6 / architecture §8.4：`collectAsState(initial = XxxSettings())` 会先渲染一帧空默认，
        // 冷 Flow 下是真实可见的错误状态；必须用域门面的 latest*() 快照。
        val emptyDefault = Regex("""initial(?:Value)?\s*=\s*[A-Z]\w*(?:Settings|Config)\(\)""")
        val problems =
            productionFiles
                .flatMap { file ->
                    file.text.lines().mapIndexedNotNull { index, line ->
                        if (emptyDefault.containsMatchIn(line)) "${file.repoPath()}:${index + 1} 用空默认值做首帧兜底" else null
                    }
                }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun `Luno 前缀组件只在 ui design 声明`() {
        // `Luno*` 是设计系统组件的命名空间；别处声明同前缀的 Composable 会被误认为设计组件并绕过单一实现。
        // 只看「名字本身以 Luno 开头」的声明；`fun LunoGroupScope.xxx()` 是设计组件接收者的扩展，不算。
        val designRoot = "ui/design/src/main/"
        val lunoComposable = Regex("""@Composable\s*\n\s*(?:internal\s+|private\s+|public\s+)*fun\s+Luno[A-Z]\w*\s*\(""")
        val problems =
            productionFiles
                .filterNot { it.repoPath().startsWith(designRoot) }
                .flatMap { file ->
                    val code = file.codeText()
                    lunoComposable.findAll(code).map { m -> "${file.repoPath()}:${code.substring(0, m.range.first).count { it == '\n' } + 1}" }
                }
        assertTrue("Luno* Composable 只能声明在 :ui:design：\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /** main 源集下的 `res/values*` XML（跳过 build 目录，否则会扫到生成物）。 */
    private fun resValuesXml(): List<File> = File("..")
        .walkTopDown()
        .onEnter { dir -> dir.name !in setOf("build", ".git", ".gradle", "node_modules") }
        .filter { file ->
            file.isFile && file.name.endsWith(".xml") &&
                "/src/main/res/" in file.path.replace('\\', '/') &&
                file.parentFile?.name?.startsWith("values") == true
        }.toList()

    /** 与搬迁前一致：app 只看 ui 包，feature / ui 模块全量。 */
    private fun isUiCode(file: KoFileDeclaration): Boolean = when {
        file.moduleName == "app" -> file.repoPath().startsWith(uiRoot)
        file.moduleName.startsWith("feature/") -> true
        file.moduleName.startsWith("ui/") -> true
        else -> false
    }

    /**
     * 对 material3 禁用项的引用判定：按源码文本匹配而不是 import 等值——
     * 别名 import（`Slider as M3Slider`）、通配 import、全限定调用三种写法都算引用。
     */
    private fun m3References(file: KoFileDeclaration, forbidden: Collection<String>): List<String> {
        val code = file.text.lines().joinToString("\n") { it.substringBefore("//") }
        val wildcard = "import androidx.compose.material3.*" in code
        return forbidden.filter { name -> wildcard || Regex("""\b${Regex.escape(name)}\b""").containsMatchIn(code) }
    }

    private fun matchesImport(
        name: String,
        prefix: String,
    ): Boolean = name == prefix || name.startsWith("$prefix.")
}
