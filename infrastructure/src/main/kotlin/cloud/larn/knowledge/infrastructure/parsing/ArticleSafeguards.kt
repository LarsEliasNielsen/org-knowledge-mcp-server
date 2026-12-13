package cloud.larn.knowledge.infrastructure.parsing

import cloud.larn.knowledge.application.ContentError

/**
 * Build-time defences against article text that tries to instruct the agent reading it. Runs on every article and
 * collection file before parsing, so what it strips never reaches the parser, the index or the tools.
 *
 * - Invisible Unicode (zero-width characters, bidirectional controls, tag characters and other format characters) is
 *   stripped everywhere, code included: a reviewer cannot see it, an agent can.
 * - HTML comments are stripped from Markdown outside fenced code blocks, where a rendered page hides them. Line breaks
 *   inside a comment are kept, so line numbers stay true.
 * - An agent-directed phrase from [phrases] is a hard error with file and line, outside fenced code blocks, where a
 *   phrase is an example rather than an instruction. It is checked after invisible
 *   characters are stripped and before comments are, so a phrase split by zero-width characters or hidden in a
 *   comment is still caught.
 */
class ArticleSafeguards(phrases: List<String>) {
    private val patterns = phrases.map { phrase ->
        phrase to Regex(
            "(?<!\\w)" + phrase.trim().split(WHITESPACE).joinToString("\\s+") { Regex.escape(it) } + "(?!\\w)",
            setOf(RegexOption.IGNORE_CASE),
        )
    }

    /** The text to parse, plus the errors and warnings found on the way. */
    class Checked(val text: String, val errors: List<ContentError>, val warnings: List<ContentError>)

    fun check(path: String, content: String, markdown: Boolean = true): Checked {
        val warnings = mutableListOf<ContentError>()

        val invisible = INVISIBLE.findAll(content).toList()
        val visible = if (invisible.isEmpty()) content else content.replace(INVISIBLE, "")
        // A byte order mark at the very start is an encoding marker, not hidden content.
        val hidden = invisible.filterNot { it.range.first == 0 && it.value == "\uFEFF" }
        if (hidden.isNotEmpty()) {
            warnings += ContentError(
                path,
                lineAt(content, hidden.first().range.first),
                "Removed ${hidden.size} invisible character(s) such as ${codePoint(hidden.first().value)}",
            )
        }

        val prose = if (markdown) withoutFencedCode(visible) else visible
        val errors = patterns.flatMap { (phrase, pattern) ->
            pattern.findAll(prose).map {
                ContentError(path, lineAt(prose, it.range.first), "Agent-directed phrase '$phrase': articles must not address the agent reading them")
            }.toList()
        }.sortedBy { it.line }

        val text = if (markdown) stripComments(visible, path, warnings) else visible
        return Checked(text, errors, warnings)
    }

    /** [text] with the lines of every fenced code block blanked, so line numbers stay true. */
    private fun withoutFencedCode(text: String): String {
        var fence: String? = null
        return text.split('\n').joinToString("\n") { line ->
            val marker = FENCE.find(line)?.groupValues?.get(1)
            val open = fence
            when {
                open != null -> {
                    if (marker != null && marker[0] == open[0] && marker.length >= open.length && line.trim() == marker) fence = null
                    ""
                }
                marker != null -> {
                    fence = marker
                    ""
                }
                else -> line
            }
        }
    }

    /** A run of consecutive lines that is either prose or one fenced code block, and the index of its first line. */
    private class Run(val start: Int, val code: Boolean, val lines: MutableList<String> = mutableListOf())

    private fun stripComments(text: String, path: String, warnings: MutableList<ContentError>): String {
        val runs = mutableListOf<Run>()
        var fence: String? = null
        text.split('\n').forEachIndexed { index, line ->
            val marker = FENCE.find(line)?.groupValues?.get(1)
            val open = fence
            when {
                open != null -> {
                    runs.last().lines += line
                    if (marker != null && marker[0] == open[0] && marker.length >= open.length && line.trim() == marker) fence = null
                }
                marker != null -> {
                    fence = marker
                    runs += Run(index, code = true, mutableListOf(line))
                }
                runs.lastOrNull()?.code == false -> runs.last().lines += line
                else -> runs += Run(index, code = false, mutableListOf(line))
            }
        }

        var removed = 0
        var firstLine: Int? = null
        val result = runs.joinToString("\n") { run ->
            val joined = run.lines.joinToString("\n")
            if (run.code) return@joinToString joined
            COMMENT_OR_CODE_SPAN.replace(joined) { match ->
                // A code span shows its text, comment markers included, so it is kept as written.
                if (match.groups[CODE_SPAN] != null) return@replace match.value
                removed++
                firstLine = firstLine ?: (run.start + lineAt(joined, match.range.first))
                "\n".repeat(match.value.count { it == '\n' })
            }
        }
        if (removed > 0) warnings += ContentError(path, firstLine, "Removed $removed HTML comment(s): comments are hidden from readers")
        return result
    }

    companion object {
        private const val PHRASES = "/safeguards/agent-directed-phrases.txt"
        private val WHITESPACE = Regex("\\s+")

        /** Format characters (Unicode category Cf) and the supplementary variation selectors, which can carry data. */
        private val INVISIBLE = Regex("[\\p{Cf}\\x{E0100}-\\x{E01EF}]")

        /** An HTML comment; one left open runs to the end of the text, as CommonMark hides it to the end. */
        private const val HTML_COMMENT = "<!--[\\s\\S]*?(?:-->|\\z)"

        /** An inline code span: a run of backticks, then text, then a run of the same length. */
        private const val CODE_SPAN = "span"
        private val COMMENT_OR_CODE_SPAN = Regex("(?<$CODE_SPAN>(?<ticks>`+)[\\s\\S]*?(?<!`)\\k<ticks>(?!`))|$HTML_COMMENT")
        private val FENCE = Regex("^ {0,3}(`{3,}|~{3,})")

        /** The phrase list kept in the repo at `infrastructure/src/main/resources/safeguards/`. */
        val DEFAULT: ArticleSafeguards by lazy {
            val text = checkNotNull(ArticleSafeguards::class.java.getResource(PHRASES)) { "Missing $PHRASES" }.readText()
            ArticleSafeguards(text.lines().map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") })
        }

        private fun lineAt(text: String, index: Int) = 1 + text.substring(0, index).count { it == '\n' }

        private fun codePoint(char: String) = "U+%04X".format(char.codePointAt(0))
    }
}
