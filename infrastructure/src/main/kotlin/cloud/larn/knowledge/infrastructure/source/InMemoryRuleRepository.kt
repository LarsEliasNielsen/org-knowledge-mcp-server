package cloud.larn.knowledge.infrastructure.source

import cloud.larn.knowledge.application.RuleRepository
import cloud.larn.knowledge.domain.RuleBase
import java.util.concurrent.atomic.AtomicReference

/**
 * Holds the served rule base in an [AtomicReference]. The stateless MCP transport builds a server per
 * request, and each one reads the current value, so a later reload only needs [replace].
 */
class InMemoryRuleRepository(initial: RuleBase) : RuleRepository {
    private val ref = AtomicReference(initial)

    override fun current(): RuleBase = ref.get()

    fun replace(ruleBase: RuleBase) {
        ref.set(ruleBase)
    }
}
