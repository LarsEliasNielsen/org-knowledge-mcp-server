package cloud.larn.knowledge.application

import cloud.larn.knowledge.domain.ArticleLibrary
import cloud.larn.knowledge.domain.TermDefinition
import cloud.larn.knowledge.domain.TermExtractor
import cloud.larn.knowledge.domain.TermKey
import cloud.larn.knowledge.domain.TermOrigin

/**
 * Every term definition the server knows, looked up by name. A lookup is tolerant of case, punctuation and plurals,
 * and matches an acronym both ways: `SLO` finds the entry for Service Level Objective, and the expansion finds `SLO`.
 */
class Glossary(definitions: List<TermDefinition>) {
    /** Curated entries first, then by how definitional the pattern is, then by article. */
    val definitions: List<TermDefinition> = definitions.sortedWith(compareBy({ ORDER.indexOf(it.origin) }, { it.articleId?.value ?: "" }))

    private val byKey: Map<String, List<TermDefinition>> =
        this.definitions.flatMap { definition -> definition.names.map { TermKey.of(it) to definition } }
            .filter { it.first.isNotEmpty() }
            .groupBy({ it.first }, { it.second })

    /** Every definition of [term], best first; empty when none is known. */
    fun define(term: String): List<TermDefinition> = byKey[TermKey.of(term)].orEmpty().distinct()

    companion object {
        /** The definitions written in the articles plus the curated glossary entries of their collections. */
        fun of(library: ArticleLibrary): Glossary =
            Glossary(library.articles.flatMap(TermExtractor::extract) + library.collections.flatMap { it.glossary })

        private val ORDER = listOf(TermOrigin.CURATED, TermOrigin.GLOSSARY_TABLE, TermOrigin.BOLD_LEAD, TermOrigin.ACRONYM_EXPANSION, TermOrigin.HEADING)
    }
}
