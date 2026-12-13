package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.ArticleValidationResult
import cloud.larn.knowledge.application.Glossary
import cloud.larn.knowledge.application.ValidateArticles
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.infrastructure.source.ClasspathArticleSource
import cloud.larn.knowledge.infrastructure.source.FileSystemArticleSource
import io.kotest.matchers.collections.shouldBeEmpty
import kotlin.test.Test

/**
 * Acronyms used in the articles' prose that define_term cannot resolve. For the repo's articles/ as bundled into the
 * server they are a warning, printed to the build output; for the test corpus every acronym must resolve.
 * An acronym is a word of 2 to 6 capitals or digits outside code, a plural `s` aside; [NOT_ACRONYMS] lists capitalised words that are codes or names instead.
 * A run of acronyms such as `PCI DSS` resolves as a whole, or else each of its words must.
 */
class AcronymCoverageTest {
    @Test
    fun `warns about acronyms in the articles that define_term cannot resolve`() {
        val bundled = ValidateArticles(ClasspathArticleSource())() as ArticleValidationResult.Valid
        val unresolved = unresolved(bundled.library)
        if (unresolved.isNotEmpty()) {
            System.err.println(
                "articles/ has ${unresolved.size} acronym(s) without a definition (warning): ${unresolved.sorted().joinToString()}",
            )
        }
    }

    @Test
    fun `every acronym in the test corpus resolves through define_term`() {
        val corpus = ValidateArticles(FileSystemArticleSource(McpTestSupport.corpus("articles")))() as ArticleValidationResult.Valid
        unresolved(corpus.library).shouldBeEmpty()
    }

    private fun unresolved(library: ArticleLibrary): Set<String> {
        val glossary = Glossary.of(library)
        return acronymsIn(library).flatMap { run ->
            if (glossary.define(run).isNotEmpty()) emptyList() else run.split(' ').filter { glossary.define(it).isEmpty() }
        }.toSet()
    }

    private fun acronymsIn(library: ArticleLibrary): Set<String> = library.articles.flatMap { article ->
        var fence: String? = null
        article.markdown.lines().flatMap { line ->
            val marker = FENCE.find(line)?.groupValues?.get(1)
            val open = fence
            when {
                open != null -> {
                    if (marker != null && marker[0] == open[0] && marker.length >= open.length) fence = null
                    emptyList()
                }
                marker != null -> {
                    fence = marker
                    emptyList()
                }
                else -> ACRONYM_RUN.findAll(line.replace(INLINE_CODE, "").replace(LINK_TARGET, "]"))
                    .map { match -> match.value.split(' ').map { it.removeSuffix("s") }.joinToString(" ") }
                    .toList()
            }
        }
    }.map { run -> run.split(' ').filter { it.count(Char::isLetter) >= 2 && it !in NOT_ACRONYMS }.joinToString(" ") }
        .filter(String::isNotEmpty)
        .toSet()

    private companion object {
        val FENCE = Regex("^ {0,3}(`{3,}|~{3,})")
        val INLINE_CODE = Regex("`[^`]*`")
        val LINK_TARGET = Regex("]\\([^)]*\\)")
        private const val ACRONYM = "[A-Z][A-Z0-9]{1,5}s?"
        val ACRONYM_RUN = Regex("(?<![\\w-])$ACRONYM(?: $ACRONYM)*(?![\\w-])")

        /** Capitalised words that are not acronyms: currency codes (ISO 4217) and file names. */
        val NOT_ACRONYMS = setOf("EUR", "DKK", "USD", "JPY", "BHD", "KWD", "README")
    }
}
