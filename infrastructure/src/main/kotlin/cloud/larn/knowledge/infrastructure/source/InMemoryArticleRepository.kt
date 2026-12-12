package cloud.larn.knowledge.infrastructure.source

import cloud.larn.knowledge.application.ArticleRepository
import cloud.larn.knowledge.domain.ArticleLibrary
import java.util.concurrent.atomic.AtomicReference

/** Holds the served articles, loaded once at startup and shared by every request, like [InMemoryKnowledgeRepository]. */
class InMemoryArticleRepository(initial: ArticleLibrary) : ArticleRepository {
    private val ref = AtomicReference(initial)

    override fun current(): ArticleLibrary = ref.get()
}
