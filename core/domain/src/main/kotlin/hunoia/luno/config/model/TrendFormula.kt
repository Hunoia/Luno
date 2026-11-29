package hunoia.luno.config.model

/**
 * 一条趋势记录**内部**的读数计算（如「差值 = 上围 − 下围」）。
 *
 * 只作用于同一条记录的测量字段之间；跨记录的变化由统计给出，两者不混用。
 * 公式是纯函数，不做任何 IO，可在 JVM 单测里直接验。
 *
 * 语法：数字、`{fieldId}`（推荐）、legacy `#n`（第 n 个测量字段）、`+ - * /`、括号与空白。
 * 用递归下降解析，不用 `eval` / 反射 / `ScriptEngine`。
 */
sealed interface TrendFormulaResult {
    /** 算出结果。 */
    data class Ok(
        val value: Double,
    ) : TrendFormulaResult

    /**
     * 公式合法，但这条记录算不出：引用的字段在这条记录里没有值，或除零。
     * UI 显示占位态，不报错。
     */
    data object NotApplicable : TrendFormulaResult

    /** 公式本身写错（语法或未知字段 id），编辑页不允许保存。原因由 [checkTrendFormula] 单独给出。 */
    data object Invalid : TrendFormulaResult
}

/** 公式非法的两种原因；文案由 UI 侧给，这里只传原因。 */
enum class TrendFormulaIssue { SYNTAX, UNKNOWN_FIELD }

/**
 * 代入 [values] 求值 [formula]。
 *
 * [measuredFieldIds] 是测量字段 id（顺序用于 legacy `#n`）。`{id}` 不在其中属于**公式写错**
 * （[TrendFormulaIssue.UNKNOWN_FIELD]），而不是「这条记录缺数据」。
 * 公式为空 = 不做计算，返回 [TrendFormulaResult.NotApplicable]。
 */
fun evaluateTrendFormula(
    values: Map<String, Double>,
    formula: String,
    measuredFieldIds: List<String>,
): TrendFormulaResult {
    val text = formula.trim()
    if (text.isEmpty()) return TrendFormulaResult.NotApplicable
    return try {
        val value = TrendFormulaParser(text, values, measuredFieldIds).run()
        if (value.isFinite()) TrendFormulaResult.Ok(value) else TrendFormulaResult.NotApplicable
    } catch (e: TrendFormulaSyntax) {
        TrendFormulaResult.Invalid
    } catch (e: TrendFormulaUnknownField) {
        TrendFormulaResult.Invalid
    } catch (e: TrendFormulaNotApplicable) {
        TrendFormulaResult.NotApplicable
    }
}

/** 只校验语法与字段引用（不代入数据），供指标编辑页保存前即时反馈；合法返回 null。 */
fun checkTrendFormula(
    formula: String,
    measuredFieldIds: List<String>,
): TrendFormulaIssue? {
    val text = formula.trim()
    if (text.isEmpty()) return null
    return try {
        TrendFormulaParser(text, emptyMap(), measuredFieldIds, validateOnly = true).run()
        null
    } catch (e: TrendFormulaSyntax) {
        TrendFormulaIssue.SYNTAX
    } catch (e: TrendFormulaUnknownField) {
        TrendFormulaIssue.UNKNOWN_FIELD
    } catch (e: TrendFormulaNotApplicable) {
        null
    }
}

private class TrendFormulaSyntax : Exception()

private class TrendFormulaUnknownField : Exception()

private class TrendFormulaNotApplicable : Exception()

/** 递归下降解析器：expression → term → factor → primary。 */
private class TrendFormulaParser(
    private val src: String,
    private val values: Map<String, Double>,
    private val measuredFieldIds: List<String>,
    /** 只校验语法 / 字段引用（[checkTrendFormula]）时没有真实数据可代入。 */
    private val validateOnly: Boolean = false,
) {
    private var pos = 0

    fun run(): Double {
        val value = parseExpression()
        skipSpace()
        if (pos < src.length) throw TrendFormulaSyntax()
        return value
    }

    private fun parseExpression(): Double {
        var left = parseTerm()
        while (true) {
            val c = peek()
            when (c) {
                '+' -> {
                    pos++
                    left = left + parseTerm()
                }

                '-' -> {
                    pos++
                    left = left - parseTerm()
                }

                else -> return left
            }
        }
    }

    private fun parseTerm(): Double {
        var left = parseFactor()
        while (true) {
            val c = peek()
            when (c) {
                '*' -> {
                    pos++
                    left = left * parseFactor()
                }

                '/' -> {
                    pos++
                    val right = parseFactor()
                    if (right == 0.0) throw TrendFormulaNotApplicable()
                    left = left / right
                }

                else -> return left
            }
        }
    }

    private fun parseFactor(): Double {
        val c = peek()
        return when (c) {
            '-' -> {
                pos++
                -parseFactor()
            }

            '+' -> {
                pos++
                parseFactor()
            }

            else -> parsePrimary()
        }
    }

    private fun parsePrimary(): Double {
        val c = peek() ?: throw TrendFormulaSyntax()
        return when (c) {
            '(' -> {
                pos++
                val inner = parseExpression()
                if (peek() != ')') throw TrendFormulaSyntax()
                pos++
                inner
            }

            '{' -> fieldReference()

            '#' -> legacyPlaceholder()

            else -> {
                if (c.isDigit()) number() else throw TrendFormulaSyntax()
            }
        }
    }

    /** `{fieldId}`：推荐写法；字段 id 必须存在。 */
    private fun fieldReference(): Double {
        pos++
        val start = pos
        while (pos < src.length && src[pos] != '}') pos++
        if (pos >= src.length) throw TrendFormulaSyntax()
        val id = src.substring(start, pos).trim()
        pos++
        if (id.isEmpty() || id !in measuredFieldIds) throw TrendFormulaUnknownField()
        if (validateOnly) return 0.0
        return values[id] ?: throw TrendFormulaNotApplicable()
    }

    /** legacy `#n`：第 n 个测量字段；迁移时会转成 `{fN}`，这里保留读取能力。 */
    private fun legacyPlaceholder(): Double {
        pos++
        val start = pos
        while (pos < src.length && src[pos].isDigit()) pos++
        val digits = src.substring(start, pos)
        if (digits.isEmpty()) throw TrendFormulaSyntax()
        val index = digits.toIntOrNull() ?: throw TrendFormulaSyntax()
        if (index < 1 || index > measuredFieldIds.size) throw TrendFormulaUnknownField()
        if (validateOnly) return 0.0
        return values[measuredFieldIds[index - 1]] ?: throw TrendFormulaNotApplicable()
    }

    private fun number(): Double {
        val start = pos
        while (pos < src.length && src[pos].isDigit()) pos++
        if (pos < src.length && src[pos] == '.') {
            pos++
            while (pos < src.length && src[pos].isDigit()) pos++
        }
        return src.substring(start, pos).toDoubleOrNull() ?: throw TrendFormulaSyntax()
    }

    /** 吃掉空白并返回当前字符（已到末尾返回 null）。 */
    private fun peek(): Char? {
        skipSpace()
        return src.getOrNull(pos)
    }

    private fun skipSpace() {
        while (pos < src.length && src[pos].isWhitespace()) pos++
    }
}
