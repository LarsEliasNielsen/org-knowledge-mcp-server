package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.ArticleRepository
import cloud.larn.knowledge.application.ArticleValidationResult
import cloud.larn.knowledge.application.Glossary
import cloud.larn.knowledge.application.ValidateArticles
import cloud.larn.knowledge.application.ValidateKnowledgeBase
import cloud.larn.knowledge.application.ValidationResult
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.KnowledgeBase
import cloud.larn.knowledge.domain.TermExtractor
import cloud.larn.knowledge.infrastructure.source.ClasspathArticleSource
import cloud.larn.knowledge.infrastructure.source.ClasspathKnowledgeSource
import cloud.larn.knowledge.infrastructure.source.FileSystemKnowledgeSource
import cloud.larn.knowledge.infrastructure.source.InMemoryArticleRepository
import cloud.larn.knowledge.infrastructure.source.InMemoryKnowledgeRepository
import cloud.larn.knowledge.server.config.ServerConfig
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.sse.SSE
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.server.testing.testApplication
import io.modelcontextprotocol.kotlin.sdk.client.Client
import io.modelcontextprotocol.kotlin.sdk.client.mcpStreamableHttp
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import java.nio.file.Path

/** Shared setup for MCP integration tests against the fixture knowledge base in `fixtures/kb`. */
object McpTestSupport {
    val buildInfo = BuildInfo("knowledge-mcp-server", "abc123")

    val fixtureKnowledgeBase: KnowledgeBase by lazy {
        val root = Path.of(checkNotNull(McpTestSupport::class.java.getResource("/fixtures/kb")).toURI())
        when (val result = ValidateKnowledgeBase(FileSystemKnowledgeSource(root))()) {
            is ValidationResult.Valid -> result.knowledgeBase
            is ValidationResult.Invalid -> error("Fixture knowledge base is invalid:\n" + result.errors.joinToString("\n"))
        }
    }

    /** Starts the server on the fixture knowledge base and runs [block] with a connected MCP client. */
    fun mcpTest(
        includeDrafts: Boolean = false,
        articles: ArticleRepository = InMemoryArticleRepository(ArticleLibrary.EMPTY),
        block: suspend (Client) -> Unit,
    ) = testApplication {
        application {
            configureServer(
                ServerConfig(allowedHosts = listOf("localhost"), includeDrafts = includeDrafts),
                buildInfo,
                InMemoryKnowledgeRepository(fixtureKnowledgeBase),
                articles,
            )
        }
        // Ktor's test engine sends no Host header, unlike real HTTP clients.
        val http = createClient {
            install(SSE)
            defaultRequest { header(HttpHeaders.Host, "localhost") }
        }
        val client = http.mcpStreamableHttp("/mcp")
        try {
            block(client)
        } finally {
            client.close()
        }
    }

    /** The repo's articles/ as bundled into the server. */
    val bundledArticles: InMemoryArticleRepository by lazy {
        when (val result = ValidateArticles(ClasspathArticleSource())()) {
            is ArticleValidationResult.Valid -> InMemoryArticleRepository(result.library, result.warnings)
            is ArticleValidationResult.Invalid -> error("Bundled articles are invalid:\n" + result.errors.joinToString("\n"))
        }
    }

    /** The repo's knowledge/ as bundled into the server. */
    val bundledKnowledgeBase: KnowledgeBase by lazy {
        when (val result = ValidateKnowledgeBase(ClasspathKnowledgeSource())()) {
            is ValidationResult.Valid -> result.knowledgeBase
            is ValidationResult.Invalid -> error("Bundled knowledge base is invalid:\n" + result.errors.joinToString("\n"))
        }
    }

    /** The definitions the server builds from the bundled articles. */
    val bundledGlossary: Glossary by lazy { Glossary(bundledArticles.current().articles.flatMap(TermExtractor::extract)) }

    val CallToolResult.text: String get() = content.filterIsInstance<TextContent>().joinToString("\n") { it.text }
}
