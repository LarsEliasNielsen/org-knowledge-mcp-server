package cloud.larn.knowledge.infrastructure.search

import cloud.larn.knowledge.application.SearchEngine
import cloud.larn.knowledge.application.SearchHit
import cloud.larn.knowledge.application.SearchIndex
import cloud.larn.knowledge.application.SearchQuery
import cloud.larn.knowledge.domain.Chunk
import kotlin.math.ln

/**
 * Lexical search with BM25F: BM25 over several fields of a chunk, each with its own weight and length normalisation.
 * Hand-written, in memory, no dependency. Fields by weight: the document title, the chunk's heading path, its curated
 * terms and its text. A query term counts once however often it is repeated.
 */
class Bm25SearchEngine(
    private val k1: Double = 1.2,
    private val fields: List<FieldWeight> = DEFAULT_FIELDS,
) : SearchEngine {
    /** A field's weight and how strongly its length dampens term frequency (0 none, 1 full). */
    data class FieldWeight(val field: Field, val boost: Double, val lengthNormalisation: Double)

    enum class Field { TITLE, HEADINGS, TERMS, BODY }

    override fun build(chunks: List<Chunk>): SearchIndex = Index(chunks)

    private inner class Index(private val chunks: List<Chunk>) : SearchIndex {
        private val docs = chunks.map { chunk ->
            val analysed = Field.entries.associateWith { Analyzer.analyze(textOf(chunk, it)) }
            Doc(
                frequencies = analysed.mapValues { (_, tokens) -> tokens.groupingBy { it.term }.eachCount() },
                lengths = analysed.mapValues { (_, tokens) -> tokens.size },
                surfaces = analysed.values.flatten().groupBy({ it.term }, { it.surface }).mapValues { it.value.toSet() },
            )
        }
        /** Average length per field over the chunks where it is not empty, so a rarely used field is not skewed. */
        private val averageLengths = Field.entries.associateWith { field ->
            docs.map { it.lengths.getValue(field) }.filter { it > 0 }.average().takeIf { it > 0 } ?: 1.0
        }
        private val documentFrequency: Map<String, Int> = docs.flatMap { it.surfaces.keys }.groupingBy { it }.eachCount()

        override val size: Int get() = chunks.size

        override fun search(query: SearchQuery): List<SearchHit> {
            val terms = Analyzer.analyze(query.text).map { it.term }.distinct()
            if (terms.isEmpty()) return emptyList()

            return chunks.indices
                .filter { query.collection == null || chunks[it].collection == query.collection }
                .mapNotNull { index -> score(docs[index], terms)?.let { index to it } }
                .sortedWith(compareByDescending<Pair<Int, Double>> { it.second }.thenBy { it.first })
                .take(query.limit)
                .map { (index, score) ->
                    SearchHit(chunks[index], score, terms.flatMap { docs[index].surfaces[it].orEmpty() }.toSet())
                }
        }

        /** The BM25F score, or null when no query term occurs in the chunk. */
        private fun score(doc: Doc, terms: List<String>): Double? {
            var score = 0.0
            var matched = false
            terms.forEach { term ->
                val df = documentFrequency[term] ?: return@forEach
                val weighted = fields.sumOf { (field, boost, b) ->
                    val tf = doc.frequencies.getValue(field)[term] ?: 0
                    if (tf == 0) 0.0 else boost * tf / (1 - b + b * doc.lengths.getValue(field) / averageLengths.getValue(field))
                }
                if (weighted > 0.0) {
                    matched = true
                    score += idf(df) * weighted / (k1 + weighted)
                }
            }
            return score.takeIf { matched }
        }

        private fun idf(df: Int) = ln(1 + (chunks.size - df + 0.5) / (df + 0.5))
    }

    /** One chunk analysed: per field, term frequencies and length; plus the words each term came from. */
    private class Doc(
        val frequencies: Map<Field, Map<String, Int>>,
        val lengths: Map<Field, Int>,
        val surfaces: Map<String, Set<String>>,
    )

    private fun textOf(chunk: Chunk, field: Field): String = when (field) {
        Field.TITLE -> chunk.title
        // The title leads every heading path; it is counted in its own field.
        Field.HEADINGS -> chunk.headingPath.drop(1).joinToString(" ")
        Field.TERMS -> chunk.terms.joinToString(" ")
        Field.BODY -> chunk.text
    }

    companion object {
        /** Title over headings over terms over body. */
        val DEFAULT_FIELDS = listOf(
            FieldWeight(Field.TITLE, boost = 3.0, lengthNormalisation = 0.5),
            FieldWeight(Field.HEADINGS, boost = 2.5, lengthNormalisation = 0.5),
            FieldWeight(Field.TERMS, boost = 2.0, lengthNormalisation = 0.0),
            FieldWeight(Field.BODY, boost = 1.0, lengthNormalisation = 0.75),
        )
    }
}

/** Splits text into lowercased terms, drops English stop words and folds plurals onto the singular. */
internal object Analyzer {
    data class Token(val term: String, val surface: String)

    private val WORD = Regex("[\\p{L}\\p{N}]+")

    private val STOP_WORDS = setOf(
        "a", "an", "and", "are", "as", "at", "be", "but", "by", "can", "do", "does", "for", "from", "has", "have", "how",
        "i", "if", "in", "into", "is", "it", "its", "me", "my", "of", "on", "or", "our", "should", "so", "that", "the",
        "their", "then", "there", "these", "this", "to", "us", "was", "we", "what", "when", "where", "which", "who",
        "why", "will", "with", "you", "your",
    )

    fun analyze(text: String): List<Token> = WORD.findAll(text.lowercase())
        .map { it.value }
        .filterNot { it in STOP_WORDS }
        .map { Token(stem(it), it) }
        .toList()

    /** A light plural stemmer: `policies` -> `policy`, `batches` -> `batch`, `classes` -> `class`, `tokens` -> `token`. */
    fun stem(word: String): String = when {
        word.length > 4 && word.endsWith("ies") -> word.dropLast(3) + "y"
        word.length > 4 && PLURAL_ES.any(word::endsWith) -> word.dropLast(2)
        word.length > 3 && word.endsWith("s") && SINGULAR_S.none(word::endsWith) -> word.dropLast(1)
        else -> word
    }

    private val PLURAL_ES = listOf("sses", "ches", "shes", "xes")
    private val SINGULAR_S = listOf("ss", "us", "is")
}
