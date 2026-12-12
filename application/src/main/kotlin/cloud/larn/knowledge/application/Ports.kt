package cloud.larn.knowledge.application

import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleCollection
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.KnowledgeBase
import cloud.larn.knowledge.domain.KnowledgeDoc

/** Reads and parses knowledge files from wherever they are stored. */
fun interface KnowledgeSource {
    fun load(): SourceLoad
}

/** The documents that parsed, plus every error from files that did not. */
data class SourceLoad(val docs: List<KnowledgeDoc>, val errors: List<KnowledgeError>)

/** Holds the knowledge base the use cases currently serve. */
fun interface KnowledgeRepository {
    fun current(): KnowledgeBase
}

/** Reads and parses articles and their collection files from wherever they are stored. */
fun interface ArticleSource {
    fun load(): ArticleLoad
}

/**
 * The articles and collections that parsed, every error from files that could not be loaded, and warnings about
 * files that loaded but need attention.
 */
data class ArticleLoad(
    val articles: List<Article>,
    val collections: List<ArticleCollection>,
    val errors: List<KnowledgeError>,
    val warnings: List<KnowledgeError> = emptyList(),
)

/** Holds the articles the use cases currently serve, and the warnings found when they were loaded. */
interface ArticleRepository {
    fun current(): ArticleLibrary

    fun warnings(): List<KnowledgeError>

    companion object {
        /** No articles, for servers and tests that serve rules only. */
        val EMPTY: ArticleRepository = object : ArticleRepository {
            override fun current() = ArticleLibrary.EMPTY

            override fun warnings() = emptyList<KnowledgeError>()
        }
    }
}
