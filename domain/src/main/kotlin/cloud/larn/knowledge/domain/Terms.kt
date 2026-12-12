package cloud.larn.knowledge.domain

/** Where a definition was found. */
enum class TermOrigin {
    /** A row of a table headed like `| Term | Definition |` or `| Acronym | Expansion | Meaning |`. */
    GLOSSARY_TABLE,

    /** A line led by a bold term: `**SLO**: the target for an SLI`. */
    BOLD_LEAD,

    /** An expansion written next to its acronym: `Service Level Objective (SLO)`. */
    ACRONYM_EXPANSION,

    /** An H2 or H3 heading that names a thing, defined by the paragraph under it. */
    HEADING,

    /** A glossary entry in a collection's `_collection.yaml`. */
    CURATED,
}

/**
 * One definition of a term, with where it came from. A term can have several, from different articles or patterns;
 * `define_term` returns them all.
 */
data class TermDefinition(
    val term: String,
    val definition: String,
    /** What an acronym stands for, when the term is one. */
    val expansion: String? = null,
    /** Other names the term goes by. */
    val aliases: List<String> = emptyList(),
    val origin: TermOrigin,
    /** The article the definition is in, or null for a curated entry not tied to one. */
    val articleId: ArticleId?,
    /** The section `get_article` returns for it. */
    val section: Slug?,
    val collection: String,
    /** Path relative to the articles root: the article, or the collection file for a curated entry. */
    val sourcePath: String,
) {
    /** Every name this definition answers to: the term, its expansion and its aliases. */
    val names: List<String> get() = listOfNotNull(term, expansion) + aliases
}

/** Normalised lookup key for a term: case, punctuation and plurals folded, so `SLOs`, `slo` and `S.L.O.` meet. */
object TermKey {
    private val WORD = Regex("[\\p{L}\\p{N}]+")

    fun of(text: String): String = WORD.findAll(text.lowercase().replace(".", "")).joinToString(" ") { singular(it.value) }

    /** Folds an English plural onto its singular, the same light rules search uses. */
    fun singular(word: String): String = when {
        word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > 4 && PLURAL_ES.any(word::endsWith) -> word.dropLast(2)
        word.length > 3 && word.endsWith("s") && SINGULAR_S.none(word::endsWith) -> word.dropLast(1)
        else -> word
    }

    private val PLURAL_ES = listOf("sses", "ches", "shes", "xes")
    private val SINGULAR_S = listOf("ss", "us", "is")
}

/**
 * Takes the definitions already written in an article: glossary tables, bold lead terms, acronym expansions and
 * H2 or H3 headings that name a thing. Code blocks and inline code are never read as definitions.
 */
object TermExtractor {
    private const val MAX_TERM_WORDS = 6
    private const val MAX_DEFINITION = 400

    fun extract(article: Article): List<TermDefinition> {
        val lines = article.markdown.split('\n')
        val prose = proseLines(lines)
        val found = mutableListOf<TermDefinition>()

        fun add(line: Int, term: String, definition: String, expansion: String?, origin: TermOrigin) {
            var cleanTerm = plain(term).trim().trimEnd(':').trim()
            // `Payment service provider (PSP)` names the term and its acronym at once.
            val aliases = mutableListOf<String>()
            TRAILING_ACRONYM.find(cleanTerm)?.let { match ->
                val acronym = match.groupValues[2]
                if (expansionFor(acronym, match.groupValues[1].split(' ')) == match.groupValues[1]) {
                    cleanTerm = match.groupValues[1]
                    aliases += acronym
                }
            }
            val cleanDefinition = shorten(plain(definition))
            if (cleanTerm.isEmpty() || cleanDefinition.isEmpty() || cleanTerm.split(' ').size > MAX_TERM_WORDS) return
            found += TermDefinition(
                term = cleanTerm,
                definition = cleanDefinition,
                expansion = expansion?.let(::plain)?.trim()?.takeIf(String::isNotEmpty),
                aliases = aliases,
                origin = origin,
                articleId = article.id,
                section = sectionAt(article, line),
                collection = article.collection,
                sourcePath = article.sourcePath,
            )
        }

        glossaryTables(prose, ::add)
        prose.forEach { (index, line) -> boldLead(line)?.let { (term, definition) -> add(index, term, definition, null, TermOrigin.BOLD_LEAD) } }
        prose.filterNot { (_, line) -> cells(line) != null }.forEach { (index, line) ->
            acronyms(line).forEach { (acronym, expansion) -> add(index, acronym, sentenceAround(line, acronym), expansion, TermOrigin.ACRONYM_EXPANSION) }
        }
        headings(prose, lines, ::add)
        return found.distinctBy { listOf(TermKey.of(it.term), it.origin.name, it.section?.value) }
    }

    /** Lines outside fenced code, paired with their 0-based index. */
    private fun proseLines(lines: List<String>): List<Pair<Int, String>> {
        var fence: String? = null
        return lines.mapIndexedNotNull { index, line ->
            val marker = FENCE.find(line)?.groupValues?.get(1)
            val open = fence
            when {
                open != null -> {
                    if (marker != null && marker[0] == open[0] && marker.length >= open.length) fence = null
                    null
                }
                marker != null -> {
                    fence = marker
                    null
                }
                else -> index to line
            }
        }
    }

    private fun glossaryTables(prose: List<Pair<Int, String>>, add: (Int, String, String, String?, TermOrigin) -> Unit) {
        var columns: Columns? = null
        prose.forEachIndexed { position, (index, line) ->
            val cells = cells(line)
            val current = columns
            when {
                cells == null -> columns = null
                cells.all { DIVIDER.matches(it) } -> Unit
                current == null -> columns = header(cells, prose.getOrNull(position + 1)?.second)
                else -> {
                    val definition = cells.getOrNull(current.definition)?.takeIf(String::isNotBlank)
                    if (definition != null) {
                        add(index, cells.first(), definition, current.expansion?.let(cells::getOrNull), TermOrigin.GLOSSARY_TABLE)
                    }
                }
            }
        }
    }

    /** Which columns of a glossary table hold the definition and the expansion. */
    private class Columns(val definition: Int, val expansion: Int?)

    /** The columns of a glossary table's header row, or null when the table is not a glossary. */
    private fun header(cells: List<String>, next: String?): Columns? {
        if (next == null || cells(next)?.all { DIVIDER.matches(it) } != true) return null
        val names = cells.map { it.trim().lowercase() }
        if (names.first() !in TERM_HEADERS) return null
        val expansion = names.indexOfFirst { it in EXPANSION_HEADERS }.takeIf { it > 0 }
        val definition = names.indexOfFirst { it in DEFINITION_HEADERS }.takeIf { it > 0 } ?: expansion ?: return null
        return Columns(definition, expansion?.takeIf { it != definition })
    }

    private fun cells(line: String): List<String>? {
        val trimmed = line.trim()
        if (!trimmed.startsWith("|") || trimmed.length < 2) return null
        return trimmed.removePrefix("|").removeSuffix("|").split('|').map(String::trim)
    }

    private fun boldLead(line: String): Pair<String, String>? {
        val match = BOLD_LEAD.find(line) ?: return null
        val term = match.groupValues[1].trim().trimEnd(':')
        // `**In the code**: …` labels a place or a case, it does not name a thing.
        if (term.lowercase() in NOT_TERMS || term.substringBefore(' ').lowercase() in LABEL_STARTS) return null
        return term to match.groupValues[2]
    }

    /** `(acronym, expansion)` for `Service Level Objective (SLO)` and `SLO (Service Level Objective)`. */
    private fun acronyms(line: String): List<Pair<String, String>> {
        val text = plain(line.replace(INLINE_CODE, ""))
        if ('(' !in text) return emptyList()
        // Anchored on the parenthesis, then the words just before it, so long lines stay linear.
        val forward = PARENTHESISED_ACRONYM.findAll(text).mapNotNull { match ->
            val acronym = match.groupValues[1]
            val before = text.substring(0, match.range.first).trimEnd().split(' ').takeLast(MAX_EXPANSION_WORDS)
                .map { it.trim('"', '\'', '“', '”', '‘', '’', '(', '[') }
                .takeLastWhile { WORD_ONLY.matches(it) }
            expansionFor(acronym, before)?.let { acronym.removeSuffix("s") to it }
        }
        val backward = ACRONYM_THEN_EXPANSION.findAll(text).mapNotNull { match ->
            val acronym = match.groupValues[1]
            val words = match.groupValues[2].split(' ')
            expansionFor(acronym, words)?.takeIf { it == words.joinToString(" ") }?.let { acronym to it }
        }
        return (forward + backward).toList()
    }

    /** The shortest run of trailing [words] whose initials spell [acronym], or null. */
    private fun expansionFor(acronym: String, words: List<String>): String? {
        val letters = acronym.removeSuffix("s").filter(Char::isLetterOrDigit).uppercase()
        for (start in words.indices.reversed()) {
            val candidate = words.subList(start, words.size)
            // Small words may or may not count: `Mean Time To Recovery` is MTTR, `Point of Sale` is POS.
            val all = candidate.joinToString("") { it.take(1).uppercase() }
            val significant = candidate.filterNot { it.lowercase() in SMALL_WORDS }.joinToString("") { it.take(1).uppercase() }
            if (letters in setOf(all, significant) && candidate.first().lowercase() !in SMALL_WORDS) return candidate.joinToString(" ")
            if (significant.length > letters.length) return null
        }
        return null
    }

    private fun headings(prose: List<Pair<Int, String>>, lines: List<String>, add: (Int, String, String, String?, TermOrigin) -> Unit) {
        val proseIndexes = prose.map { it.first }.toSet()
        prose.forEach { (index, line) ->
            val heading = HEADING.find(line)?.groupValues?.get(1)?.let(::plain)?.trim() ?: return@forEach
            if (!isNounPhrase(heading)) return@forEach
            // The definition is the paragraph right under the heading, when it is prose and names the heading.
            val start = (index + 1 until lines.size).firstOrNull { lines[it].isNotBlank() } ?: return@forEach
            if (start !in proseIndexes || NOT_PROSE.containsMatchIn(lines[start]) || HEADING_ANY.containsMatchIn(lines[start])) return@forEach
            val text = lines.drop(start).takeWhile(String::isNotBlank).joinToString(" ")
            if (!defines(heading, plain(text))) return@forEach
            add(index, heading, text, null, TermOrigin.HEADING)
        }
    }

    /** Whether [paragraph]'s first sentence defines [term]: it opens with the term, or says "… is <term>". */
    private fun defines(term: String, paragraph: String): Boolean {
        val sentence = paragraph.split(SENTENCE_END).first().lowercase()
        val name = term.lowercase()
        return listOf("", "a ", "an ", "the ").any { sentence.startsWith(it + name) } ||
            Regex("\\b(is|are|means|called) (a |an |the )?${Regex.escape(name)}\\b").containsMatchIn(sentence)
    }

    private fun isNounPhrase(heading: String): Boolean {
        val words = heading.split(' ')
        return words.size in 1..4 &&
            words.all { NOUN_WORD.matches(it) } &&
            words.first().lowercase() !in NOT_NOUN_STARTS &&
            heading.lowercase() !in NOT_TERMS
    }

    /** The section holding 0-based [line]: the last one starting at or before it. */
    private fun sectionAt(article: Article, line: Int): Slug? =
        article.sections.lastOrNull { it.line <= line + 1 }?.slug ?: article.sections.firstOrNull()?.slug

    private fun sentenceAround(line: String, acronym: String): String {
        val text = plain(line)
        val at = text.indexOf(acronym).coerceAtLeast(0)
        val start = SENTENCE_END.findAll(text.substring(0, at)).lastOrNull()?.range?.last?.plus(1) ?: 0
        val end = SENTENCE_END.find(text, at)?.range?.first?.plus(1) ?: text.length
        return text.substring(start, end).trim()
    }

    private fun plain(text: String) = text
        .replace(LINK, "$1")
        .replace(MARKUP, "")
        .replace(WHITESPACE, " ")
        .trim()

    private fun shorten(text: String): String =
        if (text.length <= MAX_DEFINITION) text else text.substring(0, MAX_DEFINITION - 1).substringBeforeLast(' ') + "…"

    private val FENCE = Regex("^ {0,3}(`{3,}|~{3,})")
    private val INLINE_CODE = Regex("`[^`]*`")
    private val DIVIDER = Regex("^:?-{3,}:?$")
    private val HEADING = Regex("^ {0,3}#{2,3}\\s+(.*?)\\s*#*\\s*$")
    private val HEADING_ANY = Regex("^ {0,3}#{1,6}\\s")
    private val BOLD_LEAD = Regex("^\\s*(?:[-*+]\\s+)?\\*\\*([^*]{1,60}?)\\*\\*\\s*(?::|—|–| - )\\s*(\\S.*)$")
    private const val MAX_EXPANSION_WORDS = 9
    private val PARENTHESISED_ACRONYM = Regex("\\(([A-Z][A-Z0-9&]{1,7}s?)\\)")
    private val WORD_ONLY = Regex("^[A-Za-z][\\w-]*$")
    private val ACRONYM_THEN_EXPANSION = Regex("\\b([A-Z][A-Z0-9&]{1,7}) \\(([A-Z][\\w-]*(?: [\\w-]+){0,7})\\)")
    private val TRAILING_ACRONYM = Regex("^(.+?)\\s+\\(([A-Z][A-Z0-9&]{1,7})\\)$")
    private val LINK = Regex("!?\\[([^]]*)]\\([^)]*\\)")
    private val MARKUP = Regex("[*_`]|^\\s*[-+>]\\s+|^\\s*#+\\s*")
    private val WHITESPACE = Regex("\\s+")
    private val SENTENCE_END = Regex("[.!?](\\s|$)")
    private val NOT_PROSE = Regex("^\\s*([|>]|[-*+]\\s|\\d+\\.\\s|!\\[)")
    private val NOUN_WORD = Regex("^[\\p{L}][\\p{L}'-]*$")

    private val TERM_HEADERS = setOf("term", "acronym", "abbreviation", "concept", "word", "name")
    private val DEFINITION_HEADERS = setOf("definition", "meaning", "description")
    private val EXPANSION_HEADERS = setOf("expansion", "stands for", "full form")
    private val LABEL_STARTS = setOf("in", "on", "at", "for", "with", "to", "from", "by", "during", "after", "before", "when", "if")
    private val SMALL_WORDS = setOf("of", "and", "for", "the", "to", "in", "on", "a", "an", "&")
    private val NOT_TERMS = setOf(
        "example", "examples", "note", "notes", "why", "how", "good", "bad", "do", "don't", "avoid", "prefer", "yes", "no",
        "overview", "summary", "introduction", "background", "references", "see also", "related", "usage", "tip", "warning",
    )
    private val NOT_NOUN_STARTS = setOf(
        "how", "why", "what", "when", "where", "which", "who", "use", "using", "avoid", "prefer", "keep", "write", "run",
        "make", "choose", "never", "always", "do", "don't", "should", "can", "add", "test", "testing", "handle", "handling",
        "naming", "name", "start", "stop", "pick", "split", "check", "let", "return", "model", "modelling", "get", "set",
    )
}
