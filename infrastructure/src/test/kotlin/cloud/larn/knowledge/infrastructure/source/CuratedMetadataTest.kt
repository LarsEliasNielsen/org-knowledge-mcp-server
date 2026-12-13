package cloud.larn.knowledge.infrastructure.source

import cloud.larn.knowledge.application.BuildSearchIndex
import cloud.larn.knowledge.application.Glossary
import cloud.larn.knowledge.application.SearchQuery
import cloud.larn.knowledge.domain.ArticleId
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.RuleBase
import cloud.larn.knowledge.domain.Slug
import cloud.larn.knowledge.domain.TermOrigin
import cloud.larn.knowledge.infrastructure.search.Bm25SearchEngine
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.writeText
import kotlin.test.Test

/** Topics, aliases and glossary entries in `_collection.yaml`. */
class CuratedMetadataTest {
    @TempDir
    lateinit var root: Path

    private fun write(path: String, content: String) {
        root.resolve(path).also { it.parent.createDirectories() }.writeText(content)
    }

    private fun billing(collectionFile: String) {
        write("billing/_collection.yaml", collectionFile)
        write("billing/payments/Cut-off times.md", "# Cut-off times\n\nPayments settle daily.\n\n## Weekends\n\nNo settlement on Sundays.\n")
        write("billing/Refunds.md", "# Refunds\n\nMoney goes back.\n")
    }

    private val curated = """
        title: Billing
        articles:
          payments/cut-off-times:
            topics: [settlement window]
            aliases: [closing time, cutoff]
          Refunds.md:
            aliases: [chargebacks]
        glossary:
          - term: PSP
            expansion: Payment Service Provider
            aliases: [payment processor]
            definition: The company that charges cards for us.
            article: payments/cut-off-times
            section: weekends
          - term: Payout
            definition: Money the PSP sends to our bank.
    """.trimIndent()

    @Test
    fun `topics and aliases land on their articles, glossary entries on the collection`() {
        billing(curated)

        val load = FileSystemArticleSource(root).load()

        load.errors.shouldBeEmpty()
        load.warnings.shouldBeEmpty()
        val cutOff = load.articles.single { it.id == ArticleId("billing/payments/cut-off-times") }
        cutOff.topics shouldBe listOf("settlement window")
        cutOff.aliases shouldBe listOf("closing time", "cutoff")
        load.articles.single { it.id == ArticleId("billing/refunds") }.aliases shouldBe listOf("chargebacks")

        val glossary = load.collections.single().glossary
        glossary.map { it.term } shouldContainExactly listOf("PSP", "Payout")
        glossary.first().let {
            it.origin shouldBe TermOrigin.CURATED
            it.articleId shouldBe ArticleId("billing/payments/cut-off-times")
            it.section shouldBe Slug("weekends")
            it.sourcePath shouldBe "billing/_collection.yaml"
            it.aliases shouldBe listOf("payment processor")
        }
        glossary.last().articleId shouldBe null
    }

    @Test
    fun `a query using an alias or topic finds its article, and glossary entries come back from define_term`() {
        billing(curated)
        val load = FileSystemArticleSource(root).load()
        val library = ArticleLibrary(load.articles, load.collections)
        val index = BuildSearchIndex(Bm25SearchEngine())(RuleBase.EMPTY, library)

        index.search(SearchQuery("closing time")).first().chunk.documentId shouldBe "billing/payments/cut-off-times"
        index.search(SearchQuery("settlement window")).first().chunk.documentId shouldBe "billing/payments/cut-off-times"
        index.search(SearchQuery("chargebacks")).first().chunk.documentId shouldBe "billing/refunds"
        index.search(SearchQuery("payment processor")).first().chunk.documentId shouldBe "billing/payments/cut-off-times"

        val glossary = Glossary.of(library)
        glossary.define("psp").single().definition shouldBe "The company that charges cards for us."
        glossary.define("Payment Service Providers").single().term shouldBe "PSP"
        glossary.define("payment processor").single().term shouldBe "PSP"
        glossary.define("payouts").single().term shouldBe "Payout"
    }

    @Test
    fun `entries pointing to an unknown article or section are warnings`() {
        billing(
            "articles:\n  payments/renamed-page:\n    topics: [x]\n" +
                "glossary:\n  - term: PSP\n    definition: Charges cards.\n    article: gone\n" +
                "  - term: Weekend\n    definition: Saturday and Sunday.\n    article: payments/cut-off-times\n    section: holidays\n",
        )

        val load = FileSystemArticleSource(root).load()

        load.errors.shouldBeEmpty()
        load.warnings.map { it.message } shouldContainExactly listOf(
            "Unknown article 'payments/renamed-page' in articles: its topics and aliases are not used",
            "Unknown article 'gone' for glossary term 'PSP'",
            "Unknown section 'holidays' in billing/payments/cut-off-times for glossary term 'Weekend'",
        )
        load.collections.single().glossary.map { it.term to it.articleId?.value } shouldContainExactly
            listOf("PSP" to null, "Weekend" to "billing/payments/cut-off-times")
    }

    @Test
    fun `malformed entries are hard errors`() {
        billing("glossary:\n  - term: PSP\n")
        FileSystemArticleSource(root).load().errors.single().let {
            it.path shouldBe "billing/_collection.yaml"
            it.message shouldContain "definition"
        }

        billing("glossary:\n  - term: ' '\n    definition: Nothing.\n")
        FileSystemArticleSource(root).load().errors.single().message shouldBe
            "Collection file: glossary entry 1 needs a term and a definition"

        billing("articles:\n  refunds:\n    tags: [x]\n")
        FileSystemArticleSource(root).load().errors.single().message shouldContain "tags"
    }

    @Test
    fun `a collection file with only comments is like an empty one`() {
        billing("# Metadata for this collection, see articles/README.md\n")

        val load = FileSystemArticleSource(root).load()

        load.errors.shouldBeEmpty()
        load.collections.single().title shouldBe "Billing"
    }
}
