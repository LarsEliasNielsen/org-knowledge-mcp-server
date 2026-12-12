package cloud.larn.knowledge.server.mcp.tools

import cloud.larn.knowledge.application.ArticleEntry
import cloud.larn.knowledge.application.ArticleRepository
import cloud.larn.knowledge.application.GetDoc
import cloud.larn.knowledge.application.GetDocResult
import cloud.larn.knowledge.application.ListArticles
import cloud.larn.knowledge.application.ListDocs
import cloud.larn.knowledge.domain.DocId
import cloud.larn.knowledge.domain.DocStatus
import cloud.larn.knowledge.domain.Kind
import cloud.larn.knowledge.domain.KnowledgeDoc
import io.modelcontextprotocol.kotlin.sdk.types.CallToolResult
import io.modelcontextprotocol.kotlin.sdk.types.Tool
import io.modelcontextprotocol.kotlin.sdk.types.ToolAnnotations
import io.modelcontextprotocol.kotlin.sdk.types.ToolSchema
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

private val READ_ONLY = ToolAnnotations(readOnlyHint = true, openWorldHint = false)

/**
 * `list_docs(kind?, owner?, collection?)`: the catalogue of knowledge documents and articles, with summaries.
 *
 * `kind: article` or a `collection` lists articles only; any other kind lists documents only; `owner` filters both,
 * matching an article by its collection's owner. Article titles and summaries are wrapped as [ReferenceMaterial].
 */
class ListDocsTool(
    private val listDocs: ListDocs,
    private val listArticles: ListArticles = ListArticles(ArticleRepository.EMPTY),
    private val referenceMaterial: ReferenceMaterial = ReferenceMaterial(),
) {
    val definition = Tool(
        name = NAME,
        title = "List knowledge documents",
        description = "Lists the organization's knowledge documents (guidelines, architecture docs, ADRs, library and " +
            "service docs) with id, kind, layer, scope, owner and summary, followed by documentation articles with " +
            "id, title, collection and summary. Use get_doc to read a document and get_article to read an article.",
        inputSchema = ToolSchema(
            properties = buildJsonObject {
                put("kind", stringProperty("Only documents of this kind, or only articles.", KINDS))
                put("owner", stringProperty("Only documents owned by this owner, e.g. java-guild, and articles whose collection it owns."))
                put("collection", stringProperty("Only articles in this collection, e.g. billing-domain."))
            },
        ),
        annotations = READ_ONLY,
    )

    fun call(arguments: JsonObject?): CallToolResult = toolCall {
        val args = ToolArguments(arguments, setOf("kind", "owner", "collection"))
        val kindArg = args.string("kind")?.trim()?.lowercase()?.also {
            if (it !in KINDS) throw ToolInputException("Invalid kind '${args.string("kind")}': expected one of ${KINDS.joinToString()}")
        }
        val owner = args.string("owner")?.trim()
        val collection = args.string("collection")?.takeIf { it.isNotBlank() }?.let { name ->
            listArticles.collection(name) ?: return@toolCall unknownCollection(name)
        }

        val articlesOnly = kindArg == ARTICLE || collection != null
        val docs = if (articlesOnly) emptyList() else listDocs(Kind.entries.firstOrNull { lowercaseName(it) == kindArg }, owner)
        val articles = if (kindArg == null || kindArg == ARTICLE) listArticles(collection, owner) else emptyList()

        toolResult(
            render(docs, articles),
            buildJsonObject {
                putJsonArray("documents") { docs.forEach { add(it.summaryJson()) } }
                putJsonArray("articles") { articles.forEach { add(it.summaryJson()) } }
                if (articles.isNotEmpty()) put("notice", ReferenceMaterial.NOTICE)
            },
        )
    }

    private fun unknownCollection(name: String): CallToolResult {
        val names = listArticles.collections().map { it.name }
        val listing = if (names.isEmpty()) "There are no article collections." else "Available collections: ${names.joinToString()}."
        return toolError("unknown_collection", "Unknown collection '$name'. $listing") {
            put("collection", name)
            put("availableCollections", jsonStrings(names))
        }
    }

    private fun render(docs: List<KnowledgeDoc>, articles: List<ArticleEntry>): String {
        if (docs.isEmpty() && articles.isEmpty()) return "No knowledge documents match."
        val sections = mutableListOf<String>()
        if (docs.isNotEmpty()) {
            sections += "Knowledge documents (${docs.size}):\n\n" + docs.joinToString("\n") { doc ->
                val status = if (doc.status == DocStatus.ACTIVE) "" else ", ${lowercaseName(doc.status)}"
                "- `${doc.id}` ${doc.title} (${lowercaseName(doc.kind)}, ${lowercaseName(doc.layer)} layer, " +
                    "scope: ${doc.scope.describe()}$status): ${doc.summary}"
            }
        }
        if (articles.isNotEmpty()) {
            sections += "Articles (${articles.size}):\n\n" + referenceMaterial.wrap(
                mapOf("source" to ReferenceMaterial.ROOT),
                articles.joinToString("\n") { (article, collection) ->
                    val details = listOfNotNull("collection: ${collection.title}", article.lastChanged?.let { "last changed $it" })
                    "- `${article.id}` ${article.title ?: article.id.name} (${details.joinToString(", ")})" +
                        (article.summary?.let { ": $it" } ?: "")
                },
            )
        }
        return sections.joinToString("\n\n")
    }

    private fun ArticleEntry.summaryJson() = buildJsonObject {
        put("id", article.id.value)
        article.title?.let { put("title", it) }
        put("collection", collection.name)
        collection.owner?.let { put("owner", it) }
        article.summary?.let { put("summary", it) }
        article.lastChanged?.let { put("lastChanged", it.toString()) }
        put("sourcePath", "${ReferenceMaterial.ROOT}/${article.sourcePath}")
    }

    companion object {
        const val NAME = "list_docs"
        const val ARTICLE = "article"
        private val KINDS = Kind.entries.map(::lowercaseName) + ARTICLE
    }
}

/** `get_doc(id, section?)`: one document's Markdown, or one H2 section of it. */
class GetDocTool(private val getDoc: GetDoc) {
    val definition = Tool(
        name = NAME,
        title = "Get a knowledge document",
        description = "Returns the Markdown of one knowledge document, or of one H2 section when `section` is given " +
            "(slug such as logging-and-context, or the heading text). Deprecated rules appear with their status.",
        inputSchema = ToolSchema(
            properties = buildJsonObject {
                put("id", stringProperty("Document id, e.g. java-error-handling (see list_docs)."))
                put("section", stringProperty("Optional H2 section: slug or heading text."))
            },
            required = listOf("id"),
        ),
        annotations = READ_ONLY,
    )

    fun call(arguments: JsonObject?): CallToolResult = toolCall {
        val args = ToolArguments(arguments, setOf("id", "section"))
        val rawId = args.requiredString("id").trim()
        val id = DocId.parseOrNull(rawId) ?: return@toolCall unknownDoc(rawId)

        when (val result = getDoc(id, args.string("section")?.takeIf { it.isNotBlank() })) {
            is GetDocResult.Found -> toolResult(
                "${result.doc.headerLine()}\n\n${result.doc.markdown.trim()}",
                docJson(result.doc, section = null, markdown = result.doc.markdown.trim()),
            )
            is GetDocResult.FoundSection -> toolResult(
                "${result.doc.headerLine()}\n\n${result.section.markdown}",
                docJson(result.doc, section = result.section.slug.value, markdown = result.section.markdown),
            )
            is GetDocResult.UnknownDoc -> unknownDoc(rawId)
            is GetDocResult.DraftNotServed -> toolError(
                "draft_not_served",
                "Document '${result.id}' is a draft and not served. Drafts are served only when the server runs with " +
                    "INCLUDE_DRAFTS=true.",
            ) { put("id", result.id.value) }
            is GetDocResult.UnknownSection -> {
                val slugs = result.available.map { it.slug.value }
                val listing = if (slugs.isEmpty()) "It has no H2 sections." else "Available sections: ${slugs.joinToString()}."
                toolError("unknown_section", "Document '${result.doc.id}' has no section '${result.requested}'. $listing") {
                    put("id", result.doc.id.value)
                    put("availableSections", jsonStrings(slugs))
                }
            }
        }
    }

    private fun unknownDoc(id: String) =
        toolError("unknown_doc", "Unknown document '$id'. Use list_docs to see the available documents.") { put("id", id) }

    private fun docJson(doc: KnowledgeDoc, section: String?, markdown: String) = buildJsonObject {
        put("document", doc.summaryJson())
        put("related", jsonStrings(doc.related.map { it.value }))
        putJsonArray("sections") {
            doc.sections.forEach { addJsonObject { put("slug", it.slug.value); put("heading", it.heading) } }
        }
        putJsonArray("rules") {
            doc.rules.forEach { rule ->
                addJsonObject {
                    put("id", rule.id.value)
                    put("title", rule.title)
                    put("status", lowercaseName(rule.status))
                    rule.supersededBy?.let { put("supersededBy", it.value) }
                }
            }
        }
        section?.let { put("section", it) }
        put("markdown", markdown)
    }

    companion object {
        const val NAME = "get_doc"
    }
}
