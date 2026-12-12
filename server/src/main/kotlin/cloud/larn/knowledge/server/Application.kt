package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.ArticleRepository
import cloud.larn.knowledge.application.BuildSearchIndex
import cloud.larn.knowledge.application.Glossary
import cloud.larn.knowledge.application.RuleRepository
import cloud.larn.knowledge.application.Visibility
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.infrastructure.search.Bm25SearchEngine
import cloud.larn.knowledge.infrastructure.source.InMemoryArticleRepository
import cloud.larn.knowledge.infrastructure.source.InMemoryRuleRepository
import cloud.larn.knowledge.server.config.ServerConfig
import cloud.larn.knowledge.server.config.toServerConfig
import cloud.larn.knowledge.server.http.healthRoute
import cloud.larn.knowledge.server.mcp.ServerTools
import cloud.larn.knowledge.server.mcp.createMcpServer
import io.ktor.server.application.Application
import io.ktor.server.application.log
import io.ktor.server.routing.routing
import io.modelcontextprotocol.kotlin.sdk.server.mcpStatelessStreamableHttp

/** Entry point referenced from `application.yaml`. Fails startup if the rule base or the articles are invalid. */
fun Application.module() {
    val config = environment.config.toServerConfig()
    val rules = InMemoryRuleRepository(loadRuleBase(config, log))
    val articles = loadArticles(config, log)
    configureServer(config, BuildInfo.load(), rules, articles)
}

/**
 * Composition root. Tests call this directly with an explicit config and rule base. [articles] defaults to none.
 * Builds the search index over both, once, before serving.
 */
fun Application.configureServer(
    config: ServerConfig,
    buildInfo: BuildInfo,
    rules: RuleRepository,
    articles: ArticleRepository = InMemoryArticleRepository(ArticleLibrary.EMPTY),
) {
    val visibility = Visibility(includeDrafts = config.includeDrafts)
    val started = System.nanoTime()
    val glossary = Glossary.of(articles.current())
    val search = BuildSearchIndex(Bm25SearchEngine(), visibility)(rules.current(), articles.current(), glossary.definitions)
    log.info(
        "Indexed ${search.size} chunks and ${glossary.definitions.size} term definitions in " +
            "${(System.nanoTime() - started) / 1_000_000} ms",
    )
    val tools = ServerTools(rules, visibility, articles, search, glossary)
    routing {
        healthRoute(buildInfo)
    }
    mcpStatelessStreamableHttp(path = "/mcp", allowedHosts = config.allowedHosts) {
        createMcpServer(buildInfo, rules, tools)
    }
}
