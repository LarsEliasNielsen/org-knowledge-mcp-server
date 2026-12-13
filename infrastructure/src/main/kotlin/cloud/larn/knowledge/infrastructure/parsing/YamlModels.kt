package cloud.larn.knowledge.infrastructure.parsing

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Front matter as written. Enum-like fields stay strings so errors can name the allowed values. */
@Serializable
internal data class FrontMatterYaml(
    val id: String,
    val title: String,
    val kind: String,
    val scope: ScopeYaml? = null,
    val owner: String,
    val status: String,
    val summary: String,
    val related: List<String> = emptyList(),
    @SerialName("last-reviewed") val lastReviewed: String? = null,
)

/** `null` means the dimension is omitted and inherits the folder scope. */
@Serializable
internal data class ScopeYaml(
    val languages: List<String>? = null,
    val teams: List<String>? = null,
    val frameworks: List<String>? = null,
)

/** The fenced ```rule block directly under a rule heading. */
@Serializable
internal data class RuleBlockYaml(
    val status: String? = null,
    @SerialName("superseded-by") val supersededBy: String? = null,
    val overrides: List<String> = emptyList(),
)

/** A collection's optional `_collection.yaml`. Every key is optional. */
@Serializable
internal data class CollectionYaml(
    val title: String? = null,
    val owner: String? = null,
    val description: String? = null,
    /** Curated metadata per article, keyed by the article's id within the collection (`payments/cut-off-times`). */
    val articles: Map<String, ArticleCatalogueYaml> = emptyMap(),
    val glossary: List<GlossaryEntryYaml> = emptyList(),
)

/** Topics and aliases indexed with one article, so a search using them finds it. */
@Serializable
internal data class ArticleCatalogueYaml(
    val topics: List<String> = emptyList(),
    val aliases: List<String> = emptyList(),
)

/** A curated definition. [article] (an id within the collection) and [section] point to where it is explained. */
@Serializable
internal data class GlossaryEntryYaml(
    val term: String,
    val definition: String,
    val expansion: String? = null,
    val aliases: List<String> = emptyList(),
    val article: String? = null,
    val section: String? = null,
)
