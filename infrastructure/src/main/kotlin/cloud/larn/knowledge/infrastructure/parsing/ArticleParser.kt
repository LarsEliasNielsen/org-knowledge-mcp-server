package cloud.larn.knowledge.infrastructure.parsing

import cloud.larn.knowledge.application.KnowledgeError
import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleId
import cloud.larn.knowledge.domain.ArticleSection
import cloud.larn.knowledge.domain.Slug
import org.commonmark.node.Code
import org.commonmark.node.HardLineBreak
import org.commonmark.node.Heading
import org.commonmark.node.Node
import org.commonmark.node.Paragraph
import org.commonmark.node.SoftLineBreak
import org.commonmark.node.Text
import org.commonmark.parser.IncludeSourceSpans
import org.commonmark.parser.Parser

sealed interface ArticleParseResult {
    data class Success(val article: Article) : ArticleParseResult

    data class Failure(val error: KnowledgeError) : ArticleParseResult
}

/**
 * Turns one Markdown file into an [Article]. Lenient by design: there is no front matter, and a file is only rejected
 * when no id can be derived from its path. Title, summary and outline are derived from the text, with fallbacks.
 */
class ArticleParser {
    private val markdown = Parser.builder().includeSourceSpans(IncludeSourceSpans.BLOCKS).build()

    fun parse(relativePath: String, content: String): ArticleParseResult {
        val path = KnowledgePath.normalize(relativePath)
        if (!path.endsWith(".md")) return failure(path, "Articles must have the .md extension")
        val id = ArticleId.fromPath(path)
            ?: return failure(path, "Articles must sit in a collection folder, as <collection>/<name>.md, with a name that has letters or digits")

        // Drop the byte order mark (U+FEFF, "zero-width no-break space") that some editors write at the start of a UTF-8 file.
        val text = content.removePrefix("\uFEFF").replace("\r\n", "\n")
        val document = Document(text)
        val title = document.title() ?: fileTitle(path)
        return ArticleParseResult.Success(
            Article(
                id = id,
                title = title.text,
                summary = document.summary(after = title.endIndex),
                sections = document.sections(id, title.text),
                sourcePath = path,
                markdown = text,
            ),
        )
    }

    private fun failure(path: String, message: String) = ArticleParseResult.Failure(KnowledgeError(path, null, message))

    /** A derived title and the 0-based index of the last source line it came from, or -1 when not from the text. */
    private class Title(val text: String, val endIndex: Int)

    private fun fileTitle(path: String): Title = Title(titleFromName(path.substringAfterLast('/').removeSuffix(".md")), -1)

    private inner class Document(text: String) {
        private val lines = text.split('\n')
        private val blocks: List<Node> = generateSequence(markdown.parse(text).firstChild) { it.next }.toList()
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
                    ?.let { Title(shorten(it, TITLE_LENGTH), index) }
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

        fun sections(id: ArticleId, title: String): List<ArticleSection> {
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
            return outline.mapIndexed { index, heading ->
                val text = plainText(heading)
                while (enclosing.lastOrNull()?.let { it.first >= heading.level } == true) enclosing.removeLast()
                enclosing.addLast(heading.level to text)
                val end = outline.drop(index + 1).firstOrNull { it.level <= heading.level }?.let(::startIndex) ?: lines.size
                ArticleSection(
                    slug = Slug.of(text),
                    heading = text,
                    level = heading.level,
                    path = enclosing.map { it.second },
                    markdown = slice(startIndex(heading), end),
                    line = startIndex(heading) + 1,
                )
            }
        }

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
