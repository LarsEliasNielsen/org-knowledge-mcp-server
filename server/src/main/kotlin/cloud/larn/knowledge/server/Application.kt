package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.ArticleRepository
import cloud.larn.knowledge.application.BuildSearchIndex
import cloud.larn.knowledge.application.Glossary
import cloud.larn.knowledge.application.KnowledgeRepository
import cloud.larn.knowledge.application.Visibility
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.TermExtractor
import cloud.larn.knowledge.infrastructure.search.Bm25SearchEngine
import cloud.larn.knowledge.infrastructure.source.InMemoryArticleRepository
import cloud.larn.knowledge.infrastructure.source.InMemoryKnowledgeRepository
import cloud.larn.knowledge.server.config.ServerConfig
import cloud.larn.knowledge.server.config.toServerConfig
import cloud.larn.knowledge.server.http.healthRoute
import cloud.larn.knowledge.server.mcp.KnowledgeTools
import cloud.larn.knowledge.server.mcp.createMcpServer
import io.ktor.server.application.Application
import io.ktor.server.application.log
import io.ktor.server.routing.routing
import io.modelcontextprotocol.kotlin.sdk.server.mcpStatelessStreamableHttp

/** Entry point referenced from `application.yaml`. Fails startup if the knowledge base or the articles are invalid. */
fun Application.module() {
    val config = environment.config.toServerConfig()
    val knowledge = InMemoryKnowledgeRepository(loadKnowledgeBase(config, log))
    val articles = loadArticles(config, log)
    configureServer(config, BuildInfo.load(), knowledge, articles)
}

/**
 * Composition root. Tests call this directly with an explicit config and knowledge base. [articles] defaults to none.
 * Builds the search index over both, once, before serving.
 */
fun Application.configureServer(
    config: ServerConfig,
    buildInfo: BuildInfo,
    knowledge: KnowledgeRepository,
    articles: ArticleRepository = InMemoryArticleRepository(ArticleLibrary.EMPTY),
) {
    val visibility = Visibility(includeDrafts = config.includeDrafts)
    val started = System.nanoTime()
    val glossary = Glossary(articles.current().articles.flatMap(TermExtractor::extract))
    val search = BuildSearchIndex(Bm25SearchEngine(), visibility)(knowledge.current(), articles.current(), glossary.definitions)
    log.info(
        "Indexed ${search.size} chunks and ${glossary.definitions.size} term definitions in " +
            "${(System.nanoTime() - started) / 1_000_000} ms",
    )
    val tools = KnowledgeTools(knowledge, visibility, articles, search, glossary)
    routing {
        healthRoute(buildInfo)
    }
    mcpStatelessStreamableHttp(path = "/mcp", allowedHosts = config.allowedHosts) {
        createMcpServer(buildInfo, knowledge, tools)
    }
}
