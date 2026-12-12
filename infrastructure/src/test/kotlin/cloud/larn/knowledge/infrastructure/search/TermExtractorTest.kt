package cloud.larn.knowledge.infrastructure.search

import cloud.larn.knowledge.application.BuildSearchIndex
import cloud.larn.knowledge.application.SearchEngine
import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleCollection
import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.Chunk
import cloud.larn.knowledge.domain.KnowledgeBase
import cloud.larn.knowledge.domain.Slug
import cloud.larn.knowledge.domain.TermDefinition
import cloud.larn.knowledge.domain.TermExtractor
import cloud.larn.knowledge.domain.TermKey
import cloud.larn.knowledge.domain.TermOrigin
import cloud.larn.knowledge.infrastructure.parsing.ArticleParseResult
import cloud.larn.knowledge.infrastructure.parsing.ArticleParser
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlin.test.Test

/** One fixture per extraction pattern, each checked with its source. */
class TermExtractorTest {
    private fun article(content: String): Article =
        (ArticleParser().parse("engineering-practices/glossary.md", content) as ArticleParseResult.Success).article

    private fun extract(content: String, origin: TermOrigin? = null): List<TermDefinition> =
        TermExtractor.extract(article(content)).filter { origin == null || it.origin == origin }

    @Test
    fun `glossary tables give term, definition, expansion and section`() {
        val terms = extract(
            "# Glossary\n\n## Reliability\n\n| Acronym | Expansion | Meaning |\n| --- | --- | --- |\n" +
                "| SLO | Service Level Objective | The target for an SLI. |\n| `RPO` | Recovery Point Objective | Accepted data loss. |\n\n" +
                "## Payments\n\n| Term | Definition |\n|---|---|\n| Payment service provider (PSP) | Charges cards for us, see [PSPs](psp.md). |\n",
            TermOrigin.GLOSSARY_TABLE,
        )

        terms.map { listOf(it.term, it.expansion, it.definition, it.section?.value) } shouldContainExactly listOf(
            listOf("SLO", "Service Level Objective", "The target for an SLI.", "reliability"),
            listOf("RPO", "Recovery Point Objective", "Accepted data loss.", "reliability"),
            listOf("Payment service provider", null, "Charges cards for us, see PSPs.", "payments"),
        )
        terms.last().aliases shouldBe listOf("PSP")
        terms.first().let {
            it.articleId?.value shouldBe "engineering-practices/glossary"
            it.sourcePath shouldBe "engineering-practices/glossary.md"
            it.collection shouldBe "engineering-practices"
        }
    }

    @Test
    fun `tables that are not glossaries are ignored`() {
        extract("# Config\n\n| Setting | Default |\n| --- | --- |\n| timeout | 30 s |\n").shouldBeEmpty()
    }

    @Test
    fun `bold lead terms, but not labels`() {
        val terms = extract(
            "# DORA\n\n- **Deployment frequency**: how often the team releases.\n**Lead time** - time from commit to production.\n" +
                "- **In the code**: comments explain why.\n- **Example**: see below.\n",
            TermOrigin.BOLD_LEAD,
        )

        terms.map { it.term to it.definition } shouldContainExactly listOf(
            "Deployment frequency" to "how often the team releases.",
            "Lead time" to "time from commit to production.",
        )
    }

    @Test
    fun `acronym expansions both ways, only when the initials spell the acronym`() {
        val terms = extract(
            "# Patterns\n\nA change data capture (CDC) tool reads the log. We report MTTR (Mean Time To Recovery) monthly.\n\n" +
                "Write \"payment service provider (PSP)\" in full.\n\n" +
                "Our big shiny tool (BST) is not an expansion of BOT (because of nothing).\n",
            TermOrigin.ACRONYM_EXPANSION,
        )

        terms.map { it.term to it.expansion } shouldContainExactly listOf(
            "CDC" to "change data capture",
            "MTTR" to "Mean Time To Recovery",
            "PSP" to "payment service provider",
            "BST" to "big shiny tool",
        )
        terms.first().definition shouldBe "A change data capture (CDC) tool reads the log."
    }

    @Test
    fun `headings that name a thing defined by the paragraph under them`() {
        val terms = extract(
            "# Settlement\n\n## Settlement day\n\nA settlement day runs from one cut-off to the next.\n\n" +
                "## Late usage\n\nAn event in a closed period is late usage.\n\n" +
                "## How to retry\n\nRetry twice.\n\n## Context\n\nDescribe the forces honestly.\n\n## Ports\n\n- Ports are listed.\n",
            TermOrigin.HEADING,
        )

        terms.map { it.term to it.section?.value } shouldContainExactly listOf("Settlement day" to "settlement-day", "Late usage" to "late-usage")
    }

    @Test
    fun `nothing is taken from code blocks or inline code`() {
        extract(
            "# Code\n\n```markdown\n| Term | Definition |\n| --- | --- |\n| Fake | Not real. |\n**Bold**: inside code.\n" +
                "Service Level Objective (SLO)\n```\n\nSee `Mean Time To Recovery (MTTR)` in code.\n",
        ).shouldBeEmpty()
    }

    @Test
    fun `term keys fold case, punctuation and plurals`() {
        listOf("SLOs", "slo", "S.L.O.").map(TermKey::of).distinct() shouldBe listOf("slo")
        TermKey.of("Idempotency keys") shouldBe TermKey.of("idempotency key")
        Slug("x").value shouldBe "x"
    }
}

class TermsInIndexTest {
    @Test
    fun `extracted terms feed the terms field of the chunk that holds them`() {
        val article = (
            ArticleParser().parse(
                "engineering-practices/glossary.md",
                "# Glossary\n\n## Reliability\n\n| Acronym | Expansion | Meaning |\n| --- | --- | --- |\n| SLO | Service Level Objective | The target. |\n",
            ) as ArticleParseResult.Success
            ).article
        var indexed = emptyList<Chunk>()
        val capture = SearchEngine { chunks ->
            indexed = chunks
            Bm25SearchEngine().build(chunks)
        }

        BuildSearchIndex(capture)(
            KnowledgeBase.EMPTY,
            ArticleLibrary(listOf(article), listOf(ArticleCollection("engineering-practices", "Engineering"))),
        )

        indexed.single().terms shouldContainExactly listOf("SLO", "Service Level Objective")
    }
}
