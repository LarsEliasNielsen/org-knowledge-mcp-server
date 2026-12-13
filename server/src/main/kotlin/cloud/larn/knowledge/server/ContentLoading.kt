package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.ArticleValidationResult
import cloud.larn.knowledge.application.ContentError
import cloud.larn.knowledge.application.ValidateArticles
import cloud.larn.knowledge.application.ValidateRuleBase
import cloud.larn.knowledge.application.ValidationResult
import cloud.larn.knowledge.domain.RuleBase
import cloud.larn.knowledge.infrastructure.source.ClasspathArticleSource
import cloud.larn.knowledge.infrastructure.source.ClasspathRuleSource
import cloud.larn.knowledge.infrastructure.source.FileSystemArticleSource
import cloud.larn.knowledge.infrastructure.source.FileSystemRuleSource
import cloud.larn.knowledge.infrastructure.source.InMemoryArticleRepository
import cloud.larn.knowledge.server.config.ServerConfig
import org.slf4j.Logger

class InvalidArticlesException(val errors: List<ContentError>) :
    RuntimeException("Articles have ${errors.size} error(s):\n" + errors.joinToString("\n") { "  $it" })

class InvalidRuleBaseException(val errors: List<ContentError>) :
    RuntimeException("Rule base has ${errors.size} error(s):\n" + errors.joinToString("\n") { "  $it" })

/** Loads and validates the rule base at startup. Logs every error and throws, so startup fails, if invalid. */
fun loadRuleBase(config: ServerConfig, log: Logger): RuleBase {
    val (source, description) = config.rulesDir
        ?.let { FileSystemRuleSource(it) to "directory ${it.toAbsolutePath()}" }
        ?: (ClasspathRuleSource() to "bundled classpath copy")

    return when (val result = ValidateRuleBase(source)()) {
        is ValidationResult.Valid -> result.ruleBase.also { kb ->
            log.info("Loaded ${kb.docs.size} rule documents (${kb.docs.sumOf { it.rules.size }} rules) from $description")
        }
        is ValidationResult.Invalid -> {
            log.error("Rule base from $description has ${result.errors.size} error(s)")
            result.errors.forEach { log.error("  {}", it) }
            throw InvalidRuleBaseException(result.errors)
        }
    }
}

/**
 * Loads and checks the articles at startup, separately from the rule base: they never produce rules. Logs every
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
