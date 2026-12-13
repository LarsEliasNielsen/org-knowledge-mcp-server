package cloud.larn.knowledge.infrastructure.search

import cloud.larn.knowledge.application.SearchEngine
import cloud.larn.knowledge.application.SearchQuery
import cloud.larn.knowledge.domain.Chunk
import cloud.larn.knowledge.domain.ChunkSource
import cloud.larn.knowledge.domain.Slug
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldBeSortedDescending
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import kotlin.test.Test

/**
 * What every [SearchEngine] behind the search-index port must do. A new engine passes by extending this class; only
 * [engine] is engine-specific.
 */
abstract class SearchIndexContract {
    abstract fun engine(): SearchEngine

    protected fun chunk(
        id: String,
        text: String,
        title: String = "Untitled",
        headings: List<String> = emptyList(),
        collection: String? = "misc",
    ) = Chunk(
        id = "$id#0",
        source = if (collection == null) ChunkSource.RULE_DOCUMENT else ChunkSource.ARTICLE,
        documentId = id,
        title = title,
        headingPath = listOf(title) + headings,
        section = Slug.of(headings.lastOrNull() ?: title),
        text = text,
        collection = collection,
        sourcePath = "$id.md",
    )

    private val corpus = listOf(
        chunk("billing/settlement", "Settlement batches close at the daily cut-off.", "Settlement", collection = "billing"),
        chunk("billing/refunds", "Refunds go back to the original payment method.", "Refunds", collection = "billing"),
        chunk("python/zen", "Beautiful is better than ugly. Explicit is better than implicit.", "The Zen of Python", collection = "python"),
        chunk("java-errors", "Never swallow exceptions; log them once where handled.", "Java errors", collection = null),
        chunk("ops/runbook", "Restart the service when the settlement job hangs.", "Runbook", collection = "ops"),
    )
    private val index by lazy { engine().build(corpus) }

    private fun ids(query: String, collection: String? = null, limit: Int = 5) =
        index.search(SearchQuery(query, collection, limit)).map { it.chunk.documentId }

    @Test
    fun `holds every chunk`() {
        index.size shouldBe corpus.size
    }

    @Test
    fun `returns only chunks that match, best first`() {
        val hits = index.search(SearchQuery("settlement"))

        hits.map { it.chunk.documentId } shouldContainExactly listOf("billing/settlement", "ops/runbook")
        hits.map { it.score }.shouldBeSortedDescending()
    }

    @Test
    fun `matches case-insensitively and across singular and plural`() {
        ids("REFUND") shouldContainExactly listOf("billing/refunds")
        ids("exception") shouldContainExactly listOf("java-errors")
        ids("batch") shouldContainExactly listOf("billing/settlement")
    }

    @Test
    fun `reports the words of the chunk that matched`() {
        index.search(SearchQuery("refund payment")).single().matchedWords shouldContainExactlyInAnyOrder setOf("refunds", "payment")
    }

    @Test
    fun `filters to one collection, which leaves documents out`() {
        ids("settlement", collection = "ops") shouldContainExactly listOf("ops/runbook")
        ids("exceptions", collection = "billing").shouldBeEmpty()
    }

    @Test
    fun `limit caps the number of hits`() {
        index.search(SearchQuery("settlement refunds beautiful exceptions", limit = 2)) shouldHaveSize 2
    }

    @Test
    fun `the same query on the same content always ranks the same`() {
        val query = SearchQuery("settlement refunds beautiful exceptions restart")
        val again = engine().build(corpus)

        repeat(3) { index.search(query) shouldBe again.search(query) }
    }

    @Test
    fun `a query of stop words or unknown words finds nothing`() {
        ids("the and of").shouldBeEmpty()
        ids("kubernetes").shouldBeEmpty()
        ids("").shouldBeEmpty()
    }
}
