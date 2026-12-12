import java.time.LocalDate

plugins {
    id("knowledge.ktor-server")
}

application {
    mainClass = "io.ktor.server.netty.EngineMain"
}

ktor {
    fatJar {
        archiveFileName = "knowledge-mcp-server.jar"
    }
}

dependencies {
    implementation(project(":infrastructure"))

    implementation(platform(libs.ktor.bom))
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.config.yaml)
    implementation(libs.mcp.server)
    runtimeOnly(libs.logback.classic)

    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.mcp.client)
}

// SampleProjectTest checks examples/sample-project against the bundled knowledge; rerun tests when it changes.
tasks.test {
    val sampleProject = rootProject.layout.projectDirectory.dir("examples/sample-project")
    inputs.dir(sampleProject).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("sampleProject", sampleProject.asFile.absolutePath)
    val articles = rootProject.layout.projectDirectory.dir("articles")
    inputs.dir(articles).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("articlesDir", articles.asFile.absolutePath)
    val articleQuestions = project(":infrastructure").layout.projectDirectory.file("src/test/resources/evaluation/article-questions.yaml")
    inputs.file(articleQuestions).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("articleQuestions", articleQuestions.asFile.absolutePath)
    // The share of evaluation questions whose article must rank in the top 3; -PsearchHitRateTarget=0.9 raises it.
    systemProperty("searchHitRateTarget", providers.gradleProperty("searchHitRateTarget").getOrElse("0.80"))
}

// Content version = git SHA of the build, bundled as a classpath resource. A build with uncommitted or untracked
// changes gets a "-dirty" suffix, since its content doesn't match the commit. Falls back to "dev" outside a git
// checkout or before the first commit.
val gitHead: Provider<String> = providers.exec {
    commandLine("git", "rev-parse", "--short=12", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.trim() }
val gitDirty: Provider<Boolean> = providers.exec {
    commandLine("git", "status", "--porcelain")
    isIgnoreExitValue = true
}.standardOutput.asText.map { it.isNotBlank() }
val gitSha: Provider<String> = gitHead.zip(gitDirty) { head, dirty ->
    when {
        head.isEmpty() -> "dev"
        dirty -> "$head-dirty"
        else -> head
    }
}.orElse("dev")

val generateBuildInfo = tasks.register("generateBuildInfo") {
    val version = gitSha
    val outputDir = layout.buildDirectory.dir("generated/build-info")
    inputs.property("version", version)
    outputs.dir(outputDir)
    doLast {
        val file = outputDir.get().file("build-info.properties").asFile
        file.parentFile.mkdirs()
        file.writeText("version=${version.get()}\n")
    }
}

// Bundles the repo's knowledge/ folder as classpath resources under knowledge/, plus knowledge/index.txt
// listing every file, since classpath directories can't be listed inside a JAR.
val bundleKnowledge = tasks.register("bundleKnowledge") {
    val sourceDir = rootProject.layout.projectDirectory.dir("knowledge")
    val outputDir = layout.buildDirectory.dir("generated/knowledge")
    inputs.dir(sourceDir).withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.dir(outputDir)
    doLast {
        val source = sourceDir.asFile
        val target = outputDir.get().dir("knowledge").asFile
        target.deleteRecursively()
        val files = source.walkTopDown()
            .onEnter { it == source || !it.name.startsWith(".") }
            .filter { it.isFile && !it.name.startsWith(".") }
            .map { it.relativeTo(source).invariantSeparatorsPath }
            .sorted()
            .toList()
        files.forEach { source.resolve(it).copyTo(target.resolve(it)) }
        target.resolve("index.txt").writeText(files.joinToString("\n", postfix = "\n"))
    }
}

// Last commit date per file under articles/, from one `git log` over the folder: the newest date listed for a path wins.
// Empty outside a git checkout; files without a commit then get the build date when bundled.
val articleCommitDates: Provider<Map<String, String>> = providers.exec {
    workingDir = rootDir
    commandLine("git", "-c", "core.quotePath=false", "log", "--format=%cs", "--name-only", "--", "articles")
    isIgnoreExitValue = true
}.standardOutput.asText.map { log ->
    val dates = mutableMapOf<String, String>()
    var date: String? = null
    log.lineSequence().map(String::trim).filter(String::isNotEmpty).forEach { line ->
        if (Regex("\\d{4}-\\d{2}-\\d{2}").matches(line)) {
            date = line
        } else {
            date?.let { dates.putIfAbsent(line.removePrefix("articles/"), it) }
        }
    }
    dates.toMap()
}.orElse(emptyMap())

// Bundles the repo's articles/ folder as classpath resources under articles/: Markdown files and _collection.yaml
// inside collection folders only, so images, attachments, hidden files and the authors' README are left out.
// articles/index.txt starts with "# built <date>" and lists "<last commit date or ->\t<path>" per file.
val bundleArticles = tasks.register("bundleArticles") {
    val sourceDir = rootProject.layout.projectDirectory.dir("articles")
    val outputDir = layout.buildDirectory.dir("generated/articles")
    val commitDates = articleCommitDates
    inputs.dir(sourceDir).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.property("commitDates", commitDates)
    outputs.dir(outputDir)
    doLast {
        val source = sourceDir.asFile
        val target = outputDir.get().dir("articles").asFile
        target.deleteRecursively()
        val files = source.walkTopDown()
            .onEnter { it == source || !it.name.startsWith(".") }
            .filter { it.isFile && !it.name.startsWith(".") }
            .map { it.relativeTo(source).invariantSeparatorsPath }
            .filter { path ->
                val segments = path.split('/')
                (segments.size >= 2 && path.endsWith(".md")) || (segments.size == 2 && segments[1] == "_collection.yaml")
            }
            .sorted()
            .toList()
        files.forEach { source.resolve(it).copyTo(target.resolve(it)) }
        val dates = commitDates.get()
        val lines = listOf("# built ${LocalDate.now()}") + files.map { "${dates[it] ?: "-"}\t$it" }
        target.resolve("index.txt").writeText(lines.joinToString("\n", postfix = "\n"))
    }
}

sourceSets.main {
    resources.srcDir(generateBuildInfo)
    resources.srcDir(bundleKnowledge)
    resources.srcDir(bundleArticles)
}

// Show what tests write to stderr, so the build prints the article warnings from ArticleContentTest.
tasks.test {
    testLogging { events("failed", "standard_error") }
}
