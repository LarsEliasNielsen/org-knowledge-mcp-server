package cloud.larn.knowledge.application

import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.ArticleLink
import java.net.URLDecoder
import kotlin.text.Charsets.UTF_8

sealed interface ArticleValidationResult {
    val warnings: List<ContentError>

    data class Valid(val library: ArticleLibrary, override val warnings: List<ContentError>) : ArticleValidationResult

    data class Invalid(val errors: List<ContentError>, override val warnings: List<ContentError>) : ArticleValidationResult
}

/**
 * Loads the articles and checks them as a whole. Hard errors come from the source (unreadable or malformed files) plus
 * duplicate ids; everything else is a warning, which never stops loading, so a bad article cannot block a rule change.
 * Links to other articles are checked here, since that needs every article: a relative link to a missing `.md` file,
 * or to a heading that does not exist, is a warning. Used by the server at startup and by the build's content test.
 */
class ValidateArticles(private val source: ArticleSource) {
    operator fun invoke(): ArticleValidationResult {
        val loaded = source.load()
        val errors = loaded.errors + duplicateIds(loaded.articles)
        val warnings = sorted(loaded.warnings + brokenLinks(loaded.articles))
        return if (errors.isEmpty()) {
            ArticleValidationResult.Valid(ArticleLibrary(loaded.articles, loaded.collections), warnings)
        } else {
            ArticleValidationResult.Invalid(sorted(errors), warnings)
        }
    }

    private fun sorted(problems: List<ContentError>) =
        problems.sortedWith(compareBy({ it.path }, { it.line ?: 0 }, { it.message }))

    private fun duplicateIds(articles: List<Article>): List<ContentError> =
        articles.groupBy { it.id }.filterValues { it.size > 1 }.flatMap { (id, duplicates) ->
            duplicates.map { article ->
                val others = duplicates.filter { it !== article }.joinToString { it.sourcePath }
                ContentError(article.sourcePath, null, "Duplicate article id '$id' (also from $others): rename one of the files")
            }
        }

    private fun brokenLinks(articles: List<Article>): List<ContentError> {
        val byPath = articles.associateBy { it.sourcePath }
        return articles.flatMap { article ->
            article.links.mapNotNull { link -> brokenLink(article, link, byPath)?.let { ContentError(article.sourcePath, link.line, it) } }
        }
    }

    /** Why [link] is broken, or null when it resolves or is not a link to an article. */
    private fun brokenLink(article: Article, link: ArticleLink, byPath: Map<String, Article>): String? {
        val destination = link.destination.trim()
        if (destination.isEmpty() || SCHEME.containsMatchIn(destination) || destination.startsWith("/")) return null

        val path = decode(destination.substringBefore('#').substringBefore('?'))
        val anchor = destination.substringAfter('#', missingDelimiterValue = "").takeIf { it.isNotEmpty() }?.let(::decode)
        val target = if (path.isEmpty()) {
            article
        } else {
            if (!path.endsWith(".md")) return null
            val resolved = resolve(article.sourcePath, path) ?: return "Broken link '${link.destination}': it leaves the articles folder"
            byPath[resolved] ?: return "Broken link '${link.destination}': no article at $resolved"
        }

        if (anchor == null) return null
        val wanted = normalizeAnchor(anchor)
        return if (target.sections.any { normalizeAnchor(it.slug.value) == wanted }) {
            null
        } else {
            "Broken link '${link.destination}': ${target.sourcePath} has no heading '#$anchor'"
        }
    }

    /** Percent-decodes a link part; a bare `%` that starts no escape is taken literally. */
    private fun decode(text: String): String = try {
        URLDecoder.decode(text.replace("+", "%2B"), UTF_8)
    } catch (_: IllegalArgumentException) {
        text
    }

    /** Resolves [relative] against the folder of [from]; null when it climbs above the root. */
    private fun resolve(from: String, relative: String): String? {
        val segments = from.split('/').dropLast(1).toMutableList()
        relative.split('/').forEach { segment ->
            when (segment) {
                "", "." -> Unit
                ".." -> if (segments.isEmpty()) return null else segments.removeAt(segments.lastIndex)
                else -> segments += segment
            }
        }
        return segments.joinToString("/")
    }

    private companion object {
        val SCHEME = Regex("^[a-zA-Z][a-zA-Z0-9+.-]*:")
        val HYPHEN_RUN = Regex("-{2,}")

        /** GitHub keeps runs of hyphens in anchors, `Slug.of` collapses them, so either spelling matches. */
        fun normalizeAnchor(anchor: String) = anchor.lowercase().replace(HYPHEN_RUN, "-").trim('-')
    }
}
