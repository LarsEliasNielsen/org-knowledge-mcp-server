package cloud.larn.knowledge.application

import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.Chunk
import cloud.larn.knowledge.domain.Chunker
import cloud.larn.knowledge.domain.KnowledgeBase
import cloud.larn.knowledge.domain.TermDefinition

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
    /**
     * Each article's curated topics and aliases feed the terms field of all its chunks; each of [terms] feeds the chunk
     * that holds its definition. By default, the definitions are the articles' own plus the curated glossaries.
     */
    operator fun invoke(
        knowledgeBase: KnowledgeBase,
        articles: ArticleLibrary,
        terms: List<TermDefinition> = Glossary.of(articles).definitions,
    ): SearchIndex {
        val articleChunks = articles.articles.flatMap { article ->
            Chunker.chunk(article).map { it.copy(terms = article.topics + article.aliases) }
        }
        val termsByChunk = terms.filter { it.articleId != null }.groupBy({ chunkFor(it, articleChunks)?.id }, { it.names })
        return engine.build(
            articleChunks.map { chunk -> chunk.copy(terms = chunk.terms + termsByChunk[chunk.id].orEmpty().flatten().distinct()) } +
                knowledgeBase.docs.filter(visibility::isVisible).flatMap(Chunker::chunk),
        )
    }

    /** The chunk holding [term]: of its article, the one for its section, else the one mentioning it, else the first. */
    private fun chunkFor(term: TermDefinition, chunks: List<Chunk>): Chunk? {
        val own = chunks.filter { it.documentId == term.articleId?.value }
        return own.firstOrNull { it.section == term.section }
            ?: own.firstOrNull { it.text.contains(term.term, ignoreCase = true) }
            ?: own.firstOrNull()
    }
}
