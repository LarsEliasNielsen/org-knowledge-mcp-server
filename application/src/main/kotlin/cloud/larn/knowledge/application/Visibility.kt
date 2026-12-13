package cloud.larn.knowledge.application

import cloud.larn.knowledge.domain.DocStatus
import cloud.larn.knowledge.domain.RuleDoc

/** Which documents the tools may show. Drafts stay hidden unless [includeDrafts] is set (local preview). */
data class Visibility(val includeDrafts: Boolean = false) {
    fun isVisible(doc: RuleDoc): Boolean = doc.status != DocStatus.DRAFT || includeDrafts
}
