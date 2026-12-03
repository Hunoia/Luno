package hunoia.luno.arch

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.declaration.KoFileDeclaration

/**
 * 架构门禁共享的生产源码集合（Konsist / Kotlin PSI）。
 *
 * 各测试不再自己 `File("..").walkTopDown()`，统一从 Konsist 的 project scope 取文件：
 * - 只看 `src/main`（发布源码），排除 debug/release 与测试源码；
 * - `repoPath()` 统一成仓库相对路径（如 `app/src/...`），跨平台分隔符一致；
 * - `codeText()` 去掉注释，供表达式级检查（构造点、字面量）使用——Konsist 不建模函数调用。
 *   去注释必须识别字符串字面量：源码里可能出现 MIME 通配（斜杠后跟星号）这类串，正则裸删会把后面
 *   一大段代码当注释吞掉，让依赖 `codeText()` 的门禁静默漏检。换行保留，行号仍可用。
 */
internal val productionFiles: List<KoFileDeclaration> by lazy {
    Konsist
        .scopeFromProduction()
        .files
        .filter { "/src/main/" in it.projectPath.replace('\\', '/') }
}

internal fun KoFileDeclaration.repoPath(): String = projectPath.replace('\\', '/').trimStart('/')

internal fun KoFileDeclaration.codeText(): String = text.withoutKotlinComments()

/** 去注释、保留换行与字符串内容（见 [productionFiles] 的说明）。 */
private fun String.withoutKotlinComments(): String {
    val out = StringBuilder(length)
    var i = 0
    while (i < length) {
        val c = this[i]
        when {
            c == '/' && i + 1 < length && this[i + 1] == '/' -> {
                while (i < length && this[i] != '\n') {
                    out.append(' ')
                    i++
                }
            }

            c == '/' && i + 1 < length && this[i + 1] == '*' -> {
                out.append("  ")
                i += 2
                while (i < length) {
                    if (this[i] == '*' && i + 1 < length && this[i + 1] == '/') {
                        out.append("  ")
                        i += 2
                        break
                    }
                    out.append(if (this[i] == '\n') '\n' else ' ')
                    i++
                }
            }

            c == '"' && i + 2 < length && this[i + 1] == '"' && this[i + 2] == '"' -> {
                out.append("\"\"\"")
                i += 3
                while (i < length) {
                    if (this[i] == '"' && i + 2 < length &&
                        this[i + 1] == '"' && this[i + 2] == '"'
                    ) {
                        out.append("\"\"\"")
                        i += 3
                        break
                    }
                    out.append(this[i])
                    i++
                }
            }

            c == '"' || c == '\'' -> {
                val quote = c
                out.append(c)
                i++
                while (i < length) {
                    val ch = this[i]
                    out.append(ch)
                    i++
                    if (ch == '\\' && i < length) {
                        out.append(this[i])
                        i++
                    } else if (ch == quote) {
                        break
                    }
                }
            }

            else -> {
                out.append(c)
                i++
            }
        }
    }
    return out.toString()
}

internal fun KoFileDeclaration.importsName(predicate: (String) -> Boolean): Boolean = imports.any { predicate(it.name) }
