package cloud.larn.knowledge.infrastructure.parsing

import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleId
import cloud.larn.knowledge.domain.ArticleSection
import cloud.larn.knowledge.domain.Slug
import cloud.larn.knowledge.infrastructure.source.ArticleFiles
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.collections.shouldNotBeEmpty
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import java.nio.file.Path
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.isDirectory
import kotlin.io.path.readText
import kotlin.io.path.relativeTo
import kotlin.io.path.walk
import kotlin.test.Test

class ArticleParserTest {
    private val parser = ArticleParser()

    private fun article(content: String, path: String = "notes/Some page.md"): Article =
        parser.parse(path, content).shouldBeInstanceOf<ArticleParseResult.Success>().article

    // --- Id and path ---

    @Test
    fun `derives the id from the collection and the slugged path`() {
        val article = article("# Cut-off times", path = "billing-domain\\payments\\Cut-off times.md")

        article.id shouldBe ArticleId("billing-domain/payments/cut-off-times")
        article.collection shouldBe "billing-domain"
        article.sourcePath shouldBe "billing-domain/payments/Cut-off times.md"
    }

    @Test
    fun `rejects a file outside a collection folder`() {
        val failure = parser.parse("Loose page.md", "# Loose").shouldBeInstanceOf<ArticleParseResult.Failure>()

        failure.error.path shouldBe "Loose page.md"
        failure.error.message shouldContain "collection folder"
    }

    @Test
    fun `rejects a file without the md extension`() {
        parser.parse("notes/page.txt", "# Page").shouldBeInstanceOf<ArticleParseResult.Failure>()
    }

    // --- Title ---

    @Test
    fun `takes the title from the first H1`() {
        article("## Intro\n\n# Real title\n\n## Next").title shouldBe "Real title"
    }

    @Test
    fun `takes the title from the first heading at any level when there is no H1`() {
        article("Some text\n\n### Deep heading\n\n## Later heading").title shouldBe "Deep heading"
    }

    @Test
    fun `strips Markdown from a heading title`() {
        article("# The `Money` type and **rounding**").title shouldBe "The Money type and rounding"
    }

    @Test
    fun `takes the title from the first line with text when there is no heading`() {
        article("\n\nCut-off times for the **PSP**, as agreed.\n\nThe daily cut-off is 15:00 UTC.").title shouldBe
            "Cut-off times for the PSP, as agreed."
    }

    @Test
    fun `cuts a long first-line title at a word boundary`() {
        val title = article("word ".repeat(40)).title.shouldNotBeNull()

        title.length shouldBeLessThanOrEqual 100
        title shouldEndWith "word…"
    }

    @Test
    fun `falls back to the file name for an empty file`() {
        article("", path = "notes/Cut-off times.md").title shouldBe "Cut-off times"
        article("  \n\n", path = "notes/settlement-batches.md").title shouldBe "Settlement batches"
    }

    // --- Summary ---

    @Test
    fun `takes the summary from the first paragraph after the title`() {
        val article = article("Preamble before the title.\n\n# Title\n\n> A quote.\n\nThe *first* paragraph\nspans two lines.\n\nSecond.")

        article.summary shouldBe "The first paragraph spans two lines."
    }

    @Test
    fun `skips the title line when the title came from the first line`() {
        article("Cut-off times for the PSP.\n\nThe daily cut-off is 15:00 UTC.").summary shouldBe "The daily cut-off is 15:00 UTC."
    }

    @Test
    fun `cuts a long summary at a word boundary`() {
        val summary = article("# Title\n\n" + "sentence ".repeat(60)).summary.shouldNotBeNull()

        summary.length shouldBeLessThanOrEqual 300
        summary shouldEndWith "sentence…"
    }

    @Test
    fun `lists the headings when there is no prose`() {
        article("# Title\n\n- a list item\n\n## Setup\n\n```\ncode\n```\n\n## Usage").summary shouldBe "Setup, Usage"
    }

    @Test
    fun `has no summary without prose or headings`() {
        article("# Title\n\n- only a list").summary.shouldBeNull()
    }

    // --- Outline and sections ---

    private val nested = """
        |# Settlement
        |
        |Intro.
        |
        |## Settlement batches
        |
        |Batches text.
        |
        |### Cut-off times
        |
        |Cut-off text.
        |
        |##### Too deep for the outline
        |
        |Still part of cut-off times.
        |
        |```markdown
        |## Not a heading
        |```
        |
        |## Payouts
        |
        |Payouts text.
    """.trimMargin()

    @Test
    fun `outlines every heading from H1 to H4 with slug, level and path`() {
        val sections = article(nested).sections

        sections.map { it.slug } shouldContainExactly
            listOf("settlement", "settlement-batches", "cut-off-times", "payouts").map(::Slug)
        sections.map { it.level } shouldContainExactly listOf(1, 2, 3, 2)
        sections.map { it.line } shouldContainExactly listOf(1, 5, 9, 21)
        sections[2].path shouldContainExactly listOf("Settlement", "Settlement batches", "Cut-off times")
        sections[3].path shouldContainExactly listOf("Settlement", "Payouts")
    }

    @Test
    fun `slices each section verbatim up to the next heading at the same or a higher level`() {
        val article = article(nested)

        val batches = article.section(Slug("settlement-batches")).shouldNotBeNull().markdown
        batches shouldContain "## Settlement batches"
        batches shouldContain "##### Too deep for the outline"
        batches shouldContain "```markdown\n## Not a heading\n```"
        batches shouldNotContain "Payouts"

        article.section(Slug("payouts")).shouldNotBeNull().markdown shouldBe "## Payouts\n\nPayouts text."
        article.section(Slug("settlement")).shouldNotBeNull().markdown shouldEndWith "Payouts text."
    }

    @Test
    fun `treats a file without headings as one section named after the file`() {
        val article = article("Cut-off times for the PSP.\n\nThe daily cut-off is 15:00 UTC.\n", path = "billing/payments/Cut-off times.md")

        val section = article.sections.shouldHaveSize(1).single()
        section.slug shouldBe Slug("cut-off-times")
        section.heading shouldBe "Cut-off times for the PSP."
        section.level shouldBe ArticleSection.WHOLE_FILE
        section.line shouldBe 1
        section.markdown shouldBe "Cut-off times for the PSP.\n\nThe daily cut-off is 15:00 UTC."
    }

    @Test
    fun `keeps the file-name slug when the first line changes`() {
        article("Reworded opening line.", path = "billing/payments/Cut-off times.md").sections.single().slug shouldBe
            Slug("cut-off-times")
    }

    // --- Lenient input ---

    @Test
    fun `parses a file that starts with YAML-looking lines`() {
        val article = article("---\nid: stray\ntitle: Not front matter\n---\n\n# Real title\n\nBody.")

        article.title shouldBe "Real title"
        article.summary shouldBe "Body."
    }

    @Test
    fun `normalizes a byte order mark and Windows line endings`() {
        val article = article("﻿# Title\r\n\r\nBody text.\r\n")

        article.title shouldBe "Title"
        article.summary shouldBe "Body text."
        article.markdown shouldNotContain "\r"
    }

    // --- Pilot collection ---

    private val articlesRoot: Path =
        generateSequence(Path.of("").toAbsolutePath()) { it.parent }.map { it.resolve("articles") }.first { it.isDirectory() }

    private fun pilot(): Map<String, ArticleParseResult> =
        articlesRoot.walk()
            .map { it to it.relativeTo(articlesRoot).invariantSeparatorsPathString }
            .filter { (_, path) -> ArticleFiles.isArticle(path) }
            .associate { (file, path) -> path to parser.parse(path, file.readText()) }

    @Test
    fun `parses every pilot article with a title and at least one section`() {
        val failures = pilot().filterValues { it !is ArticleParseResult.Success }
        failures.keys.shouldBeEmpty()

        pilot().values.map { (it as ArticleParseResult.Success).article }.forEach {
            it.title.shouldNotBeNull()
            it.sections.shouldNotBeEmpty()
        }
    }

    @Test
    fun `derives the pilot's fallback cases`() {
        val articles = pilot().values.map { (it as ArticleParseResult.Success).article }.associateBy { it.id.value }

        val cutOff = articles.getValue("billing-domain/payments/cut-off-times")
        cutOff.title shouldBe "Cut-off times for the PSP, as agreed in the merchant contract."
        cutOff.sections.single().slug shouldBe Slug("cut-off-times")

        articles.getValue("kotlin-guidelines/domain-driven-design").title shouldBe "Domain-Driven Design (DDD)"
        articles.getValue("kotlin-guidelines/extensibility-design-patterns").title shouldBe "Extensibility & Design Patterns"
    }
}
