package cloud.larn.knowledge.domain

/** Where a chunk comes from: a free-form article, or the prose of a front-matter rule document. */
enum class ChunkSource { ARTICLE, RULE_DOCUMENT }

/**
 * A piece of an article or rule document small enough to read on its own: the unit search ranks and returns.
 * [section] is what `get_article` or `get_doc` returns for it; null means the whole document (text before its first
 * section).
 */
data class Chunk(
    /** `<document id>#<n>`, unique across the index and stable for the same content. */
    val id: String,
    val source: ChunkSource,
    val documentId: String,
    val title: String,
    /** The headings from the document title down to this chunk's heading, e.g. `[Settlement, Settlement batches]`. */
    val headingPath: List<String>,
    val section: Slug?,
    val text: String,
    /** The article's collection; null for rule documents. */
    val collection: String?,
    /** Path relative to the articles or rules root. */
    val sourcePath: String,
    /** Curated terms for the chunk; empty until topics and glossaries feed them. */
    val terms: List<String> = emptyList(),
)

/**
 * Splits articles and rule documents into [Chunk]s at H1 to H4 headings. Deeper headings stay in their section's
 * text. A chunk under [MIN_TOKENS] merges into its parent section when the result stays within [MAX_TOKENS] (or, with
 * no parent, into text above every heading, which maps to the whole document); a chunk over [MAX_TOKENS] is split at paragraph breaks, then
 * at line breaks, then between words. Tokens are approximated as four characters each, with no tokenizer dependency.
 */
object Chunker {
    const val MIN_TOKENS = 200
    const val MAX_TOKENS = 1500

    /** Approximate token count: about four characters per token for English prose and code. */
    fun tokens(text: String): Int = (text.length + 3) / 4

    fun chunk(article: Article): List<Chunk> {
        val title = article.title ?: article.id.name
        val lines = article.markdown.split('\n')
        val segments = mutableListOf<Segment>()

        val firstLine = article.sections.minOfOrNull { it.line } ?: (lines.size + 1)
        text(lines, 0, firstLine - 1).takeIf(String::isNotBlank)?.let { segments += Segment(0, listOf(title), null, it) }

        article.sections.forEachIndexed { index, section ->
            val end = article.sections.getOrNull(index + 1)?.line?.minus(1) ?: lines.size
            val path = if (section.path.firstOrNull() == title) section.path else listOf(title) + section.path
            segments += Segment(section.level, path.distinct(), section.slug, text(lines, section.line - 1, end))
        }
        return build(segments) { n, segment, text ->
            Chunk(
                "${article.id}#$n", ChunkSource.ARTICLE, article.id.value, title, segment.path, segment.section, text,
                article.collection, article.sourcePath,
            )
        }
    }

    /**
     * The prose of a rule document, rule blocks left out. Each chunk maps to the H2 section that holds it, the
     * unit `get_doc` returns; text above the first H2 maps to the whole document. Section boundaries come from the
     * parser's sections, so every H2 it recognises (underlined ones included) starts one.
     */
    fun chunk(doc: RuleDoc): List<Chunk> {
        val lines = doc.markdown.split('\n')
        val segments = mutableListOf<Segment>()
        val path = ArrayDeque<Pair<Int, String>>()
        var start = 0
        var current = Segment(0, listOf(doc.title), null, "")

        fun close(end: Int) {
            val text = text(lines, start, end, dropRuleBlocks = true)
            if (text.isNotBlank() || current.level > 0) segments += current.copy(text = text)
        }

        fun open(index: Int, level: Int, heading: String, section: Slug?) {
            close(index)
            while (path.lastOrNull()?.let { it.first >= level } == true) path.removeLast()
            path.addLast(level to heading)
            current = Segment(level, listOf(doc.title) + path.filter { it.first > 1 }.map { it.second }, section, "")
            start = index
        }

        val sectionStarts = sectionLines(doc)
        val starts = sectionStarts.keys.sorted()
        val subHeadings = headings(lines).filter { (index, level, _) -> index !in sectionStarts && level != 2 }
        (starts.map { it to null } + subHeadings.map { it.first to it })
            .sortedBy { it.first }
            .forEach { (index, heading) ->
                val section = sectionStarts[index]
                if (section != null) {
                    open(index, 2, section.heading, section.slug)
                } else if (heading != null) {
                    // A deeper heading belongs to the section it sits in, or to the whole document above the first.
                    val holder = starts.lastOrNull { it < index }?.let { sectionStarts.getValue(it).slug }
                    open(index, heading.second, heading.third, holder)
                }
            }
        close(lines.size)

        return build(segments) { n, segment, text ->
            Chunk("${doc.id}#$n", ChunkSource.RULE_DOCUMENT, doc.id.value, doc.title, segment.path, segment.section, text, null, doc.sourcePath)
        }
    }

    /** The body line index where each of [doc]'s sections starts, found from its verbatim Markdown. */
    private fun sectionLines(doc: RuleDoc): Map<Int, Section> {
        var from = 0
        return doc.sections.mapNotNull { section ->
            val offset = doc.markdown.indexOf(section.markdown, from).takeIf { it >= 0 && section.markdown.isNotEmpty() }
                ?: return@mapNotNull null
            from = offset + section.markdown.length
            doc.markdown.substring(0, offset).count { it == '\n' } to section
        }.toMap()
    }

    /** One heading's own text, before the next heading at any outline level. Level 0 is text above every heading. */
    private data class Segment(val level: Int, val path: List<String>, val section: Slug?, val text: String)

    private class Node(val segment: Segment, var text: String) {
        val children = mutableListOf<Node>()

        /** Children not merged into this node, kept as chunks of their own. */
        val kept = mutableListOf<Node>()
    }

    private fun build(segments: List<Segment>, toChunk: (Int, Segment, String) -> Chunk): List<Chunk> {
        val roots = mutableListOf<Node>()
        val stack = ArrayDeque<Node>()
        segments.forEach { segment ->
            val node = Node(segment, segment.text)
            if (segment.level == 0) {
                // Text above every heading, or a whole file without headings: never the parent of a section.
                roots += node
                return@forEach
            }
            while (stack.lastOrNull()?.let { it.segment.level >= segment.level } == true) stack.removeLast()
            stack.lastOrNull()?.children?.add(node) ?: roots.add(node)
            stack.addLast(node)
        }

        val top = mergeInto(null, roots)
        val chunks = mutableListOf<Chunk>()
        fun emit(node: Node) {
            split(node.text).forEach { chunks += toChunk(chunks.size, node.segment, it) }
            node.kept.forEach(::emit)
        }
        top.forEach(::emit)
        return chunks
    }

    /**
     * Merges small [children] into [parent] (or, for top-level nodes, into the previous kept sibling) after merging
     * their own children; returns the children kept as chunks of their own.
     */
    private fun mergeInto(parent: Node?, children: List<Node>): List<Node> {
        val kept = mutableListOf<Node>()
        children.forEach { child ->
            child.kept += mergeInto(child, child.children)
            // Without a parent, only text above every heading takes a merge: it maps to the whole document, which
            // holds the merged text. Any other sibling would name a section that does not.
            val target = parent ?: kept.lastOrNull()?.takeIf { it.segment.section == null }
            val combined = target?.let { join(it.text, child.text) }
            if (target != null && combined != null && tokens(child.text) < MIN_TOKENS && tokens(combined) <= MAX_TOKENS) {
                target.text = combined
                if (parent == null) target.kept += child.kept else kept += child.kept
            } else {
                kept += child
            }
        }
        return kept
    }

    private fun join(a: String, b: String) = listOf(a, b).filter(String::isNotBlank).joinToString("\n\n")

    /** Splits [text] into parts of at most [MAX_TOKENS], at paragraph breaks outside code, then lines, then words. */
    private fun split(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        if (tokens(text) <= MAX_TOKENS) return listOf(text)
        val maxChars = MAX_TOKENS * 4

        // The finest units needed, each with the separator that precedes it in the text.
        val units = mutableListOf<Pair<String, String>>()
        paragraphs(text).forEachIndexed { p, paragraph ->
            val paragraphSeparator = if (p == 0) "" else "\n\n"
            if (paragraph.length <= maxChars) return@forEachIndexed run { units += paragraphSeparator to paragraph }
            paragraph.split('\n').forEachIndexed { l, line ->
                val lineSeparator = if (l == 0) paragraphSeparator else "\n"
                if (line.length <= maxChars) return@forEachIndexed run { units += lineSeparator to line }
                line.split(' ').forEachIndexed { w, word -> units += (if (w == 0) lineSeparator else " ") to word }
            }
        }

        val parts = mutableListOf<String>()
        val current = StringBuilder()
        units.forEach { (separator, unit) ->
            if (current.isNotEmpty() && current.length + separator.length + unit.length > maxChars) {
                parts += current.toString()
                current.clear()
            }
            if (current.isNotEmpty()) current.append(separator)
            current.append(unit)
            while (current.length > maxChars) {
                parts += current.substring(0, maxChars)
                current.delete(0, maxChars)
            }
        }
        if (current.isNotEmpty()) parts += current.toString()
        return parts.map(String::trim).filter(String::isNotEmpty)
    }

    /** Paragraphs separated by blank lines, keeping each fenced code block whole. */
    private fun paragraphs(text: String): List<String> {
        val result = mutableListOf<String>()
        val current = mutableListOf<String>()
        var fence: String? = null
        text.split('\n').forEach { line ->
            val marker = FENCE.find(line)?.groupValues?.get(1)
            val open = fence
            when {
                open != null && marker != null && marker[0] == open[0] && marker.length >= open.length -> fence = null
                open == null && marker != null -> fence = marker
            }
            if (line.isBlank() && open == null && fence == null) {
                if (current.isNotEmpty()) result += current.joinToString("\n")
                current.clear()
            } else {
                current += line
            }
        }
        if (current.isNotEmpty()) result += current.joinToString("\n")
        return result
    }

    /** `(line index, level, heading text)` of every H1 to H4 outside fenced code. */
    private fun headings(lines: List<String>): List<Triple<Int, Int, String>> {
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
                else -> HEADING.find(line)?.let { match ->
                    Triple(index, match.groupValues[1].length, plain(match.groupValues[2]))
                }
            }
        }
    }

    /** Lines [from] until [until], trimmed of blank lines; optionally without ```` ```rule ```` blocks. */
    private fun text(lines: List<String>, from: Int, until: Int, dropRuleBlocks: Boolean = false): String {
        if (from >= until) return ""
        var slice = lines.subList(from.coerceAtLeast(0), until.coerceAtMost(lines.size))
        if (dropRuleBlocks) {
            var ruleFence: String? = null
            slice = slice.filter { line ->
                val open = ruleFence
                if (open != null) {
                    // Inside a rule block, which only a closing fence of the same character and at least its length ends.
                    val marker = FENCE.find(line)?.groupValues?.get(1)
                    if (marker != null && marker[0] == open[0] && marker.length >= open.length && line.trim() == marker) ruleFence = null
                    return@filter false
                }
                val opening = RULE_FENCE.matchEntire(line) ?: return@filter true
                ruleFence = opening.groupValues[1]
                false
            }
        }
        return slice.dropWhile(String::isBlank).dropLastWhile(String::isBlank).joinToString("\n")
    }

    /** Heading text with the common inline Markdown removed. */
    private fun plain(heading: String) = heading
        .replace(LINK, "$1")
        .replace(INLINE_MARKUP, "")
        .trim()

    private val FENCE = Regex("^ {0,3}(`{3,}|~{3,})")
    private val RULE_FENCE = Regex("^ {0,3}(`{3,}|~{3,})\\s*rule\\s*$")
    private val HEADING = Regex("^ {0,3}(#{1,4})\\s+(.*?)(\\s+#+)?\\s*$")
    private val LINK = Regex("\\[([^]]*)]\\([^)]*\\)")
    private val INLINE_MARKUP = Regex("[`*_]")
}
