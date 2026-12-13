package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.ArticleValidationResult
import cloud.larn.knowledge.application.ValidateArticles
import cloud.larn.knowledge.infrastructure.source.FileSystemArticleSource
import cloud.larn.knowledge.server.McpTestSupport.articleQuestions
import cloud.larn.knowledge.server.McpTestSupport.corpus
import cloud.larn.knowledge.server.McpTestSupport.corpusArticles
import cloud.larn.knowledge.server.McpTestSupport.mcpTest
import cloud.larn.knowledge.server.McpTestSupport.text
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.ints.shouldBeGreaterThanOrEqual
import io.kotest.matchers.shouldBe
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlin.io.path.readLines
import kotlin.test.Test

/** get_article over the real /mcp endpoint, against the test corpus articles. */
class ArticleToolsIntegrationTest {
    private val delimited = Regex("^<(reference-material-[0-9a-f]{8}) source=\"articles/[^\"]+\" collection=\"[^\"]+\">\n[\\s\\S]*</\\1>$")

    private fun CallToolResult.problem(label: String): String? = when {
        isError == true -> "$label: ${text.lineSequence().first()}"
        !delimited.matches(text) -> "$label: response is not delimited"
        else -> null
    }

    /** Every article and section pair named in the P0-2 evaluation questions, alternatives included. */
    private fun evaluationTargets(): List<Pair<String, String>> {
        val lines = articleQuestions.readLines().map(String::trim)
        return lines.mapIndexedNotNull { index, line ->
            val article = line.removePrefix("- ").takeIf { it.startsWith("article: ") }?.substringAfter(": ") ?: return@mapIndexedNotNull null
            val section = lines.getOrNull(index + 1)?.takeIf { it.startsWith("section: ") }?.substringAfter(": ")
            article to checkNotNull(section) { "No section after line ${index + 1}" }
        }
    }

    @Test
    fun `article text never reaches the server instructions or tool descriptions`() = mcpTest(articles = corpusArticles) { client ->
        val served = client.serverInstructions.orEmpty() + client.listTools().tools.joinToString { "${it.title} ${it.description}" }

        corpusArticles.current().articles.mapNotNull { it.title }.filter { it in served }.shouldBeEmpty()
    }

    @Test
    fun `every corpus article and every heading is reachable, and every response is delimited`() = mcpTest(articles = corpusArticles) { client ->
        val articles = corpusArticles.current().articles
        val problems = articles.flatMap { article ->
            val whole = client.callTool("get_article", mapOf("id" to article.id.value)).problem(article.id.value)
            val sections = article.sections.mapNotNull { section ->
                val result = client.callTool("get_article", mapOf("id" to article.id.value, "section" to section.slug.value))
                result.problem("${article.id}#${section.slug}")
                    ?: "${article.id}#${section.slug}: wrong section".takeIf { result.structuredContent!!["section"]!!.jsonPrimitive.content != section.slug.value }
            }
            listOfNotNull(whole) + sections
        }

        articles.size shouldBe 41
        problems.shouldBeEmpty()
    }

    @Test
    fun `list_docs lists every article and server_info reports the warnings the build prints`() = mcpTest(articles = corpusArticles) { client ->
        val buildWarnings = (ValidateArticles(FileSystemArticleSource(corpus("articles")))() as ArticleValidationResult.Valid).warnings.map { it.toString() }

        client.callTool("list_docs", mapOf("kind" to "article")).structuredContent!!["articles"]!!.jsonArray.size shouldBe 41
        val info = client.callTool("server_info", emptyMap()).structuredContent!!
        info["articles"]!!.jsonPrimitive.content shouldBe "41"
        info["chunks"]!!.jsonPrimitive.content.toInt() shouldBeGreaterThanOrEqual 41
        info["articleWarnings"]!!.jsonArray.map { it.jsonPrimitive.content } shouldBe buildWarnings
    }

    @Test
    fun `every evaluation target resolves through get_article`() = mcpTest(articles = corpusArticles) { client ->
        val targets = evaluationTargets()
        val problems = targets.mapNotNull { (article, section) ->
            client.callTool("get_article", mapOf("id" to article, "section" to section)).problem("$article#$section")
        }

        targets.size shouldBeGreaterThanOrEqual 30
        problems.shouldBeEmpty()
    }
}
