package cloud.larn.knowledge.domain

import io.kotest.matchers.shouldBe
import kotlin.test.Test

class SlugTest {
    private fun slug(heading: String) = Slug.of(heading).value

    @Test
    fun `lowercases and hyphenates words`() {
        slug("Logging and context") shouldBe "logging-and-context"
    }

    @Test
    fun `drops punctuation`() {
        slug("What's new?") shouldBe "whats-new"
        slug("Step 1: setup (local)") shouldBe "step-1-setup-local"
        slug("API v2.0") shouldBe "api-v20"
    }

    @Test
    fun `keeps hyphens, underscores and digits`() {
        slug("snake_case and kebab-case 42") shouldBe "snake_case-and-kebab-case-42"
    }

    @Test
    fun `keeps unicode letters`() {
        slug("Ærø og Café") shouldBe "ærø-og-café"
    }

    @Test
    fun `collapses runs of hyphens left by dropped punctuation`() {
        slug("Ærø & Café") shouldBe "ærø-café"
        slug("Extensibility & Design Patterns") shouldBe "extensibility-design-patterns"
        slug("Error Modelling - Exceptions vs Result") shouldBe "error-modelling-exceptions-vs-result"
        slug("Builder / DSL Pattern - Test Data") shouldBe "builder-dsl-pattern-test-data"
    }

    @Test
    fun `trims hyphens at the ends`() {
        slug("- Draft -") shouldBe "draft"
        slug("C# & .NET") shouldBe "c-net"
    }

    @Test
    fun `trims surrounding whitespace`() {
        slug("  Errors  ") shouldBe "errors"
    }
}
