package cloud.larn.knowledge.infrastructure.parsing

import cloud.larn.knowledge.application.KnowledgeError
import cloud.larn.knowledge.domain.ArticleLink
import cloud.larn.knowledge.domain.Slug
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.test.Test

/** One fixture per article warning. Warnings never stop an article from loading. */
class ArticleWarningsTest {
    private val parser = ArticleParser()

    private fun parse(content: String, path: String = "python/page.md") =
        parser.parse(path, content).shouldBeInstanceOf<ArticleParseResult.Success>()

    private fun warningsOf(content: String): List<KnowledgeError> = parse(content).warnings

    @Test
    fun `a clean article has no warnings`() {
        warningsOf("# Title\n\nIntro with a [link](other.md#usage) and ![a diagram](d.png).\n\n## Usage\n\nText.\n").shouldBeEmpty()
    }

    @Test
    fun `no heading warns that the title comes from the first line`() {
        warningsOf("Just some notes.\n\nMore notes.\n").single() shouldBe
            KnowledgeError("python/page.md", 1, "No heading: the title is taken from the first line; start the page with a '# Title'")
    }

    @Test
    fun `leftover HTML warns once with a count`() {
        val warning = warningsOf("# Title\n\n<div class=\"panel\">\n\nText\n\n</div>\n\nA <span>span</span>.\n").single()

        warning.line shouldBe 3
        warning.message shouldContain "Leftover HTML"
        warning.message shouldContain "first at line 3"
    }

    @Test
    fun `leftover Confluence macro syntax warns, but not inside code`() {
        warningsOf("# Title\n\n{info}Read this first.{info}\n").single().message shouldContain "Confluence macro"
        warningsOf("# Title\n\n```\n{code:java}\n```\n").shouldBeEmpty()
    }

    @Test
    fun `an image without alt text warns`() {
        warningsOf("# Title\n\n![](images/flow.png)\n").single() shouldBe
            KnowledgeError("python/page.md", 3, "Image without alt text: 'images/flow.png'")
    }

    @Test
    fun `a possible secret warns without echoing the value, but placeholders do not`() {
        val warnings = warningsOf(
            "# Title\n\nKey: AKIAI0SFODNN7REALKEY\n\n```\npassword = hunter2hunter2\n```\n\n" +
                "password: \${DB_PASSWORD}\nExample: AKIAIOSFODNN7EXAMPLE, sk_test_EXAMPLE_ONLY\n",
        )

        warnings.map { it.line to it.message } shouldContainExactly listOf(
            3 to "Possible secret (AWS access key): remove it, or use an obvious placeholder",
            6 to "Possible secret (password or token assignment): remove it, or use an obvious placeholder",
        )
        warnings.forEach { it.message shouldNotContain "hunter2" }
    }

    @Test
    fun `headings that slug alike get suffixes, stay reachable and warn`() {
        val result = parse("# Title\n\n## A - B\n\nFirst.\n\n## A B\n\nSecond.\n\n## A / B\n\nThird.\n")

        result.article.sections.map { it.slug.value } shouldContainExactly listOf("title", "a-b", "a-b-1", "a-b-2")
        result.article.section(Slug("a-b-1"))?.markdown shouldBe "## A B\n\nSecond."
        result.warnings.map { it.line to it.message } shouldContainExactly listOf(
            7 to "Heading 'A B' slugs like 'A - B' at line 3: it is addressed as 'a-b-1'",
            11 to "Heading 'A / B' slugs like 'A - B' at line 3: it is addressed as 'a-b-2'",
        )
    }

    @Test
    fun `a suffix skips a slug a real heading already uses`() {
        parse("# A\n\n## A 1\n\n## A\n").article.sections.map { it.slug.value } shouldContainExactly listOf("a", "a-1", "a-2")
    }

    @Test
    fun `links are collected with their lines, outside code only`() {
        parse("# Title\n\nSee [cut-off](../payments/Cut-off%20times.md#cut-off) and `[not](a.md)`.\n\n- [Usage](#usage)\n")
            .article.links shouldContainExactly listOf(
                ArticleLink("../payments/Cut-off%20times.md#cut-off", 3),
                ArticleLink("#usage", 5),
            )
    }
}
