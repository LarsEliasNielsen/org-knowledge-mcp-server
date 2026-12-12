package cloud.larn.knowledge.application

import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.Chunk
import cloud.larn.knowledge.domain.Chunker
import cloud.larn.knowledge.domain.KnowledgeBase

/** A search: free text, optionally only the articles of one collection, at most [limit] hits. */
data class SearchQuery(val text: String, val collection: String? = null, val limit: Int = DEFAULT_LIMIT) {
    init {
        require(limit >= 1) { "limit must be at least 1, was $limit" }
    }

    companion object {
        const val DEFAULT_LIMIT = 5
    }
}

/**
 * A ranked chunk. [score] orders hits within one result list only. [matchedWords] are the words of the chunk, as
 * written but lowercased, that matched the query, for snippets.
 */
data class SearchHit(val chunk: Chunk, val score: Double, val matchedWords: Set<String>)

/** A built index over chunks. Read-only and safe to share between requests. */
interface SearchIndex {
    /** How many chunks the index holds. */
    val size: Int

    /** Hits ordered best first, ties broken by index order, so the same query on the same index always ranks the same. */
    fun search(query: SearchQuery): List<SearchHit>
}

/** Builds a [SearchIndex]. The port a search engine implements: a hand-written BM25 now, Lucene possibly later. */
fun interface SearchEngine {
    fun build(chunks: List<Chunk>): SearchIndex
}

/**
 * Builds the search index at startup, beside the knowledge base, from every article and the prose of every visible
 * knowledge document.
 *
 * One index, one search entry point: front-matter prose is indexed together with articles, so an agent finds
 * background through a single `search_docs` call whatever kind of document holds it. Search hits are reference
 * material. `get_guidelines` stays the authoritative source for rules: a rule document found by search does not
 * replace resolving the rules that apply to a project.
 */
class BuildSearchIndex(private val engine: SearchEngine, private val visibility: Visibility = Visibility()) {
    operator fun invoke(knowledgeBase: KnowledgeBase, articles: ArticleLibrary): SearchIndex =
        engine.build(articles.articles.flatMap(Chunker::chunk) + knowledgeBase.docs.filter(visibility::isVisible).flatMap(Chunker::chunk))
}
