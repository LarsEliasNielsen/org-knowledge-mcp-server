package cloud.larn.knowledge.domain

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class ArticleIdTest {
    private fun idOf(path: String) = ArticleId.fromPath(path)?.value

    @Test
    fun `slugs every segment of the path and drops the extension`() {
        idOf("billing-domain/payments/Cut-off times.md") shouldBe "billing-domain/payments/cut-off-times"
        idOf("kotlin-guidelines/Extensibility & Design Patterns.md") shouldBe "kotlin-guidelines/extensibility-design-patterns"
        idOf("Payments Confluence/Settlement/Settlement Batches.md") shouldBe "payments-confluence/settlement/settlement-batches"
    }

    @Test
    fun `exposes the collection and the file name`() {
        val id = ArticleId("billing-domain/payments/cut-off-times")

        id.collection shouldBe "billing-domain"
        id.name shouldBe "cut-off-times"
    }

    @Test
    fun `needs a collection folder`() {
        idOf("Cut-off times.md").shouldBeNull()
    }

    @Test
    fun `rejects segments that slug to nothing`() {
        idOf("billing-domain/&&.md").shouldBeNull()
        idOf("&/notes.md").shouldBeNull()
    }

    @Test
    fun `rejects ids that are not slugged`() {
        shouldThrow<IllegalArgumentException> { ArticleId("billing-domain/Cut-off times") }
        shouldThrow<IllegalArgumentException> { ArticleId("cut-off-times") }
        shouldThrow<IllegalArgumentException> { ArticleId("billing-domain//cut-off-times") }
    }
}
