package cloud.larn.knowledge.application

import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleCollection
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.RuleBase
import cloud.larn.knowledge.domain.RuleDoc

/** Reads and parses rule files from wherever they are stored. */
fun interface RuleSource {
    fun load(): SourceLoad
}

/** The documents that parsed, plus every error from files that did not. */
data class SourceLoad(val docs: List<RuleDoc>, val errors: List<ContentError>)

/** Holds the rule base the use cases currently serve. */
fun interface RuleRepository {
    fun current(): RuleBase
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
    val errors: List<ContentError>,
    val warnings: List<ContentError> = emptyList(),
)

/** Holds the articles the use cases currently serve, and the warnings found when they were loaded. */
interface ArticleRepository {
    fun current(): ArticleLibrary

    fun warnings(): List<ContentError>

    companion object {
        /** No articles, for servers and tests that serve rules only. */
        val EMPTY: ArticleRepository = object : ArticleRepository {
            override fun current() = ArticleLibrary.EMPTY

            override fun warnings() = emptyList<ContentError>()
        }
    }
}
