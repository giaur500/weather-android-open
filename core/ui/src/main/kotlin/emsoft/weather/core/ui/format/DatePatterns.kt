package emsoft.weather.core.ui.format

import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Wzorce dat bez roku w układzie właściwym dla języka: `16.11` po polsku, `11/16` po angielsku
 * (USA). Powstają z systemowych wzorców dat przez usunięcie pola roku razem z jego separatorem.
 */
internal object DatePatterns {

    fun withoutYear(style: FormatStyle, locale: Locale): String =
        stripYear(DateTimeFormatterBuilder.getLocalizedDateTimePattern(style, null, IsoChronology.INSTANCE, locale))

    fun stripYear(pattern: String): String {
        val tokens = tokenize(pattern).toMutableList()
        val year = tokens.indexOfFirst { it.isField && it.text[0] in YEAR_LETTERS }
        if (year < 0) return pattern
        if (tokens.drop(year + 1).any { it.isField }) {
            // Rok na początku albo w środku: znika razem z separatorem, który po nim następuje.
            var end = year + 1
            while (end < tokens.size && !tokens[end].isField) end++
            tokens.subList(year, end).clear()
        } else {
            // Rok na końcu: znika razem z separatorem przed nim i wszystkim po nim.
            var start = year
            while (start > 0 && !tokens[start - 1].isField) start--
            tokens.subList(start, tokens.size).clear()
        }
        return tokens.joinToString("") { it.text }.trim()
    }

    private data class Token(val text: String, val isField: Boolean)

    /** Dzieli wzorzec na pola (ciągi tej samej litery), cytowane dosłowności i pozostałe znaki. */
    private fun tokenize(pattern: String): List<Token> {
        val tokens = mutableListOf<Token>()
        var i = 0
        while (i < pattern.length) {
            val c = pattern[i]
            when {
                c == '\'' -> {
                    var end = i + 1
                    while (end < pattern.length) {
                        if (pattern[end] == '\'') {
                            // `''` wewnątrz cytatu to pojedynczy apostrof, nie koniec cytatu
                            if (end + 1 < pattern.length && pattern[end + 1] == '\'') end += 2 else break
                        } else {
                            end++
                        }
                    }
                    val stop = minOf(end + 1, pattern.length)
                    tokens += Token(pattern.substring(i, stop), isField = false)
                    i = stop
                }
                c in 'a'..'z' || c in 'A'..'Z' -> {
                    var end = i
                    while (end < pattern.length && pattern[end] == c) end++
                    tokens += Token(pattern.substring(i, end), isField = true)
                    i = end
                }
                else -> {
                    tokens += Token(c.toString(), isField = false)
                    i++
                }
            }
        }
        return tokens
    }

    private const val YEAR_LETTERS = "yYu"
}
