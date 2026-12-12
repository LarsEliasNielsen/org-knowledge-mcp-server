package cloud.larn.knowledge.server.mcp.tools

import cloud.larn.knowledge.application.ArticleRepository
import cloud.larn.knowledge.domain.KnowledgeBase
import cloud.larn.knowledge.server.BuildInfo
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.TextContent
import io.modelcontextprotocol.kotlin.sdk.types.Tool
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Returns the server name, the content version (git SHA) it was built from, the size of its knowledge base, how
 * many articles it serves with the warnings found when they were loaded (the same lines the build prints), and how
 * many chunks its search index holds.
 */
object ServerInfoTool {
    const val NAME = "server_info"

    val definition = Tool(
        name = NAME,
        title = "Server info",
        description = "Returns the knowledge server's name, the content version (git SHA) it serves, " +
            "how many documents, rules, articles and search chunks it holds, and the article warnings found at load.",
        inputSchema = ToolSchema(),
        outputSchema = ToolSchema(
            properties = buildJsonObject {
                putJsonObject("name") { put("type", "string") }
                putJsonObject("version") { put("type", "string") }
                putJsonObject("documents") { put("type", "integer") }
                putJsonObject("rules") { put("type", "integer") }
                putJsonObject("articles") { put("type", "integer") }
                putJsonObject("chunks") { put("type", "integer") }
                putJsonObject("articleWarnings") {
                    put("type", "array")
                    putJsonObject("items") { put("type", "string") }
                }
            },
            required = listOf("name", "version", "documents", "rules", "articles", "chunks", "articleWarnings"),
        ),
        annotations = ToolAnnotations(readOnlyHint = true, openWorldHint = false),
    )

    fun call(
        buildInfo: BuildInfo,
        knowledgeBase: KnowledgeBase,
        articles: ArticleRepository = ArticleRepository.EMPTY,
        chunks: Int = 0,
        referenceMaterial: ReferenceMaterial = ReferenceMaterial(),
    ): CallToolResult {
        val documents = knowledgeBase.docs.size
        val rules = knowledgeBase.docs.sumOf { it.rules.size }
        val articleCount = articles.current().articles.size
        val warnings = articles.warnings().map { it.toString() }
        val summary = "${buildInfo.name} ${buildInfo.version}: $documents documents, $rules rules, $articleCount articles, $chunks chunks"
        // Warnings quote headings and links from articles, so they are wrapped like any other article text.
        val text = if (warnings.isEmpty()) {
            summary
        } else {
            "$summary\n\nArticle warnings (${warnings.size}):\n\n" +
                referenceMaterial.wrap(mapOf("source" to ReferenceMaterial.ROOT), warnings.joinToString("\n") { "- $it" })
        }
        return CallToolResult(
            content = listOf(TextContent(text)),
            structuredContent = buildJsonObject {
                put("name", buildInfo.name)
                put("version", buildInfo.version)
                put("documents", documents)
                put("rules", rules)
                put("articles", articleCount)
                put("chunks", chunks)
                put("articleWarnings", jsonStrings(warnings))
            },
        )
    }
}
