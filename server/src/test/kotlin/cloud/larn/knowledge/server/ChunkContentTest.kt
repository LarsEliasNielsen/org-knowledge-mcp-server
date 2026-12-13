package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.GetArticle
import cloud.larn.knowledge.application.GetArticleResult
import cloud.larn.knowledge.application.GetDoc
import cloud.larn.knowledge.application.GetDocResult
import cloud.larn.knowledge.application.RuleRepository
import cloud.larn.knowledge.application.ValidateRuleBase
import cloud.larn.knowledge.application.ValidationResult
import cloud.larn.knowledge.application.Visibility
import cloud.larn.knowledge.domain.ArticleId
import cloud.larn.knowledge.domain.Chunk
import cloud.larn.knowledge.domain.ChunkSource
import cloud.larn.knowledge.domain.Chunker
import cloud.larn.knowledge.domain.DocId
import cloud.larn.knowledge.infrastructure.source.ClasspathRuleSource
import cloud.larn.knowledge.server.McpTestSupport.bundledArticles
import io.kotest.matchers.collections.shouldBeEmpty
import kotlin.test.Test

/** The chunker on the content as it ships: the bundled articles and the bundled rule base. */
class ChunkContentTest {
    private val ruleBase = (ValidateRuleBase(ClasspathRuleSource())() as ValidationResult.Valid).ruleBase
    private val chunks: List<Chunk> =
        bundledArticles.current().articles.flatMap(Chunker::chunk) +
            ruleBase.docs.filter(Visibility()::isVisible).flatMap(Chunker::chunk)

    @Test
    fun `every chunk is within the limits (top-level introductions may be smaller), has a heading path and maps to a section the tools return`() {
        val getArticle = GetArticle(bundledArticles)
        val getDoc = GetDoc(RuleRepository { ruleBase })
        val small = chunks.groupBy { it.documentId }.filterValues { it.size > 1 }.values.flatten()
            .filter { Chunker.tokens(it.text) < Chunker.MIN_TOKENS }
        System.err.println(
            "${chunks.size} chunks from ${chunks.map { it.documentId }.distinct().size} documents; " +
                "${small.size} under ${Chunker.MIN_TOKENS} tokens in documents with more than one chunk: " +
                small.joinToString { "${it.id} ${it.headingPath.last()} (${Chunker.tokens(it.text)})" },
        )

        val problems = chunks.mapNotNull { chunk ->
            val section = chunk.section?.value
            val resolves = when (chunk.source) {
                ChunkSource.ARTICLE -> getArticle(chunk.documentId, section).let {
                    it is GetArticleResult.Found || it is GetArticleResult.FoundSection
                }
                ChunkSource.RULE_DOCUMENT -> getDoc(DocId(chunk.documentId), section).let {
                    it is GetDocResult.Found || it is GetDocResult.FoundSection
                }
            }
            when {
                Chunker.tokens(chunk.text) > Chunker.MAX_TOKENS -> "${chunk.id}: ${Chunker.tokens(chunk.text)} tokens"
                chunk.headingPath.isEmpty() -> "${chunk.id}: no heading path"
                // Only a chunk with no parent chunk to merge into may stay under the minimum.
                chunk in small && hasParent(chunk) -> "${chunk.id}: ${Chunker.tokens(chunk.text)} tokens"
                !resolves -> "${chunk.id}: section '$section' does not resolve"
                else -> null
            }
        }
        problems.shouldBeEmpty()
    }

    /**
     * Whether [chunk]'s section sits under another heading it could have merged into. In an article, that is an
     * earlier section at a shallower level; in a rule document, a heading path below the title.
     */
    private fun hasParent(chunk: Chunk): Boolean = when (chunk.source) {
        ChunkSource.RULE_DOCUMENT -> chunk.headingPath.size > 1
        ChunkSource.ARTICLE -> {
            val sections = bundledArticles.current().article(ArticleId(chunk.documentId))?.sections.orEmpty()
            val index = sections.indexOfFirst { it.slug == chunk.section }
            index > 0 && sections.take(index).any { it.level in 1 until sections[index].level }
        }
    }
}
