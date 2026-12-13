package cloud.larn.knowledge.application

import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleCollection
import cloud.larn.knowledge.domain.ArticleId
import cloud.larn.knowledge.domain.ArticleLink
import cloud.larn.knowledge.domain.ArticleSection
import cloud.larn.knowledge.domain.Slug
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlin.test.Test

class ValidateArticlesTest {
    private fun article(path: String, vararg slugs: String, links: List<String> = emptyList()) = Article(
        id = checkNotNull(ArticleId.fromPath(path)),
        sourcePath = path,
        sections = slugs.mapIndexed { index, slug -> ArticleSection(Slug(slug), slug, 2, listOf(slug), "", index + 1) },
        links = links.map { ArticleLink(it, 10) },
    )

    private val collections = listOf(ArticleCollection("kotlin-guidelines", "Kotlin"), ArticleCollection("python", "Python"))

    private fun validate(vararg articles: Article, errors: List<ContentError> = emptyList(), warnings: List<ContentError> = emptyList()) =
        ValidateArticles { ArticleLoad(articles.toList(), collections, errors, warnings) }()

    private val sealedClasses = article("kotlin-guidelines/Sealed classes.md", "sealed-classes-result-types", "usage")

    private fun linkWarnings(vararg links: String): List<String> =
        validate(sealedClasses, article("python/page.md", "intro", links = links.toList()))
            .shouldBeInstanceOf<ArticleValidationResult.Valid>().warnings.map { it.message }

    @Test
    fun `valid articles load with no warnings`() {
        val result = validate(sealedClasses).shouldBeInstanceOf<ArticleValidationResult.Valid>()

        result.library.articles shouldContainExactly listOf(sealedClasses)
        result.warnings.shouldBeEmpty()
    }

    @Test
    fun `two paths that slug to the same id are a hard error naming both files`() {
        val result = validate(article("python/Page one.md"), article("python/page-one.md"))

        result.shouldBeInstanceOf<ArticleValidationResult.Invalid>().errors shouldContainExactly listOf(
            ContentError("python/Page one.md", null, "Duplicate article id 'python/page-one' (also from python/page-one.md): rename one of the files"),
            ContentError("python/page-one.md", null, "Duplicate article id 'python/page-one' (also from python/Page one.md): rename one of the files"),
        )
    }

    @Test
    fun `source errors are hard errors and warnings never are`() {
        val error = ContentError("python/bad.md", null, "File is empty")
        val warning = ContentError("python/page.md", 1, "Image without alt text: ''")

        validate(sealedClasses, warnings = listOf(warning)).shouldBeInstanceOf<ArticleValidationResult.Valid>().warnings shouldContainExactly listOf(warning)
        validate(sealedClasses, errors = listOf(error), warnings = listOf(warning)).shouldBeInstanceOf<ArticleValidationResult.Invalid>()
            .errors shouldContainExactly listOf(error)
    }

    @Test
    fun `a GitHub-style anchor to an existing heading gives no warning`() {
        linkWarnings(
            "../kotlin-guidelines/Sealed%20classes.md#sealed-classes--result-types",
            "../kotlin-guidelines/Sealed classes.md#Usage",
            "../kotlin-guidelines/./Sealed%20classes.md",
            "#intro",
        ).shouldBeEmpty()
    }

    @Test
    fun `a link to a missing heading, a missing file or outside the folder warns`() {
        linkWarnings(
            "../kotlin-guidelines/Sealed%20classes.md#pattern-matching",
            "missing.md",
            "../../outside.md",
            "#nowhere",
        ) shouldContainExactlyInAnyOrder listOf(
            "Broken link '../kotlin-guidelines/Sealed%20classes.md#pattern-matching': kotlin-guidelines/Sealed classes.md has no heading '#pattern-matching'",
            "Broken link 'missing.md': no article at python/missing.md",
            "Broken link '../../outside.md': it leaves the articles folder",
            "Broken link '#nowhere': python/page.md has no heading '#nowhere'",
        )
    }

    @Test
    fun `external, absolute and non-article links are not checked`() {
        linkWarnings("https://example.com/a.md", "mailto:team@example.com", "/docs/a.md", "images/flow.png", "notes.txt").shouldBeEmpty()
    }

    @Test
    fun `a link with a bare percent sign is a warning, not a crash`() {
        linkWarnings("50%-off.md", "#100%") shouldContainExactlyInAnyOrder listOf(
            "Broken link '50%-off.md': no article at python/50%-off.md",
            "Broken link '#100%': python/page.md has no heading '#100%'",
        )
    }
}
