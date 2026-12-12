package cloud.larn.knowledge.application

import cloud.larn.knowledge.domain.RuleBase
import cloud.larn.knowledge.domain.RuleDoc
import cloud.larn.knowledge.domain.Layer
import cloud.larn.knowledge.domain.RuleId

sealed interface ValidationResult {
    data class Valid(val ruleBase: RuleBase) : ValidationResult

    /** Every problem found, sorted by path and line. */
    data class Invalid(val errors: List<ContentError>) : ValidationResult
}

/**
 * Loads the rule base and checks it as a whole: parse errors from the source, plus duplicate ids,
 * duplicate section slugs, unresolvable `related`, `superseded-by` and `overrides`, and overrides that do not
 * target a lower layer. Used both by the server at startup and by the build's content test.
 */
class ValidateRuleBase(private val source: RuleSource) {
    operator fun invoke(): ValidationResult {
        val loaded = source.load()
        val errors = loaded.errors + crossDocumentErrors(loaded.docs)
        return if (errors.isEmpty()) {
            ValidationResult.Valid(RuleBase(loaded.docs))
        } else {
            ValidationResult.Invalid(errors.sortedWith(compareBy({ it.path }, { it.line ?: 0 }, { it.message })))
        }
    }

    private fun crossDocumentErrors(docs: List<RuleDoc>): List<ContentError> {
        val docsById = docs.groupBy { it.id }
        val rules = docs.flatMap { doc -> doc.rules.map { doc to it } }
        val rulesById = rules.groupBy { (_, rule) -> rule.id }
        val errors = mutableListOf<ContentError>()

        docsById.filterValues { it.size > 1 }.forEach { (id, duplicates) ->
            duplicates.forEach { doc ->
                val others = duplicates.filter { it !== doc }.joinToString { it.sourcePath }
                errors += ContentError(doc.sourcePath, null, "Duplicate doc id '$id' (also in $others)")
            }
        }

        rulesById.filterValues { it.size > 1 }.forEach { (id, duplicates) ->
            duplicates.forEach { (doc, rule) ->
                val others = duplicates.filter { it.second !== rule }.joinToString { (d, r) -> location(d.sourcePath, r.line) }
                errors += ContentError(doc.sourcePath, rule.line, "Duplicate rule id $id (also at $others)")
            }
        }

        docs.forEach { doc ->
            doc.sections.groupBy { it.slug }.filterValues { it.size > 1 }.forEach { (slug, sections) ->
                sections.drop(1).forEach { section ->
                    errors += ContentError(
                        doc.sourcePath,
                        section.line,
                        "Duplicate section slug '$slug': heading '${section.heading}' clashes with " +
                            "'${sections.first().heading}'${sections.first().line?.let { " at line $it" } ?: ""}",
                    )
                }
            }

            doc.related.filterNot(docsById::containsKey).forEach {
                errors += ContentError(doc.sourcePath, null, "Related doc '$it' does not exist")
            }
        }

        fun ruleRef(id: RuleId) = rulesById[id]?.singleOrNull()

        rules.forEach { (doc, rule) ->
            rule.supersededBy?.takeIf { it !in rulesById }?.let {
                errors += ContentError(doc.sourcePath, rule.line, "Rule ${rule.id} is superseded by unknown rule $it")
            }
            rule.overrides.forEach { target ->
                val targetRef = ruleRef(target)
                when {
                    target !in rulesById ->
                        errors += ContentError(doc.sourcePath, rule.line, "Rule ${rule.id} overrides unknown rule $target")
                    targetRef != null && targetRef.first.layer >= doc.layer ->
                        errors += ContentError(
                            doc.sourcePath,
                            rule.line,
                            "Rule ${rule.id} (${doc.layer.label}) overrides $target (${targetRef.first.layer.label}): " +
                                "overrides must target a lower layer",
                        )
                }
            }
        }
        return errors
    }

    private fun location(path: String, line: Int?) = if (line == null) path else "$path:$line"

    private val Layer.label get() = "${name.lowercase()} layer"
}
