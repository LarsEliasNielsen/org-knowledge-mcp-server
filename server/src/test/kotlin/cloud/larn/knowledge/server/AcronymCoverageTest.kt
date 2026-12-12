package cloud.larn.knowledge.server

import cloud.larn.knowledge.server.McpTestSupport.bundledArticles
import cloud.larn.knowledge.server.McpTestSupport.bundledGlossary
import io.kotest.matchers.collections.shouldBeEmpty
import kotlin.test.Test

/**
 * Every acronym used in the pilot's prose resolves through define_term. An acronym is a word of 2 to 6 capitals or
 * digits outside code, a plural `s` aside; [NOT_ACRONYMS] lists capitalised words that are codes or names instead.
 */
class AcronymCoverageTest {
    @Test
    fun `every acronym in the articles resolves through define_term`() {
        val unresolved = acronymsInArticles().filter { bundledGlossary.define(it).isEmpty() } - PENDING
        val nowResolved = PENDING.filter { bundledGlossary.define(it).isNotEmpty() }

        System.err.println("Acronyms without a definition: ${unresolved.sorted().joinToString().ifEmpty { "none" }}")
        unresolved.shouldBeEmpty()
        nowResolved.shouldBeEmpty()
    }

    private fun acronymsInArticles(): Set<String> = bundledArticles.current().articles.flatMap { article ->
        var fence: String? = null
        article.markdown.lines().flatMap { line ->
            val marker = FENCE.find(line)?.groupValues?.get(1)
            val open = fence
            when {
                open != null -> {
                    if (marker != null && marker[0] == open[0] && marker.length >= open.length) fence = null
                    emptyList()
                }
                marker != null -> {
                    fence = marker
                    emptyList()
                }
                else -> ACRONYM.findAll(line.replace(INLINE_CODE, "").replace(LINK_TARGET, "]")).map { it.groupValues[1] }.toList()
            }
        }
    }.filter { it.count(Char::isLetter) >= 2 && it !in NOT_ACRONYMS }.toSet()

    private companion object {
        val FENCE = Regex("^ {0,3}(`{3,}|~{3,})")
        val INLINE_CODE = Regex("`[^`]*`")
        val LINK_TARGET = Regex("]\\([^)]*\\)")
        val ACRONYM = Regex("(?<![\\w-])([A-Z][A-Z0-9]{1,5})s?(?![\\w-])")

        /** Capitalised words that are not acronyms: currency codes (ISO 4217) and file names. */
        val NOT_ACRONYMS = setOf("EUR", "DKK", "USD", "JPY", "BHD", "KWD", "README")

        /** Acronyms not yet defined anywhere. Curated glossary entries in `_collection.yaml` are to empty this list. */
        val PENDING = setOf(
            "ASCII", "AWS", "BOM", "DORA", "DSL", "DSS", "DTO", "E2E", "EU", "GB", "HTTP", "ID", "IO", "IP", "ISO", "JDK", "JEP",
            "JSON", "JVM", "MVC", "PCI", "PDF", "PEP", "RFC", "SDK", "SLF4J", "SQL", "TLS", "UI", "URL", "UTC", "UUID",
        )
    }
}
