package cloud.larn.knowledge.infrastructure.parsing

import cloud.larn.knowledge.application.KnowledgeError
import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleId
import cloud.larn.knowledge.domain.ArticleLink
import cloud.larn.knowledge.domain.ArticleSection
import cloud.larn.knowledge.domain.Slug
import org.commonmark.node.Code
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.HtmlBlock
import org.commonmark.node.HtmlInline
import org.commonmark.node.Image
import org.commonmark.node.Link
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.Text
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser

sealed interface ArticleParseResult {
    /** [warnings] point at things an author should fix; they never stop the article from loading. */
    data class Success(val article: Article, val warnings: List<KnowledgeError> = emptyList()) : ArticleParseResult

    data class Failure(val error: KnowledgeError) : ArticleParseResult
}

/**
 * Turns one Markdown file into an [Article]. Lenient by design: there is no front matter, and a file is only rejected
 * when no id can be derived from its path. Title, summary and outline are derived from the text, with fallbacks.
 *
 * Warns about a missing heading, leftover HTML or Confluence macros, images without alt text, possible secrets and
 * headings that slug alike. Repeated slugs get a `-1`, `-2` suffix, as on GitHub, so every heading stays reachable.
 */
class ArticleParser {
    private val markdown = Parser.builder().includeSourceSpans(IncludeSourceSpans.BLOCKS_AND_INLINES).build()

    fun parse(relativePath: String, content: String): ArticleParseResult {
        val path = KnowledgePath.normalize(relativePath)
        if (!path.endsWith(".md")) return failure(path, "Articles must have the .md extension")
        val id = ArticleId.fromPath(path)
            ?: return failure(path, "Articles must sit in a collection folder, as <collection>/<name>.md, with a name that has letters or digits")

        // Drop the byte order mark (U+FEFF, "zero-width no-break space") that some editors write at the start of a UTF-8 file.
        val text = content.removePrefix("\uFEFF").replace("\r\n", "\n")
        val document = Document(text)
        val warnings = mutableListOf<KnowledgeError>()
        fun warn(line: Int?, message: String) {
            warnings += KnowledgeError(path, line, message)
        }

        val title = document.title() ?: fileTitle(path)
        if (title.fromFirstLine) warn(title.endIndex + 1, "No heading: the title is taken from the first line; start the page with a '# Title'")
        val article = Article(
            id = id,
            title = title.text,
            summary = document.summary(after = title.endIndex),
            sections = document.sections(id, title.text, ::warn),
            sourcePath = path,
            markdown = text,
            links = document.links(),
        )
        document.lint(::warn)
        return ArticleParseResult.Success(article, warnings.sortedBy { it.line ?: 0 })
    }

    private fun failure(path: String, message: String) = ArticleParseResult.Failure(KnowledgeError(path, null, message))

    /** A derived title and the 0-based index of the last source line it came from, or -1 when not from the text. */
    private class Title(val text: String, val endIndex: Int, val fromFirstLine: Boolean = false)

    private fun fileTitle(path: String): Title = Title(titleFromName(path.substringAfterLast('/').removeSuffix(".md")), -1)

    private inner class Document(text: String) {
        private val lines = text.split('\n')
        private val root: Node = markdown.parse(text)
        private val blocks: List<Node> = generateSequence(root.firstChild) { it.next }.toList()
        private val headings = blocks.filterIsInstance<Heading>()

        /** Headings that make up the outline. Deeper ones stay inside their section's text. */
        private val outline = headings.filter { it.level <= MAX_OUTLINE_LEVEL }

        private fun startIndex(node: Node) = node.sourceSpans.first().lineIndex
        private fun endIndex(node: Node) = node.sourceSpans.last().lineIndex

        /** First H1, else the first heading at any level, else the first line with text once Markdown is stripped. */
        fun title(): Title? {
            val heading = (headings.filter { it.level == 1 } + headings).firstOrNull { plainText(it).isNotEmpty() }
            if (heading != null) return Title(plainText(heading), endIndex(heading))

            return lines.withIndex().firstNotNullOfOrNull { (index, line) ->
                line.takeIf(String::isNotBlank)
                    ?.let { plainText(markdown.parse(it)) }
                    ?.takeIf(String::isNotEmpty)
                    ?.let { Title(shorten(it, TITLE_LENGTH), index, fromFirstLine = true) }
            }
        }

        /** The first prose paragraph after the title, else the outline's headings, else nothing. */
        fun summary(after: Int): String? {
            val paragraph = blocks.asSequence()
                .filter { it is Paragraph && startIndex(it) > after }
                .map(::plainText)
                .firstOrNull(String::isNotEmpty)
            if (paragraph != null) return shorten(paragraph, SUMMARY_LENGTH)

            val headingList = outline.filter { endIndex(it) > after }.map(::plainText).filter(String::isNotEmpty)
            return headingList.takeIf { it.isNotEmpty() }?.let { shorten(it.joinToString(", "), SUMMARY_LENGTH) }
        }

        fun sections(id: ArticleId, title: String, warn: (Int?, String) -> Unit): List<ArticleSection> {
            if (outline.isEmpty()) {
                return listOf(
                    ArticleSection(
                        slug = Slug(id.name),
                        heading = title,
                        level = ArticleSection.WHOLE_FILE,
                        path = listOf(title),
                        markdown = slice(0, lines.size),
                        line = 1,
                    ),
                )
            }

            val enclosing = ArrayDeque<Pair<Int, String>>()
            val taken = mutableMapOf<Slug, ArticleSection>()
            return outline.mapIndexed { index, heading ->
                val text = plainText(heading)
                while (enclosing.lastOrNull()?.let { it.first >= heading.level } == true) enclosing.removeLast()
                enclosing.addLast(heading.level to text)
                val end = outline.drop(index + 1).firstOrNull { it.level <= heading.level }?.let(::startIndex) ?: lines.size
                val slug = Slug.of(text)
                val unique = generateSequence(1) { it + 1 }.map { Slug("${slug.value}-$it") }
                    .let { suffixed -> if (slug in taken) suffixed.first { it !in taken } else slug }
                if (unique != slug) {
                    val first = taken.getValue(slug)
                    warn(startIndex(heading) + 1, "Heading '$text' slugs like '${first.heading}' at line ${first.line}: it is addressed as '$unique'")
                }
                ArticleSection(
                    slug = unique,
                    heading = text,
                    level = heading.level,
                    path = enclosing.map { it.second },
                    markdown = slice(startIndex(heading), end),
                    line = startIndex(heading) + 1,
                ).also { taken[unique] = it }
            }
        }

        /** Every link outside code, with its line. */
        fun links(): List<ArticleLink> =
            nodes().filterIsInstance<Link>().map { ArticleLink(it.destination, lineOf(it)) }.toList()

        /** Per-file warnings about leftovers from exports, missing alt text and possible secrets. */
        fun lint(warn: (Int?, String) -> Unit) {
            val html = nodes().filter { it is HtmlBlock || it is HtmlInline }.map(::lineOf).toList()
            if (html.isNotEmpty()) warn(html.first(), "Leftover HTML: ${html.size} tag(s) or block(s), first at line ${html.first()}")

            val macros = nodes().filterIsInstance<Text>().filter { CONFLUENCE_MACRO.containsMatchIn(it.literal) }.map(::lineOf).toList()
            if (macros.isNotEmpty()) {
                warn(macros.first(), "Leftover Confluence macro syntax: ${macros.size} occurrence(s), first at line ${macros.first()}")
            }

            nodes().filterIsInstance<Image>().filter { plainText(it).isEmpty() }.forEach {
                warn(lineOf(it), "Image without alt text: '${it.destination}'")
            }

            lines.forEachIndexed { index, line ->
                SECRETS.firstOrNull { (_, pattern) ->
                    pattern.findAll(line).any { !it.value.contains(PLACEHOLDER, ignoreCase = true) }
                }?.let { (kind, _) ->
                    warn(index + 1, "Possible secret ($kind): remove it, or use an obvious placeholder")
                }
            }
        }

        private fun nodes(): Sequence<Node> = sequence {
            suspend fun SequenceScope<Node>.visit(node: Node) {
                yield(node)
                generateSequence(node.firstChild) { it.next }.forEach { visit(it) }
            }
            visit(root)
        }

        /** 1-based line of [node], or of the nearest ancestor that has a source position. */
        private fun lineOf(node: Node): Int =
            generateSequence(node) { it.parent }.firstNotNullOfOrNull { it.sourceSpans.firstOrNull() }?.lineIndex?.plus(1) ?: 1

        private fun slice(from: Int, until: Int): String =
            lines.subList(from, until).dropWhile(String::isBlank).dropLastWhile(String::isBlank).joinToString("\n")
    }

    /** Text content with Markdown syntax stripped and whitespace collapsed. */
    private fun plainText(node: Node): String = buildString {
        fun visit(current: Node) {
            when (current) {
                is Text -> append(current.literal)
                is Code -> append(current.literal)
                is SoftLineBreak, is HardLineBreak -> append(' ')
                else -> generateSequence(current.firstChild) { it.next }.forEach(::visit)
            }
        }
        visit(node)
    }.replace(WHITESPACE, " ").trim()

    private companion object {
        const val MAX_OUTLINE_LEVEL = 4
        const val TITLE_LENGTH = 100
        const val SUMMARY_LENGTH = 300
        val WHITESPACE = Regex("\\s+")

        /** Confluence wiki macros left in text after an export, such as `{code}`, `{info}` or `{toc}`. */
        val CONFLUENCE_MACRO = Regex("\\{(code|noformat|info|note|tip|warning|panel|expand|toc|anchor|status|jira|quote|color)([:}])")

        /** Marks a documented example value, such as AWS's `AKIAIOSFODNN7EXAMPLE`, which is not a secret. */
        const val PLACEHOLDER = "example"

        /** Patterns for credentials that should never be in an article. The value itself is never echoed. */
        val SECRETS = listOf(
            "AWS access key" to Regex("\\b(AKIA|ASIA)[0-9A-Z]{16}\\b"),
            "private key" to Regex("-----BEGIN [A-Z ]*PRIVATE KEY-----"),
            "GitHub token" to Regex("\\bgh[pousr]_[A-Za-z0-9]{36,}\\b"),
            "Slack token" to Regex("\\bxox[abprs]-[A-Za-z0-9-]{10,}"),
            "API key" to Regex("\\b[sr]k_(live|test)_[A-Za-z0-9_]{8,}"),
            "password or token assignment" to
                Regex("(?i)\\b(password|passwd|secret|api[_-]?key|token)\\s*[:=]\\s*['\"]?(?![$<{])[^\\s'\"]{8,}"),
        )

        /** Cuts [text] to at most [max] characters at a word boundary, marking the cut with an ellipsis. */
        fun shorten(text: String, max: Int): String {
            if (text.length <= max) return text
            val cut = text.substring(0, max - 1)
            val atWord = cut.substringBeforeLast(' ').takeIf { it.length >= max / 2 } ?: cut
            return atWord.trimEnd(' ', ',', ';', ':', '.') + "…"
        }
    }
}

/**
 * A readable title from a file or folder name: kept as written when it has spaces, otherwise with hyphens and
 * underscores turned into spaces (`settlement-batches` -> `Settlement batches`).
 */
internal fun titleFromName(name: String): String {
    val trimmed = name.trim()
    val words = if (' ' in trimmed) trimmed else trimmed.replace('-', ' ').replace('_', ' ')
    return words.replaceFirstChar(Char::uppercaseChar)
}
