package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.ArticleRepository
import cloud.larn.knowledge.application.KnowledgeRepository
import cloud.larn.knowledge.application.Visibility
import cloud.larn.knowledge.domain.ArticleLibrary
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
    val articles = InMemoryArticleRepository(loadArticles(config, log))
    configureServer(config, BuildInfo.load(), knowledge, articles)
}

/**
 * Composition root. Tests call this directly with an explicit config and knowledge base. [articles] is loaded and held
 * here for the article tools; it defaults to none.
 */
fun Application.configureServer(
    config: ServerConfig,
    buildInfo: BuildInfo,
    knowledge: KnowledgeRepository,
    articles: ArticleRepository = InMemoryArticleRepository(ArticleLibrary.EMPTY),
) {
    val tools = KnowledgeTools(knowledge, Visibility(includeDrafts = config.includeDrafts))
    routing {
        healthRoute(buildInfo)
    }
    mcpStatelessStreamableHttp(path = "/mcp", allowedHosts = config.allowedHosts) {
        createMcpServer(buildInfo, knowledge, tools)
    }
}
