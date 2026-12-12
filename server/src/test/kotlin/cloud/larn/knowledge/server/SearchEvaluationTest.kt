package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.BuildSearchIndex
import cloud.larn.knowledge.application.SearchQuery
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.ArticleCollection
import cloud.larn.knowledge.domain.KnowledgeBase
import cloud.larn.knowledge.infrastructure.parsing.ArticleParseResult
import cloud.larn.knowledge.infrastructure.parsing.ArticleParser
import cloud.larn.knowledge.infrastructure.search.Bm25SearchEngine
import cloud.larn.knowledge.server.McpTestSupport.bundledArticles
import cloud.larn.knowledge.server.McpTestSupport.bundledKnowledgeBase
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.doubles.shouldBeGreaterThanOrEqual
import io.kotest.matchers.longs.shouldBeLessThan
import java.nio.file.Path
import java.util.Locale
import kotlin.io.path.readLines
import kotlin.random.Random
import kotlin.test.Test

/**
 * Measures search against its targets: the evaluation questions in `article-questions.yaml`, answered through the
 * search-index port over the shipped articles and knowledge base, and the index build time on a large corpus.
 * Prints a report to the build output and fails below either threshold.
 */
class SearchEvaluationTest {
    /** One evaluation question and the article ids that answer it, alternatives included. */
    private data class Question(val id: String, val text: String, val answers: List<String>)

    private val target = System.getProperty("searchHitRateTarget")?.toDouble() ?: 0.80

    @Test
    fun `the right article ranks in the top 3 for enough evaluation questions`() {
        val index = BuildSearchIndex(Bm25SearchEngine())(bundledKnowledgeBase, bundledArticles.current())
        val questions = questions()
        questions shouldHaveSize 30

        val results = questions.map { question ->
            val top = index.search(SearchQuery(question.text, limit = TOP)).map { it.chunk.documentId }
            Triple(question, top, top.any { it in question.answers })
        }
        val hitRate = results.count { it.third }.toDouble() / results.size

        System.err.println(
            buildString {
                appendLine("Search evaluation: ${results.count { it.third }}/${results.size} questions answered in the top $TOP " +
                    "(${percent(hitRate)}, target ${percent(target)})")
                results.forEach { (question, top, hit) ->
                    appendLine("  ${if (hit) "hit " else "MISS"} ${question.id} ${question.text}")
                    if (!hit) appendLine("       expected ${question.answers.joinToString(" or ")}; got ${top.joinToString()}")
                }
            },
        )
        hitRate shouldBeGreaterThanOrEqual target
    }

    @Test
    fun `the index for 1,000 articles builds in under 2 seconds`() {
        val library = syntheticLibrary(1_000)

        val started = System.nanoTime()
        val index = BuildSearchIndex(Bm25SearchEngine())(KnowledgeBase.EMPTY, library)
        val millis = (System.nanoTime() - started) / 1_000_000

        System.err.println("Search index: ${index.size} chunks from ${library.articles.size} articles built in $millis ms (budget 2000 ms)")
        millis shouldBeLessThan 2_000
    }

    private fun questions(): List<Question> {
        val lines = Path.of(checkNotNull(System.getProperty("articleQuestions"))).readLines()
        val questions = mutableListOf<Question>()
        var id: String? = null
        var text = ""
        val answers = mutableListOf<String>()
        fun flush() {
            id?.let { questions += Question(it, text, answers.toList()) }
            answers.clear()
        }
        lines.map(String::trim).forEach { line ->
            when {
                line.startsWith("- id: ") -> {
                    flush()
                    id = line.substringAfter(": ")
                }
                line.startsWith("question: ") -> text = line.substringAfter(": ")
                line.startsWith("article: ") || line.startsWith("- article: ") -> answers += line.substringAfter("article: ")
            }
        }
        flush()
        return questions
    }

    /** [count] articles of a realistic size: an H1, an intro and six sections of 120 words each, from a shared vocabulary. */
    private fun syntheticLibrary(count: Int): ArticleLibrary {
        val random = Random(42)
        val vocabulary = List(5_000) { "term${it.toString(36)}" }
        fun words(n: Int) = List(n) { vocabulary[random.nextInt(vocabulary.size)] }.joinToString(" ")

        val parser = ArticleParser()
        val articles = (1..count).map { n ->
            val text = buildString {
                append("# Article $n ${words(3)}\n\n${words(60)}\n")
                repeat(6) { append("\n## Section $it ${words(2)}\n\n${words(120)}\n") }
            }
            (parser.parse("collection-${n % 10}/article-$n.md", text) as ArticleParseResult.Success).article
        }
        return ArticleLibrary(articles, (0 until 10).map { ArticleCollection("collection-$it", "Collection $it") })
    }

    private fun percent(rate: Double) = String.format(Locale.ROOT, "%.0f%%", rate * 100)

    private companion object {
        const val TOP = 3
    }
}
