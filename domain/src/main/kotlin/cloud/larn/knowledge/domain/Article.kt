package cloud.larn.knowledge.domain

import java.time.LocalDate

/**
 * Id of an article: its collection folder plus its path without `.md`, each segment slugged like a heading
 * (`billing-domain/payments/Cut-off times.md` -> `billing-domain/payments/cut-off-times`).
 */
@JvmInline
value class ArticleId(val value: String) {
    init {
        val segments = value.split('/')
        require(segments.size >= 2 && segments.all { it.isNotEmpty() && Slug.of(it).value == it }) {
            "Invalid article id '$value': expected <collection>/<name> with slugged segments"
        }
    }

    /** The first segment: the collection the article belongs to. */
    val collection: String get() = value.substringBefore('/')

    /** The last segment: the slugged file name. */
    val name: String get() = value.substringAfterLast('/')

    override fun toString(): String = value

    companion object {
        /**
         * Derives the id from a path relative to the articles root, or returns null when the path has no collection
         * folder or a segment slugs to nothing.
         */
        fun fromPath(relativePath: String): ArticleId? {
            val segments = relativePath.split('/')
            val slugged = (segments.dropLast(1) + segments.last().removeSuffix(".md")).map { Slug.of(it).value }
            if (slugged.size < 2 || slugged.any(String::isEmpty)) return null
            return ArticleId(slugged.joinToString("/"))
        }
    }
}

/**
 * A free-form Markdown article: no front matter, so everything but [id] is derived from the text and may be missing.
 * Articles are reference material; they never produce rules.
 */
data class Article(
    val id: ArticleId,
    val title: String? = null,
    val summary: String? = null,
    /** Sections in document order: every H1 to H4, or one section for the whole file when it has none. */
    val sections: List<ArticleSection> = emptyList(),
    /** Path relative to the articles root, for error messages and provenance. */
    val sourcePath: String,
    /** The whole article as written. */
    val markdown: String = "",
    /** When the file last changed: its last commit date, else when it was bundled or modified. */
    val lastChanged: LocalDate? = null,
    /** Every link in the text outside code, as written, for link checking. */
    val links: List<ArticleLink> = emptyList(),
    /** Curated topics from the collection file, indexed with the article. */
    val topics: List<String> = emptyList(),
    /** Curated other names for the article's subject, indexed with the article. */
    val aliases: List<String> = emptyList(),
) {
    val collection: String get() = id.collection

    fun section(slug: Slug): ArticleSection? = sections.firstOrNull { it.slug == slug }
}

/**
 * A section of an article at any heading level: its heading and everything up to the next heading at the same or a
 * higher level, so subsections are included. [markdown] is the source text, heading included.
 */
data class ArticleSection(
    val slug: Slug,
    val heading: String,
    /** 1 to 4, or [WHOLE_FILE] for the single section of an article without headings. */
    val level: Int,
    /** The headings from the outermost enclosing section down to this one. */
    val path: List<String>,
    val markdown: String,
    /** 1-based line of the heading in the source file; 1 for a whole-file section. */
    val line: Int,
) {
    companion object {
        const val WHOLE_FILE = 0
    }
}

/** A link in an article: its destination as written (`../payments/Cut-off%20times.md#cut-off`) and its 1-based line. */
data class ArticleLink(val destination: String, val line: Int)

/**
 * A top-level folder of articles. [name] is the folder name slugged, as in article ids. Metadata comes from the
 * folder's optional `_collection.yaml`; without one, [title] is derived from the folder name.
 */
data class ArticleCollection(
    val name: String,
    val title: String,
    val owner: String? = null,
    val description: String? = null,
    /** Curated glossary entries from the collection file, served by `define_term`. */
    val glossary: List<TermDefinition> = emptyList(),
)

/** Every loaded article and the collections they belong to. Separate from the [KnowledgeBase]: articles never produce rules. */
data class ArticleLibrary(val articles: List<Article>, val collections: List<ArticleCollection>) {
    private val byId = articles.associateBy { it.id }
    private val byName = collections.associateBy { it.name }

    init {
        val missing = articles.map { it.collection }.toSet() - byName.keys
        require(missing.isEmpty()) { "Articles in unknown collections: ${missing.sorted().joinToString()}" }
    }

    fun article(id: ArticleId): Article? = byId[id]

    fun collection(name: String): ArticleCollection? = byName[name]

    /** The collection [article] belongs to. */
    fun collectionOf(article: Article): ArticleCollection = byName.getValue(article.collection)

    companion object {
        val EMPTY = ArticleLibrary(emptyList(), emptyList())
    }
}
