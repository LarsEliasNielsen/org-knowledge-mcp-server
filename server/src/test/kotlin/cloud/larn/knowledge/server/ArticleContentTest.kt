package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.ArticleValidationResult
import cloud.larn.knowledge.application.ValidateArticles
import cloud.larn.knowledge.infrastructure.source.ClasspathArticleSource
import io.kotest.matchers.collections.shouldNotBeEmpty
import kotlin.test.Test
import kotlin.test.fail

/**
 * Gate for the repo's articles/ folder: validates the copy bundled into the server, exactly as it ships. Fails the
 * build on a hard error, listing every one. Warnings are printed to the build output and never fail it.
 */
class ArticleContentTest {
    @Test
    fun `bundled articles have no hard errors`() {
        val result = ValidateArticles(ClasspathArticleSource())()
        if (result.warnings.isNotEmpty()) {
            System.err.println(
                "articles/ has ${result.warnings.size} warning(s):\n" + result.warnings.joinToString("\n") { "  $it" },
            )
        }
        when (result) {
            is ArticleValidationResult.Valid -> result.library.articles.shouldNotBeEmpty()
            is ArticleValidationResult.Invalid -> fail(
                "articles/ has ${result.errors.size} error(s):\n" + result.errors.joinToString("\n") { "  $it" },
            )
        }
    }
}
