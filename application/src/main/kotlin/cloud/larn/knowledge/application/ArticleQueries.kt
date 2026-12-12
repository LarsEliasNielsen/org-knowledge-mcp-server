package cloud.larn.knowledge.application

import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleCollection
import cloud.larn.knowledge.domain.ArticleId
import cloud.larn.knowledge.domain.ArticleSection
import cloud.larn.knowledge.domain.Slug

sealed interface GetArticleResult {
    data class Found(val article: Article, val collection: ArticleCollection) : GetArticleResult

    data class FoundSection(val article: Article, val collection: ArticleCollection, val section: ArticleSection) : GetArticleResult

    /** No article has this id. */
    data class UnknownArticle(val requested: String) : GetArticleResult

    /** The article exists but has no section matching the request; its outline is in [article]. */
    data class UnknownSection(val article: Article, val collection: ArticleCollection, val requested: String) : GetArticleResult
}

/** An article in the catalogue, with the collection it belongs to. */
data class ArticleEntry(val article: Article, val collection: ArticleCollection)

/** The article catalogue, ordered by id, optionally filtered by collection and by the collection's owner. */
class ListArticles(private val repository: ArticleRepository) {
    fun collections(): List<ArticleCollection> = repository.current().collections

    /** The collection named [name], given as its folder name or anything that slugs to it. */
    fun collection(name: String): ArticleCollection? =
        repository.current().let { it.collection(name.trim()) ?: it.collection(Slug.of(name).value) }

    operator fun invoke(collection: ArticleCollection? = null, owner: String? = null): List<ArticleEntry> {
        val library = repository.current()
        return library.articles
            .map { ArticleEntry(it, library.collectionOf(it)) }
            .filter { collection == null || it.collection.name == collection.name }
            .filter { owner == null || it.collection.owner == owner }
            .sortedBy { it.article.id.value }
    }
}

/** One article, or one of its sections at any heading level. */
class GetArticle(private val repository: ArticleRepository) {
    /**
     * [id] may be the article id (`billing-domain/payments/cut-off-times`) or its source path
     * (`billing-domain/payments/Cut-off times.md`), which is slugged into the id. [section] may be a slug, a GitHub-style
     * anchor (`#sealed-classes--result-types`) or the heading text, all turned into the slug.
     */
    operator fun invoke(id: String, section: String? = null): GetArticleResult {
        val library = repository.current()
        val article = ArticleId.fromPath(id.trim().removeSuffix(".md") + ".md")?.let(library::article)
            ?: return GetArticleResult.UnknownArticle(id)
        val collection = library.collectionOf(article)
        if (section == null) return GetArticleResult.Found(article, collection)

        val match = article.section(Slug(section.trim())) ?: article.section(Slug.of(section))
        return match?.let { GetArticleResult.FoundSection(article, collection, it) }
            ?: GetArticleResult.UnknownSection(article, collection, section)
    }
}
