package cloud.larn.knowledge.server.mcp.tools

import cloud.larn.knowledge.application.KnowledgeError
import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleCollection
import cloud.larn.knowledge.domain.ArticleId
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.DocId
import cloud.larn.knowledge.domain.DocStatus
import cloud.larn.knowledge.domain.Kind
import cloud.larn.knowledge.domain.KnowledgeBase
import cloud.larn.knowledge.domain.KnowledgeDoc
import cloud.larn.knowledge.domain.Layer
import cloud.larn.knowledge.domain.Rule
import cloud.larn.knowledge.domain.RuleId
import cloud.larn.knowledge.domain.Scope
import cloud.larn.knowledge.infrastructure.source.InMemoryArticleRepository
import cloud.larn.knowledge.server.BuildInfo
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldStartWith
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test

class ServerInfoToolTest {
    private val buildInfo = BuildInfo("knowledge-mcp-server", "abc123")

    @Test
    fun `is declared read-only`() {
        ServerInfoTool.definition.annotations?.readOnlyHint shouldBe true
    }

    @Test
    fun `returns name, version and knowledge base size as text and structured content`() {
        val doc = KnowledgeDoc(
            id = DocId("org-a"),
            title = "A",
            kind = Kind.GUIDELINE,
            layer = Layer.ORG,
            scope = Scope.EVERYONE,
            owner = "owner",
            status = DocStatus.ACTIVE,
            summary = "Summary.",
            rules = listOf(Rule(RuleId("ORG-A-001"), "One", ""), Rule(RuleId("ORG-A-002"), "Two", "")),
            sourcePath = "org/a.md",
        )

        val result = ServerInfoTool.call(buildInfo, KnowledgeBase(listOf(doc)))

        result.isError shouldBe null
        result.content shouldBe listOf(TextContent("knowledge-mcp-server abc123: 1 documents, 2 rules, 0 articles, 0 chunks"))
        result.structuredContent shouldBe buildJsonObject {
            put("name", "knowledge-mcp-server")
            put("version", "abc123")
            put("documents", 1)
            put("rules", 2)
            put("articles", 0)
            put("chunks", 0)
            put("articleWarnings", buildJsonArray {})
        }
    }

    @Test
    fun `reports the article count and every article warning, wrapped as reference material`() {
        val warning = KnowledgeError("python/notes.md", 1, "No heading: the title is taken from the first line")
        val articles = InMemoryArticleRepository(
            ArticleLibrary(
                listOf(Article(ArticleId("python/notes"), sourcePath = "python/notes.md")),
                listOf(ArticleCollection("python", "Python")),
            ),
            listOf(warning),
        )

        val result = ServerInfoTool.call(buildInfo, KnowledgeBase.EMPTY, articles)

        result.structuredContent!!["articles"] shouldBe JsonPrimitive(1)
        result.structuredContent!!["articleWarnings"] shouldBe buildJsonArray { add(warning.toString()) }
        val text = (result.content.single() as TextContent).text
        text shouldStartWith "knowledge-mcp-server abc123: 0 documents, 0 rules, 1 articles, 0 chunks\n\nArticle warnings (1):\n\n<reference-material-"
        text shouldContain "\n- python/notes.md:1: No heading: the title is taken from the first line\n</reference-material-"
    }
}
