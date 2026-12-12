package cloud.larn.knowledge.infrastructure.search

import cloud.larn.knowledge.application.SearchEngine
import cloud.larn.knowledge.application.SearchQuery
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.doubles.shouldBeGreaterThan
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class Bm25SearchEngineTest : SearchIndexContract() {
    override fun engine(): SearchEngine = Bm25SearchEngine()

    private fun ranking(query: String, vararg chunks: cloud.larn.knowledge.domain.Chunk) =
        Bm25SearchEngine().build(chunks.toList()).search(SearchQuery(query)).map { it.chunk.documentId }

    @Test
    fun `boosts title over headings over terms over body`() {
        val filler = "Plain text about other things entirely."
        ranking(
            "ledger",
            chunk("body", "The ledger records entries. $filler"),
            chunk("terms", filler).copy(terms = listOf("ledger")),
            chunk("headings", filler, headings = listOf("Ledger")),
            chunk("title", filler, title = "Ledger"),
        ) shouldContainExactly listOf("title", "headings", "terms", "body")
    }

    @Test
    fun `a rare term outweighs a common one`() {
        ranking(
            "payment chargeback",
            chunk("common", "Payment payment payment flow."),
            chunk("rare", "Chargeback handling."),
            chunk("other1", "Payment status."),
            chunk("other2", "Payment retries."),
        ).first() shouldBe "rare"
    }

    @Test
    fun `term frequency saturates and long text is dampened`() {
        val engine = Bm25SearchEngine()
        val score = { text: String -> engine.build(listOf(chunk("a", text), chunk("b", "unrelated"))).search(SearchQuery("ledger")).single().score }

        val once = score("ledger entry")
        val twice = score("ledger ledger entry")
        val tenTimes = score(List(10) { "ledger" }.joinToString(" ") + " entry")
        twice shouldBeGreaterThan once
        (tenTimes - twice) shouldBeGreaterThan 0.0
        (twice - once) shouldBeGreaterThan (tenTimes - twice) / 8

        ranking("ledger", chunk("long", "Ledger " + "words ".repeat(200)), chunk("short", "Ledger entry.")).first() shouldBe "short"
    }

    @Test
    fun `the analyzer folds plurals and drops stop words`() {
        listOf("policies", "batches", "classes", "tokens", "status", "analysis", "news").map(Analyzer::stem) shouldContainExactly
            listOf("policy", "batch", "class", "token", "status", "analysis", "new")
        Analyzer.analyze("What is the cut-off for EUR payments?").map { it.term } shouldContainExactly
            listOf("cut", "off", "eur", "payment")
    }
}
