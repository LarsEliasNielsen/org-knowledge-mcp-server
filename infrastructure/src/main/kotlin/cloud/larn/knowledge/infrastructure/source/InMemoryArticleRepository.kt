package cloud.larn.knowledge.infrastructure.source

import cloud.larn.knowledge.application.ArticleRepository
import cloud.larn.knowledge.application.ContentError
import cloud.larn.knowledge.domain.ArticleLibrary
import java.util.concurrent.atomic.AtomicReference

/**
 * Holds the served articles and their load warnings, loaded once at startup and shared by every request, like
 * [InMemoryRuleRepository].
 */
class InMemoryArticleRepository(initial: ArticleLibrary, warnings: List<ContentError> = emptyList()) : ArticleRepository {
    private val ref = AtomicReference(initial to warnings)

    override fun current(): ArticleLibrary = ref.get().first

    override fun warnings(): List<ContentError> = ref.get().second
}
