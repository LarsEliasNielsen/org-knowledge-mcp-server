package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.ArticleValidationResult
import cloud.larn.knowledge.application.KnowledgeError
import cloud.larn.knowledge.application.ValidateArticles
import cloud.larn.knowledge.application.ValidateKnowledgeBase
import cloud.larn.knowledge.application.ValidationResult
import cloud.larn.knowledge.domain.KnowledgeBase
import cloud.larn.knowledge.infrastructure.source.ClasspathArticleSource
import cloud.larn.knowledge.infrastructure.source.ClasspathKnowledgeSource
import cloud.larn.knowledge.infrastructure.source.FileSystemArticleSource
import cloud.larn.knowledge.infrastructure.source.FileSystemKnowledgeSource
import cloud.larn.knowledge.infrastructure.source.InMemoryArticleRepository
import cloud.larn.knowledge.server.config.ServerConfig
import org.slf4j.Logger

class InvalidArticlesException(val errors: List<KnowledgeError>) :
    RuntimeException("Articles have ${errors.size} error(s):\n" + errors.joinToString("\n") { "  $it" })

class InvalidKnowledgeBaseException(val errors: List<KnowledgeError>) :
    RuntimeException("Knowledge base has ${errors.size} error(s):\n" + errors.joinToString("\n") { "  $it" })

/** Loads and validates the knowledge base at startup. Logs every error and throws, so startup fails, if invalid. */
fun loadKnowledgeBase(config: ServerConfig, log: Logger): KnowledgeBase {
    val (source, description) = config.knowledgeDir
        ?.let { FileSystemKnowledgeSource(it) to "directory ${it.toAbsolutePath()}" }
        ?: (ClasspathKnowledgeSource() to "bundled classpath copy")

    return when (val result = ValidateKnowledgeBase(source)()) {
        is ValidationResult.Valid -> result.knowledgeBase.also { kb ->
            log.info("Loaded ${kb.docs.size} knowledge documents (${kb.docs.sumOf { it.rules.size }} rules) from $description")
        }
        is ValidationResult.Invalid -> {
            log.error("Knowledge base from $description has ${result.errors.size} error(s)")
            result.errors.forEach { log.error("  {}", it) }
            throw InvalidKnowledgeBaseException(result.errors)
        }
    }
}

/**
 * Loads and checks the articles at startup, separately from the knowledge base: they never produce rules. Logs every
 * warning, and every error before throwing, so startup fails on a hard error.
 */
fun loadArticles(config: ServerConfig, log: Logger): InMemoryArticleRepository {
    val (source, description) = config.articlesDir
        ?.let { FileSystemArticleSource(it) to "directory ${it.toAbsolutePath()}" }
        ?: (ClasspathArticleSource() to "bundled classpath copy")

    val result = ValidateArticles(source)()
    if (result.warnings.isNotEmpty()) {
        log.warn("Articles from $description have ${result.warnings.size} warning(s)")
        result.warnings.forEach { log.warn("  {}", it) }
    }
    return when (result) {
        is ArticleValidationResult.Valid -> InMemoryArticleRepository(result.library, result.warnings).also {
            log.info("Loaded ${result.library.articles.size} articles in ${result.library.collections.size} collections from $description")
        }
        is ArticleValidationResult.Invalid -> {
            log.error("Articles from $description have ${result.errors.size} error(s)")
            result.errors.forEach { log.error("  {}", it) }
            throw InvalidArticlesException(result.errors)
        }
    }
}
