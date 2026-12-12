package cloud.larn.knowledge.server.mcp.tools

import cloud.larn.knowledge.application.KnowledgeRepository
import cloud.larn.knowledge.application.ListArticles
import cloud.larn.knowledge.application.ListDocs
import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleCollection
import cloud.larn.knowledge.domain.ArticleId
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.infrastructure.source.InMemoryArticleRepository
import cloud.larn.knowledge.server.McpTestSupport
import cloud.larn.knowledge.server.McpTestSupport.text
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.string.shouldStartWith
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import kotlin.test.Test

/** list_docs with articles: the `article` kind, the `collection` filter and how they combine with the existing ones. */
class ArticleCatalogueTest {
    private val knowledge = KnowledgeRepository { McpTestSupport.fixtureKnowledgeBase }
    private val allDocs = listOf("adr-0001-events", "org-review", "java-errors", "kotlin-coroutines", "pay-errors")

    private fun article(id: String, title: String?, summary: String?) =
        Article(ArticleId(id), title = title, summary = summary, sourcePath = "$id.md", lastChanged = LocalDate.of(2026, 12, 1))

    private val articles = InMemoryArticleRepository(
        ArticleLibrary(
            listOf(
                article("python/zen", "The Zen of Python", "Beautiful is better than ugly."),
                article("billing-domain/payments/cut-off-times", "Cut-off times", "When captures settle."),
                article("billing-domain/billing-glossary", null, null),
            ),
            listOf(
                ArticleCollection("billing-domain", "Billing domain", owner = "payments-team"),
                ArticleCollection("python", "Python"),
            ),
        ),
    )
    private val tool = ListDocsTool(ListDocs(knowledge), ListArticles(articles))

    private fun call(vararg pairs: Pair<String, String>) = tool.call(JsonObject(pairs.associate { (k, v) -> k to JsonPrimitive(v) }))

    private fun CallToolResult.ids(key: String) = structuredContent!![key]!!.jsonArray.map { it.jsonObject["id"]!!.jsonPrimitive.content }

    @Test
    fun `lists documents as before, followed by articles wrapped as reference material`() {
        val result = call()

        result.ids("documents") shouldContainExactly allDocs
        result.ids("articles") shouldContainExactly
            listOf("billing-domain/billing-glossary", "billing-domain/payments/cut-off-times", "python/zen")
        result.text shouldStartWith "Knowledge documents (5):"
        val articlesText = result.text.substringAfter("Articles (3):\n\n")
        articlesText shouldStartWith "<reference-material-"
        articlesText shouldContain "source=\"articles\">\n${ReferenceMaterial.NOTICE}\n\n"
        articlesText shouldContain "- `billing-domain/billing-glossary` billing-glossary (collection: Billing domain, last changed 2026-12-01)\n"
        articlesText shouldContain
            "- `python/zen` The Zen of Python (collection: Python, last changed 2026-12-01): Beautiful is better than ugly.\n"
        articlesText shouldEndWith ">"
        result.structuredContent!!["notice"]!!.jsonPrimitive.content shouldBe ReferenceMaterial.NOTICE
    }

    @Test
    fun `returns derived title and summary and the collection for each article`() {
        val cutOff = call("kind" to "article").structuredContent!!["articles"]!!.jsonArray[1].jsonObject

        cutOff.keys shouldContainExactly setOf("id", "title", "collection", "owner", "summary", "lastChanged", "sourcePath")
        cutOff["title"]!!.jsonPrimitive.content shouldBe "Cut-off times"
        cutOff["summary"]!!.jsonPrimitive.content shouldBe "When captures settle."
        cutOff["collection"]!!.jsonPrimitive.content shouldBe "billing-domain"
        cutOff["owner"]!!.jsonPrimitive.content shouldBe "payments-team"
    }

    @Test
    fun `kind article lists articles only, and a document kind lists documents only`() {
        call("kind" to "Article").let {
            it.ids("documents").shouldBeEmpty()
            it.ids("articles").size shouldBe 3
            it.text shouldStartWith "Articles (3):"
        }
        call("kind" to "guideline").let {
            it.ids("documents") shouldContainExactly listOf("org-review", "java-errors", "kotlin-coroutines", "pay-errors")
            it.ids("articles").shouldBeEmpty()
            it.text shouldNotContain "Articles"
        }
    }

    @Test
    fun `collection lists that collection's articles and combines with kind and owner`() {
        val billing = listOf("billing-domain/billing-glossary", "billing-domain/payments/cut-off-times")

        call("collection" to "billing-domain").ids("articles") shouldContainExactly billing
        call("collection" to "billing-domain").ids("documents").shouldBeEmpty()
        call("collection" to "Billing Domain").ids("articles") shouldContainExactly billing
        call("collection" to "billing-domain", "kind" to "article").ids("articles") shouldContainExactly billing
        call("collection" to "billing-domain", "kind" to "guideline").text shouldBe "No knowledge documents match."
        call("collection" to "billing-domain", "owner" to "payments-team").ids("articles") shouldContainExactly billing
        call("collection" to "python", "owner" to "payments-team").text shouldBe "No knowledge documents match."
    }

    @Test
    fun `owner matches documents by owner and articles by their collection's owner`() {
        val result = call("owner" to "payments-team")

        result.ids("documents") shouldContainExactly listOf("pay-errors")
        result.ids("articles") shouldContainExactly listOf("billing-domain/billing-glossary", "billing-domain/payments/cut-off-times")
        call("owner" to "leads").ids("articles").shouldBeEmpty()
    }

    @Test
    fun `an unknown collection lists the available ones`() {
        val result = call("collection" to "kotlin")

        result.isError shouldBe true
        result.structuredContent!!["error"]!!.jsonPrimitive.content shouldBe "unknown_collection"
        result.text shouldBe "Unknown collection 'kotlin'. Available collections: billing-domain, python."
    }

    @Test
    fun `without articles the listing is the one from before`() {
        val result = ListDocsTool(ListDocs(knowledge)).call(null)

        result.ids("documents") shouldContainExactly allDocs
        result.ids("articles").shouldBeEmpty()
        result.text shouldNotContain "Articles"
        result.structuredContent!!.keys shouldContainExactly setOf("documents", "articles")
    }
}
