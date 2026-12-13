package cloud.larn.knowledge.infrastructure.search

import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.Chunk
import cloud.larn.knowledge.domain.ChunkSource
import cloud.larn.knowledge.domain.Chunker
import cloud.larn.knowledge.domain.RuleDoc
import cloud.larn.knowledge.domain.Slug
import cloud.larn.knowledge.infrastructure.parsing.ArticleParseResult
import cloud.larn.knowledge.infrastructure.parsing.ArticleParser
import cloud.larn.knowledge.infrastructure.parsing.MarkdownDocParser
import cloud.larn.knowledge.infrastructure.parsing.ParseResult
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.ints.shouldBeLessThanOrEqual
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import kotlin.test.Test

class ChunkerTest {
    private fun article(content: String, path: String = "billing-domain/payments/settlement.md"): Article =
        (ArticleParser().parse(path, content) as ArticleParseResult.Success).article

    private fun doc(body: String): RuleDoc = (
        MarkdownDocParser().parse(
            "languages/java/errors.md",
            "---\nid: java-errors\ntitle: Java errors\nkind: guideline\nowner: java-guild\nstatus: active\nsummary: Errors.\n---\n$body",
        ) as ParseResult.Success
        ).doc

    /** About [tokens] tokens of prose, in sentences, so it splits at word boundaries. */
    private fun prose(tokens: Int, word: String = "settlement"): String {
        val sentence = "The $word batch closes at the cut-off."
        return generateSequence { sentence }.take(tokens * 4 / (sentence.length + 1)).joinToString(" ")
    }

    private fun List<Chunk>.paths() = map { it.headingPath.joinToString(" > ") }

    @Test
    fun `merges tiny sections into their parent and keeps big ones with their heading path`() {
        val chunks = Chunker.chunk(
            article("# Settlement\n\nIntro.\n\n## Batches\n\nTiny.\n\n## Cut-off times\n\n${prose(300)}\n\n### Weekends\n\nTiny too.\n"),
        )

        chunks.paths() shouldContainExactly listOf("Settlement", "Settlement > Cut-off times")
        chunks[0].text shouldBe "# Settlement\n\nIntro.\n\n## Batches\n\nTiny."
        chunks[0].section shouldBe Slug("settlement")
        chunks[1].section shouldBe Slug("cut-off-times")
        chunks[1].text shouldContain "### Weekends\n\nTiny too."
        chunks.map { it.id } shouldContainExactly listOf("billing-domain/payments/settlement#0", "billing-domain/payments/settlement#1")
        chunks.all { it.source == ChunkSource.ARTICLE && it.collection == "billing-domain" && it.title == "Settlement" } shouldBe true
    }

    @Test
    fun `deep nesting keeps the full heading path, and H5 stays in its section`() {
        val chunks = Chunker.chunk(
            article(
                "# A\n\n${prose(250)}\n\n## B\n\n${prose(250)}\n\n### C\n\n${prose(250)}\n\n#### D\n\n${prose(250)}\n\n##### E\n\nDeep text.\n",
            ),
        )

        chunks.paths() shouldContainExactly listOf("A", "A > B", "A > B > C", "A > B > C > D")
        chunks.map { it.section?.value } shouldContainExactly listOf("a", "b", "c", "d")
        chunks.last().text shouldContain "##### E\n\nDeep text."
    }

    @Test
    fun `a tiny section that would overflow its parent stays on its own`() {
        // 1,498 tokens: room for nothing more.
        val full = "# A\n\n" + "settle ".repeat(855).trim()
        Chunker.tokens(full) shouldBe 1498

        Chunker.chunk(article("$full\n\n## B\n\nTiny.\n")).paths() shouldContainExactly listOf("A", "A > B")
        Chunker.chunk(article("# A\n\nShort.\n\n## B\n\nTiny.\n")).paths() shouldContainExactly listOf("A")
    }

    @Test
    fun `an oversized section is split at paragraph breaks, keeping code blocks whole`() {
        val code = "```kotlin\n" + (1..40).joinToString("\n") { "val x$it = settle()" } + "\n\n" + (1..40).joinToString("\n") { "val y$it = 2" } + "\n```"
        val chunks = Chunker.chunk(article("# A\n\n${prose(900)}\n\n$code\n\n${prose(900)}\n"))

        chunks shouldHaveSize 2
        chunks.forEach {
            Chunker.tokens(it.text) shouldBeLessThanOrEqual Chunker.MAX_TOKENS
            it.headingPath shouldBe listOf("A")
            it.section shouldBe Slug("a")
        }
        chunks.count { it.text.contains("```kotlin") && it.text.trimEnd().endsWith("```") } shouldBe 1
    }

    @Test
    fun `a single paragraph larger than the limit is split between words`() {
        val chunks = Chunker.chunk(article("# A\n\n${prose(4000)}\n"))

        chunks shouldHaveSize 3
        chunks.forEach { Chunker.tokens(it.text) shouldBeLessThanOrEqual Chunker.MAX_TOKENS }
        chunks.joinToString(" ").replace(Regex("\\s+"), " ") shouldContain "cut-off. The settlement"
    }

    @Test
    fun `text above the first heading and a file without headings map to the whole article`() {
        Chunker.chunk(article("Preamble ${prose(250)}\n\n## B\n\n${prose(250)}\n")).let { chunks ->
            chunks.map { it.section?.value } shouldContainExactly listOf(null, "b")
        }
        Chunker.chunk(article("Just notes.", "python/notes.md")).single().let {
            it.section shouldBe Slug("notes")
            it.headingPath shouldBe listOf("Just notes.")
        }
    }

    @Test
    fun `document chunks leave out rule blocks and map to the H2 that get_doc returns`() {
        val chunks = Chunker.chunk(
            doc(
                "# Java errors\n\nIntro.\n\n## Exceptions\n\n${prose(250, "exception")}\n\n" +
                    "### JAVA-ERR-001 Wrap checked exceptions\n```rule\nstatus: deprecated\nsuperseded-by: JAVA-ERR-002\n```\n${prose(250, "wrapping")}\n\n" +
                    "## Logging\n\n${prose(250, "logging")}\n",
            ),
        )

        chunks.paths() shouldContainExactly listOf(
            "Java errors",
            "Java errors > Exceptions",
            "Java errors > Exceptions > JAVA-ERR-001 Wrap checked exceptions",
            "Java errors > Logging",
        )
        chunks.map { it.section?.value } shouldContainExactly listOf(null, "exceptions", "exceptions", "logging")
        chunks[2].text shouldNotContain "status: deprecated"
        chunks.all { it.source == ChunkSource.RULE_DOCUMENT && it.collection == null && it.documentId == "java-errors" } shouldBe true
    }

    @Test
    fun `a tiny top-level section stays on its own rather than joining another section`() {
        val chunks = Chunker.chunk(article("## Overview\n\n${prose(300)}\n\n## Cut-off\n\nPayments after 14:00 UTC settle the next day.\n"))

        chunks.map { it.section?.value } shouldContainExactly listOf("overview", "cut-off")
        chunks.single { "14:00" in it.text }.section shouldBe Slug("cut-off")
    }

    @Test
    fun `document chunks follow the parser's sections, underlined headings and tilde rule blocks included`() {
        val chunks = Chunker.chunk(
            doc(
                "## Logging\n\n${prose(250, "logging")}\n\nDependencies\n------------\n\n${prose(250, "dependency")}\n\n" +
                    "### JAVA-ERR-001 Pin versions\n~~~rule\nstatus: deprecated\nsuperseded-by: JAVA-ERR-002\n~~~\n${prose(250, "pinning")}\n\n" +
                    "## Secrets\n\n${prose(250, "secret")}\n",
            ),
        )

        chunks.single { "logging batch" in it.text }.section shouldBe Slug("logging")
        chunks.filter { "dependency batch" in it.text || "pinning batch" in it.text }.map { it.section?.value }.distinct() shouldContainExactly
            listOf("dependencies")
        chunks.single { "secret batch" in it.text }.section shouldBe Slug("secrets")
        chunks.none { "status: deprecated" in it.text } shouldBe true
    }
}
