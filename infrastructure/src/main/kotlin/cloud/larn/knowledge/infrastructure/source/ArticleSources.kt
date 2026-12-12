package cloud.larn.knowledge.infrastructure.source

import cloud.larn.knowledge.application.ArticleLoad
import cloud.larn.knowledge.application.ArticleSource
import cloud.larn.knowledge.application.KnowledgeError
import cloud.larn.knowledge.domain.Article
import cloud.larn.knowledge.domain.ArticleCollection
import cloud.larn.knowledge.domain.Slug
import cloud.larn.knowledge.infrastructure.parsing.ArticleParseResult
import cloud.larn.knowledge.infrastructure.parsing.ArticleParser
import cloud.larn.knowledge.infrastructure.parsing.CollectionYaml
import cloud.larn.knowledge.infrastructure.parsing.KnowledgePath
import cloud.larn.knowledge.infrastructure.parsing.titleFromName
import com.charleskorn.kaml.Yaml
import com.charleskorn.kaml.YamlConfiguration
import com.charleskorn.kaml.YamlException
import java.nio.file.Files
import java.nio.file.Path
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeParseException
import kotlin.io.path.getLastModifiedTime
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.readText
import kotlin.streams.asSequence

/** A file under the articles root: its relative path, when it last changed, and how to read it. */
internal class ArticleFile(val path: String, val lastChanged: LocalDate?, val read: () -> String)

/**
 * Which files under the articles root are loaded, and how. Every collection is a top-level folder; files directly in
 * the root (such as the authors' README), hidden files and anything that is not Markdown or a collection file are
 * skipped, so images and attachments are never served.
 */
object ArticleFiles {
    const val COLLECTION_FILE = "_collection.yaml"

    private val yaml = Yaml(configuration = YamlConfiguration(strictMode = true))

    fun isArticle(relativePath: String): Boolean {
        val segments = segments(relativePath)
        return segments.size >= 2 && segments.none { it.startsWith(".") } && segments.last().endsWith(".md")
    }

    fun isCollectionFile(relativePath: String): Boolean {
        val segments = segments(relativePath)
        return segments.size == 2 && !segments.first().startsWith(".") && segments.last() == COLLECTION_FILE
    }

    private fun segments(relativePath: String) = KnowledgePath.normalize(relativePath).split('/')

    internal fun loadAll(parser: ArticleParser, files: Sequence<ArticleFile>): ArticleLoad {
        val articles = mutableListOf<Article>()
        val written = mutableMapOf<String, ArticleCollection>()
        val folders = mutableMapOf<String, String>()
        val errors = mutableListOf<KnowledgeError>()

        files.sortedBy { it.path }.forEach { file ->
            when {
                isCollectionFile(file.path) -> collection(file, errors)?.let { (folder, collection) ->
                    written[collection.name] = collection
                    folders[collection.name] = folder
                }
                isArticle(file.path) -> when (val result = parser.parse(file.path, file.read())) {
                    is ArticleParseResult.Success -> {
                        articles += result.article.copy(lastChanged = file.lastChanged)
                        folders.putIfAbsent(result.article.collection, file.path.substringBefore('/'))
                    }
                    is ArticleParseResult.Failure -> errors += result.error
                }
            }
        }

        val collections = folders.map { (name, folder) -> written[name] ?: ArticleCollection(name, titleFromName(folder)) }
        return ArticleLoad(articles, collections.sortedBy { it.name }, errors)
    }

    private fun collection(file: ArticleFile, errors: MutableList<KnowledgeError>): Pair<String, ArticleCollection>? {
        val folder = file.path.substringBefore('/')
        val name = Slug.of(folder).value
        val written = try {
            yaml.decodeFromString(CollectionYaml.serializer(), file.read().ifBlank { "{}" })
        } catch (e: YamlException) {
            errors += KnowledgeError(file.path, e.line, "Collection file: ${e.message}")
            return null
        }
        return folder to ArticleCollection(
            name = name,
            title = written.title?.trim()?.ifEmpty { null } ?: titleFromName(folder),
            owner = written.owner?.trim()?.ifEmpty { null },
            description = written.description?.trim()?.ifEmpty { null },
        )
    }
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
            return ArticleLoad(emptyList(), emptyList(), listOf(KnowledgeError(root.toString(), null, "Articles directory does not exist")))
        }
        val files = Files.walk(root).use { paths ->
            paths.asSequence().filter { it.isRegularFile() }.toList()
        }
        return ArticleFiles.loadAll(
            parser,
            files.asSequence().map { file ->
                val lastChanged = LocalDate.ofInstant(file.getLastModifiedTime().toInstant(), ZoneOffset.UTC)
                ArticleFile(root.relativize(file).invariantSeparatorsPathString, lastChanged) { file.readText() }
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
            ?: return ArticleLoad(emptyList(), emptyList(), listOf(KnowledgeError(indexPath, null, "Article index not found on the classpath")))

        val errors = mutableListOf<KnowledgeError>()
        val lines = index.lines().withIndex().filter { it.value.isNotBlank() }
        val built = lines.firstOrNull()?.value?.trim()?.removePrefix(BUILT_HEADER)?.let(::parseDate)
        if (built == null) {
            errors += KnowledgeError(indexPath, 1, "Article index must start with '$BUILT_HEADER<YYYY-MM-DD>'")
        }

        val files = lines.drop(1).mapNotNull { (lineIndex, line) ->
            val date = line.substringBefore('\t', missingDelimiterValue = "")
            val path = line.substringAfter('\t', missingDelimiterValue = "")
            val lastChanged = if (date == UNKNOWN_DATE) built else parseDate(date)
            val resource = classLoader.getResource("$root/$path")
            when {
                path.isEmpty() || (date != UNKNOWN_DATE && lastChanged == null) -> {
                    errors += KnowledgeError(indexPath, lineIndex + 1, "Expected '<YYYY-MM-DD or ->\\t<path>', was '$line'")
                    null
                }
                resource == null -> {
                    errors += KnowledgeError(path, null, "Listed in $indexPath but missing from the classpath")
                    null
                }
                else -> ArticleFile(path, lastChanged) { resource.readText() }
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
