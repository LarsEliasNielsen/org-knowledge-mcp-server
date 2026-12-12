package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.ArticleRepository
import cloud.larn.knowledge.application.ArticleValidationResult
import cloud.larn.knowledge.application.Glossary
import cloud.larn.knowledge.application.ValidateArticles
import cloud.larn.knowledge.application.ValidateRuleBase
import cloud.larn.knowledge.application.ValidationResult
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.RuleBase
import cloud.larn.knowledge.infrastructure.source.ClasspathArticleSource
import cloud.larn.knowledge.infrastructure.source.ClasspathRuleSource
import cloud.larn.knowledge.infrastructure.source.FileSystemRuleSource
import cloud.larn.knowledge.infrastructure.source.InMemoryArticleRepository
import cloud.larn.knowledge.infrastructure.source.InMemoryRuleRepository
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

/** Shared setup for MCP integration tests against the fixture rule base in `fixtures/kb`. */
object McpTestSupport {
    val buildInfo = BuildInfo("knowledge-mcp-server", "abc123")

    val fixtureRuleBase: RuleBase by lazy {
        val root = Path.of(checkNotNull(McpTestSupport::class.java.getResource("/fixtures/kb")).toURI())
        when (val result = ValidateRuleBase(FileSystemRuleSource(root))()) {
            is ValidationResult.Valid -> result.ruleBase
            is ValidationResult.Invalid -> error("Fixture rule base is invalid:\n" + result.errors.joinToString("\n"))
        }
    }

    /** Starts the server on the fixture rule base and runs [block] with a connected MCP client. */
    fun mcpTest(
        includeDrafts: Boolean = false,
        articles: ArticleRepository = InMemoryArticleRepository(ArticleLibrary.EMPTY),
        block: suspend (Client) -> Unit,
    ) = testApplication {
        application {
            configureServer(
                ServerConfig(allowedHosts = listOf("localhost"), includeDrafts = includeDrafts),
                buildInfo,
                InMemoryRuleRepository(fixtureRuleBase),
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

    /** The repo's rules/ as bundled into the server. */
    val bundledRuleBase: RuleBase by lazy {
        when (val result = ValidateRuleBase(ClasspathRuleSource())()) {
            is ValidationResult.Valid -> result.ruleBase
            is ValidationResult.Invalid -> error("Bundled rule base is invalid:\n" + result.errors.joinToString("\n"))
        }
    }

    /** The definitions the server builds from the bundled articles. */
    val bundledGlossary: Glossary by lazy { Glossary.of(bundledArticles.current()) }

    val CallToolResult.text: String get() = content.filterIsInstance<TextContent>().joinToString("\n") { it.text }
}
