package cloud.larn.knowledge.infrastructure.source

import cloud.larn.knowledge.application.ArticleRepository
import cloud.larn.knowledge.application.KnowledgeError
import cloud.larn.knowledge.domain.ArticleLibrary
import java.util.concurrent.atomic.AtomicReference

/**
 * Holds the served articles and their load warnings, loaded once at startup and shared by every request, like
 * [InMemoryKnowledgeRepository].
 */
class InMemoryArticleRepository(initial: ArticleLibrary, warnings: List<KnowledgeError> = emptyList()) : ArticleRepository {
    private val ref = AtomicReference(initial to warnings)

    override fun current(): ArticleLibrary = ref.get().first

    override fun warnings(): List<KnowledgeError> = ref.get().second
}
