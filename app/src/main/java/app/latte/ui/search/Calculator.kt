package app.latte.ui.search

import java.math.BigDecimal
import java.math.MathContext
import kotlin.math.pow

/** Tiny arithmetic evaluator for Spotlight: + − × ÷ % ^ and parentheses. */
object Calculator {

    fun looksLikeMath(q: String): Boolean {
        val s = q.trim()
        return s.any { it.isDigit() } && s.any { it in "+-*/×÷x^%()" } && s.all { it.isDigit() || it in "+-*/×÷x^%(). ," }
    }

    fun evaluate(q: String): String? {
        if (!looksLikeMath(q)) return null
        val src = q.replace('×', '*').replace('÷', '/').replace('x', '*').replace(",", "").replace(" ", "")
        return runCatching {
            val p = Parser(src)
            val v = p.expression()
            if (p.pos != src.length || v.isNaN() || v.isInfinite()) return null
            format(v)
        }.getOrNull()
    }

    private fun format(v: Double): String {
        if (v == Math.floor(v) && kotlin.math.abs(v) < 1e15) return String.format(java.util.Locale.US, "%,d", v.toLong())
        return BigDecimal(v).round(MathContext(12)).stripTrailingZeros().toPlainString()
    }

    private class Parser(val s: String) {
        var pos = 0

        fun expression(): Double {
            var v = term()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> { pos++; v += term() }
                    '-' -> { pos++; v -= term() }
                    else -> return v
                }
            }
            return v
        }

        fun term(): Double {
            var v = power()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> { pos++; v *= power() }
                    '/' -> { pos++; v /= power() }
                    '%' -> { pos++; v = if (pos < s.length && (s[pos].isDigit() || s[pos] == '(' || s[pos] == '.')) v % power() else v / 100.0 }
                    else -> return v
                }
            }
            return v
        }

        fun power(): Double {
            val base = unary()
            if (pos < s.length && s[pos] == '^') {
                pos++
                return base.pow(power())
            }
            return base
        }

        fun unary(): Double {
            if (pos < s.length && s[pos] == '-') { pos++; return -unary() }
            if (pos < s.length && s[pos] == '+') { pos++; return unary() }
            return primary()
        }

        fun primary(): Double {
            if (pos < s.length && s[pos] == '(') {
                pos++
                val v = expression()
                require(pos < s.length && s[pos] == ')')
                pos++
                return v
            }
            val start = pos
            while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
            require(pos > start)
            return s.substring(start, pos).toDouble()
        }
    }
}
