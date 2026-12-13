package cloud.larn.knowledge.infrastructure.source

import cloud.larn.knowledge.application.ArticleLoad
import cloud.larn.knowledge.application.ArticleSource
import cloud.larn.knowledge.application.ContentError
import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleCollection
import cloud.larn.knowledge.domain.ArticleId
import cloud.larn.knowledge.domain.Slug
import cloud.larn.knowledge.domain.TermDefinition
import cloud.larn.knowledge.domain.TermOrigin
import cloud.larn.knowledge.infrastructure.parsing.ArticleParseResult
import cloud.larn.knowledge.infrastructure.parsing.ArticleParser
import cloud.larn.knowledge.infrastructure.parsing.ArticleSafeguards
import cloud.larn.knowledge.infrastructure.parsing.CollectionYaml
import cloud.larn.knowledge.infrastructure.parsing.RulePath
import cloud.larn.knowledge.infrastructure.parsing.titleFromName
import com.charleskorn.kaml.EmptyYamlDocumentException
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.YamlException
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.readBytes
import kotlin.streams.asSequence
import kotlin.text.Charsets.UTF_8

/** A file under the articles root: its relative path, when it last changed, and how to read its bytes. */
internal class ArticleFile(val path: String, val lastChanged: LocalDate?, val read: () -> ByteArray)

/**
 * Which files under the articles root are loaded, and how. Every collection is a top-level folder; files directly in
 * the root (such as the authors' README), hidden files and anything that is not Markdown or a collection file are
 * skipped, so images and attachments are never served.
 *
 * A file that is not valid UTF-8, is empty or is larger than [MAX_BYTES] is an error, as is a malformed collection file.
 * Every file passes [ArticleSafeguards] before it is parsed.
 */
object ArticleFiles {
    const val COLLECTION_FILE = "_collection.yaml"
    const val MAX_BYTES = 1024 * 1024

    private val yaml = Yaml(configuration = YamlConfiguration(strictMode = true))

    fun isArticle(relativePath: String): Boolean {
        val segments = segments(relativePath)
        return segments.size >= 2 && segments.none { it.startsWith(".") } && segments.last().endsWith(".md")
    }

    fun isCollectionFile(relativePath: String): Boolean {
        val segments = segments(relativePath)
        return segments.size == 2 && !segments.first().startsWith(".") && segments.last() == COLLECTION_FILE
    }

    private fun segments(relativePath: String) = RulePath.normalize(relativePath).split('/')

    internal fun loadAll(
        parser: ArticleParser,
        files: Sequence<ArticleFile>,
        safeguards: ArticleSafeguards = ArticleSafeguards.DEFAULT,
    ): ArticleLoad {
        val articles = mutableListOf<Article>()
        val written = mutableMapOf<String, ArticleCollection>()
        val folders = mutableMapOf<String, String>()
        val errors = mutableListOf<ContentError>()
        val warnings = mutableListOf<ContentError>()
        val collectionFiles = mutableMapOf<String, Pair<String, CollectionYaml>>()

        /** The text that passed the safeguards, or null when they found a hard error. */
        fun safe(file: ArticleFile, text: String, markdown: Boolean): String? {
            val checked = safeguards.check(file.path, text, markdown)
            errors += checked.errors
            warnings += checked.warnings
            return checked.text.takeIf { checked.errors.isEmpty() }
        }

        files.sortedBy { it.path }.forEach { file ->
            when {
                isCollectionFile(file.path) -> text(file, errors, allowEmpty = true)?.let { safe(file, it, markdown = false) }?.let { text ->
                    collection(file, text, errors)?.let { (folder, collection, yaml) ->
                        written[collection.name] = collection
                        folders[collection.name] = folder
                        collectionFiles[collection.name] = file.path to yaml
                    }
                }
                isArticle(file.path) -> text(file, errors, allowEmpty = false)?.let { safe(file, it, markdown = true) }?.let { text ->
                    when (val result = parser.parse(file.path, text)) {
                        is ArticleParseResult.Success -> {
                            articles += result.article.copy(lastChanged = file.lastChanged)
                            warnings += result.warnings
                            folders.putIfAbsent(result.article.collection, file.path.substringBefore('/'))
                        }
                        is ArticleParseResult.Failure -> errors += result.error
                    }
                }
            }
        }

        val collections = folders.map { (name, folder) ->
            val collection = written[name] ?: ArticleCollection(name, titleFromName(folder))
            collectionFiles[name]?.let { (path, yaml) -> applyCuratedMetadata(collection, path, yaml, articles, warnings) } ?: collection
        }
        return ArticleLoad(articles, collections.sortedBy { it.name }, errors, warnings)
    }

    /** The file decoded as strict UTF-8, or null after recording why it cannot be loaded. */
    private fun text(file: ArticleFile, errors: MutableList<ContentError>, allowEmpty: Boolean): String? {
        val bytes = file.read()
        fun fail(message: String): String? {
            errors += ContentError(file.path, null, message)
            return null
        }
        if (bytes.size > MAX_BYTES) return fail("File is larger than 1 MB (${bytes.size} bytes): split it into smaller articles")
        val text = try {
            UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString()
        } catch (_: CharacterCodingException) {
            return fail("File is not valid UTF-8: save it with UTF-8 encoding")
        }
        if (!allowEmpty && text.removePrefix("\uFEFF").isBlank()) return fail("File is empty")
        return text
    }

    private fun collection(file: ArticleFile, text: String, errors: MutableList<ContentError>): Triple<String, ArticleCollection, CollectionYaml>? {
        val folder = file.path.substringBefore('/')
        val name = Slug.of(folder).value
        val written = try {
            yaml.decodeFromString(CollectionYaml.serializer(), text.ifBlank { "{}" })
        } catch (_: EmptyYamlDocumentException) {
            // Only comments: every key is optional, so this is the same as an empty file.
            CollectionYaml()
        } catch (e: YamlException) {
            errors += ContentError(file.path, e.line, "Collection file: ${e.message}")
            return null
        }
        val blank = written.glossary.withIndex().filter { (_, entry) -> entry.term.isBlank() || entry.definition.isBlank() }
        if (blank.isNotEmpty()) {
            blank.forEach { (index, _) -> errors += ContentError(file.path, null, "Collection file: glossary entry ${index + 1} needs a term and a definition") }
            return null
        }
        val collection = ArticleCollection(
            name = name,
            title = written.title?.trim()?.ifEmpty { null } ?: titleFromName(folder),
            owner = written.owner?.trim()?.ifEmpty { null },
            description = written.description?.trim()?.ifEmpty { null },
        )
        return Triple(folder, collection, written)
    }

    /**
     * Applies a collection file's curated metadata: topics and aliases onto its articles (replacing them in
     * [articles]), glossary entries onto the collection. An entry naming an article or section that does not exist is
     * a warning, since a re-export can rename pages: the topics are dropped, a glossary entry is kept without the link.
     */
    private fun applyCuratedMetadata(
        collection: ArticleCollection,
        path: String,
        yaml: CollectionYaml,
        articles: MutableList<Article>,
        warnings: MutableList<ContentError>,
    ): ArticleCollection {
        fun find(key: String): Int? {
            val id = ArticleId.fromPath("${collection.name}/${key.trim().removeSuffix(".md")}.md")
            return articles.indexOfFirst { it.id == id }.takeIf { it >= 0 }
        }

        yaml.articles.forEach { (key, entry) ->
            val index = find(key)
            if (index == null) {
                warnings += ContentError(path, null, "Unknown article '$key' in articles: its topics and aliases are not used")
            } else {
                articles[index] = articles[index].copy(topics = clean(entry.topics), aliases = clean(entry.aliases))
            }
        }

        val glossary = yaml.glossary.map { entry ->
            val article = entry.article?.let { key ->
                find(key)?.let(articles::get).also {
                    if (it == null) warnings += ContentError(path, null, "Unknown article '$key' for glossary term '${entry.term}'")
                }
            }
            val section = entry.section?.let { wanted ->
                article?.let { found ->
                    (found.section(Slug(wanted.trim())) ?: found.section(Slug.of(wanted)))?.slug.also {
                        if (it == null) warnings += ContentError(path, null, "Unknown section '$wanted' in ${found.id} for glossary term '${entry.term}'")
                    }
                }
            }
            TermDefinition(
                term = entry.term.trim(),
                definition = entry.definition.trim(),
                expansion = entry.expansion?.trim()?.ifEmpty { null },
                aliases = clean(entry.aliases),
                origin = TermOrigin.CURATED,
                articleId = article?.id,
                section = section ?: article?.sections?.firstOrNull()?.slug,
                collection = collection.name,
                sourcePath = path,
            )
        }
        return collection.copy(glossary = glossary)
    }

    private fun clean(values: List<String>) = values.map(String::trim).filter(String::isNotEmpty).distinct()
}

/**
 * Reads articles from a directory, e.g. the repo's `articles/` folder while editing locally. There is no build step to
 * capture commit dates, so an article's last-changed date is its file's modification date (UTC).
 */
class FileSystemArticleSource(
    private val root: Path,
    private val parser: ArticleParser = ArticleParser(),
) : ArticleSource {
    override fun load(): ArticleLoad {
        if (!root.isDirectory()) {
            return ArticleLoad(emptyList(), emptyList(), listOf(ContentError(root.toString(), null, "Articles directory does not exist")))
        }
        val files = Files.walk(root).use { paths ->
            paths.asSequence().filter { it.isRegularFile() }.toList()
        }
        return ArticleFiles.loadAll(
            parser,
            files.asSequence().map { file ->
                val lastChanged = LocalDate.ofInstant(file.getLastModifiedTime().toInstant(), ZoneOffset.UTC)
                ArticleFile(root.relativize(file).invariantSeparatorsPathString, lastChanged) { file.readBytes() }
            },
        )
    }
}

/**
 * Reads articles bundled as classpath resources under [root]. The build writes `<root>/index.txt`: a
 * `# built <date>` header, then one `<date>\t<path>` line per file, where the date is the file's last commit date or
 * `-` for a file with no commit yet. Such files get the build date.
 */
class ClasspathArticleSource(
    private val root: String = "articles",
    private val classLoader: ClassLoader = ClasspathArticleSource::class.java.classLoader,
    private val parser: ArticleParser = ArticleParser(),
) : ArticleSource {
    override fun load(): ArticleLoad {
        val indexPath = "$root/$INDEX"
        val index = classLoader.getResource(indexPath)?.readText()
            ?: return ArticleLoad(emptyList(), emptyList(), listOf(ContentError(indexPath, null, "Article index not found on the classpath")))

        val errors = mutableListOf<ContentError>()
        val lines = index.lines().withIndex().filter { it.value.isNotBlank() }
        val built = lines.firstOrNull()?.value?.trim()?.removePrefix(BUILT_HEADER)?.let(::parseDate)
        if (built == null) {
            errors += ContentError(indexPath, 1, "Article index must start with '$BUILT_HEADER<YYYY-MM-DD>'")
        }

        val files = lines.drop(1).mapNotNull { (lineIndex, line) ->
            val date = line.substringBefore('\t', missingDelimiterValue = "")
            val path = line.substringAfter('\t', missingDelimiterValue = "")
            val lastChanged = if (date == UNKNOWN_DATE) built else parseDate(date)
            val resource = classLoader.getResource("$root/$path")
            when {
                path.isEmpty() || (date != UNKNOWN_DATE && lastChanged == null) -> {
                    errors += ContentError(indexPath, lineIndex + 1, "Expected '<YYYY-MM-DD or ->\\t<path>', was '$line'")
                    null
                }
                resource == null -> {
                    errors += ContentError(path, null, "Listed in $indexPath but missing from the classpath")
                    null
                }
                else -> ArticleFile(path, lastChanged) { resource.readBytes() }
            }
        }

        val loaded = ArticleFiles.loadAll(parser, files.asSequence())
        return loaded.copy(errors = errors + loaded.errors)
    }

    private fun parseDate(text: String): LocalDate? =
        try {
            LocalDate.parse(text.trim())
        } catch (_: DateTimeParseException) {
            null
        }

    companion object {
        const val INDEX = "index.txt"
        const val BUILT_HEADER = "# built "
        const val UNKNOWN_DATE = "-"
    }
}
