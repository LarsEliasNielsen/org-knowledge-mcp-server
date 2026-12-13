package cloud.larn.knowledge.infrastructure.source

import cloud.larn.knowledge.application.ContentError
import cloud.larn.knowledge.application.RuleSource
import cloud.larn.knowledge.application.SourceLoad
import cloud.larn.knowledge.domain.RuleDoc
import cloud.larn.knowledge.infrastructure.parsing.RulePath
import cloud.larn.knowledge.infrastructure.parsing.MarkdownDocParser
import cloud.larn.knowledge.infrastructure.parsing.ParseResult
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.isDirectory
import kotlin.io.path.isRegularFile
import kotlin.io.path.readText
import kotlin.streams.asSequence

/** Which files under the rules root are rule files. Shared by every source and the build's bundling. */
object RuleFiles {
    /** Every non-hidden file except a top-level README.md, which documents the folder for authors. */
    fun isRuleFile(relativePath: String): Boolean {
        val segments = RulePath.normalize(relativePath).split('/')
        return segments.none { it.startsWith(".") } && segments != listOf("README.md")
    }

    internal fun parseAll(parser: MarkdownDocParser, files: Sequence<Pair<String, () -> String>>): SourceLoad {
        val docs = mutableListOf<RuleDoc>()
        val errors = mutableListOf<ContentError>()
        files.filter { (path, _) -> isRuleFile(path) }.sortedBy { it.first }.forEach { (path, read) ->
            when (val result = parser.parse(path, read())) {
                is ParseResult.Success -> docs += result.doc
                is ParseResult.Failure -> errors += result.errors
            }
        }
        return SourceLoad(docs, errors)
    }
}

/** Reads rule files from a directory, e.g. the repo's `rules/` folder while editing locally. */
class FileSystemRuleSource(
    private val root: Path,
    private val parser: MarkdownDocParser = MarkdownDocParser(),
) : RuleSource {
    override fun load(): SourceLoad {
        if (!root.isDirectory()) {
            return SourceLoad(emptyList(), listOf(ContentError(root.toString(), null, "Rules directory does not exist")))
        }
        val files = Files.walk(root).use { paths ->
            paths.asSequence().filter { it.isRegularFile() }.toList()
        }
        return RuleFiles.parseAll(
            parser,
            files.asSequence().map { file -> root.relativize(file).invariantSeparatorsPathString to { file.readText() } },
        )
    }
}

/**
 * Reads rule files bundled as classpath resources under [root]. Classpath directories can't be listed
 * inside a JAR, so the build writes `<root>/index.txt` with one relative path per line.
 */
class ClasspathRuleSource(
    private val root: String = "rules",
    private val classLoader: ClassLoader = ClasspathRuleSource::class.java.classLoader,
    private val parser: MarkdownDocParser = MarkdownDocParser(),
) : RuleSource {
    override fun load(): SourceLoad {
        val indexPath = "$root/$INDEX"
        val index = classLoader.getResource(indexPath)?.readText()
            ?: return SourceLoad(emptyList(), listOf(ContentError(indexPath, null, "Rules index not found on the classpath")))

        val missing = mutableListOf<ContentError>()
        val files = index.lineSequence().map(String::trim).filter(String::isNotEmpty).mapNotNull { path ->
            val resource = classLoader.getResource("$root/$path")
            if (resource == null) {
                missing += ContentError(path, null, "Listed in $indexPath but missing from the classpath")
                null
            } else {
                path to { resource.readText() }
            }
        }.toList()

        val loaded = RuleFiles.parseAll(parser, files.asSequence())
        return loaded.copy(errors = missing + loaded.errors)
    }

    companion object {
        const val INDEX = "index.txt"
    }
}
