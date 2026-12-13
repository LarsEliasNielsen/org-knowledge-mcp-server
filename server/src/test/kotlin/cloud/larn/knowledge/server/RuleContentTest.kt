package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.ValidateRuleBase
import cloud.larn.knowledge.application.ValidationResult
import cloud.larn.knowledge.infrastructure.source.ClasspathRuleSource
import io.kotest.matchers.collections.shouldNotBeEmpty
import kotlin.test.Test
import kotlin.test.fail

/**
 * Gate for the repo's rules/ folder: validates the copy bundled into the server, exactly as it ships.
 * Fails the build with every error listed.
 */
class RuleContentTest {
    @Test
    fun `bundled rule base is valid`() {
        when (val result = ValidateRuleBase(ClasspathRuleSource())()) {
            is ValidationResult.Valid -> result.ruleBase.docs.shouldNotBeEmpty()
            is ValidationResult.Invalid -> fail(
                "rules/ has ${result.errors.size} error(s):\n" + result.errors.joinToString("\n") { "  $it" },
            )
        }
    }
}
