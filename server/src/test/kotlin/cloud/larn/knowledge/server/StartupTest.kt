package cloud.larn.knowledge.server

import cloud.larn.knowledge.domain.ArticleId
import cloud.larn.knowledge.server.config.toServerConfig
import io.kotest.assertions.throwables.shouldThrowAny
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.config.MapApplicationConfig
import io.ktor.server.testing.testApplication
import org.slf4j.LoggerFactory
import java.nio.file.Path
import kotlin.test.Test

/** Runs the real [module] entry point against fixture knowledge directories. */
class StartupTest {
    private fun fixture(name: String): String =
        Path.of(checkNotNull(javaClass.getResource("/fixtures/$name")).toURI()).toString()

    private fun config(knowledgeDir: String? = null, articlesDir: String? = null) =
        MapApplicationConfig("knowledge.allowedHosts" to "localhost").apply {
            knowledgeDir?.let { put("knowledge.dir", it) }
            articlesDir?.let { put("knowledge.articlesDir", it) }
        }

    private val log = LoggerFactory.getLogger(StartupTest::class.java)

    /** The repo's articles/ folder, passed in by the build. */
    private val repoArticles: String = checkNotNull(System.getProperty("articlesDir")) { "articlesDir system property not set" }

    @Test
    fun `loads the bundled articles with collections and commit dates`() {
        val library = loadArticles(config().toServerConfig(), log).current()

        val root = Path.of(repoArticles).toFile()
        library.articles.size shouldBe root.walk().count { it.extension == "md" && it.parentFile != root }
        library.collections.map { it.name } shouldContainExactly
            listOf("architecture", "billing-domain", "engineering-practices", "kotlin-guidelines", "python", "testing")
        library.collection("python").shouldNotBeNull().title shouldBe "Python"
        library.collection("billing-domain").shouldNotBeNull().owner shouldBe "billing-team"
        library.articles.forEach { it.lastChanged.shouldNotBeNull() }
    }

    @Test
    fun `loads articles from a directory and serves the same rules`() {
        val bundled = loadKnowledgeBase(config().toServerConfig(), log)
        val library = loadArticles(config(articlesDir = repoArticles).toServerConfig(), log).current()

        library.article(ArticleId("billing-domain/payments/cut-off-times")).shouldNotBeNull().lastChanged.shouldNotBeNull()
        loadKnowledgeBase(config(articlesDir = repoArticles).toServerConfig(), log).docs shouldBe bundled.docs
    }

    @Test
    fun `fails startup when the articles directory does not exist`() {
        val thrown = shouldThrowAny {
            testApplication {
                environment { config = config(articlesDir = Path.of(repoArticles, "missing").toString()) }
                application { module() }
                startApplication()
            }
        }

        generateSequence(thrown) { it.cause }.firstOrNull { it is InvalidArticlesException }
            .shouldBeInstanceOf<InvalidArticlesException>().errors.single().message shouldBe "Articles directory does not exist"
    }

    @Test
    fun `article warnings are kept and never block startup or a rule change`() = testApplication {
        val articles = loadArticles(config(articlesDir = fixture("articles-warnings")).toServerConfig(), log)
        articles.current().articles.map { it.id.value } shouldContainExactly listOf("python/notes")
        articles.warnings().map { "${it.path}:${it.line}" } shouldContainExactly
            listOf("python/notes.md:1", "python/notes.md:3", "python/notes.md:3")

        environment { config = config(fixture("valid"), articlesDir = fixture("articles-warnings")) }
        application { module() }

        client.get("/health") { header(HttpHeaders.Host, "localhost") }.status shouldBe HttpStatusCode.OK
    }

    @Test
    fun `fails startup on a hard article error, naming the file`() {
        val thrown = shouldThrowAny {
            testApplication {
                environment { config = config(articlesDir = fixture("articles-invalid")) }
                application { module() }
                startApplication()
            }
        }

        generateSequence(thrown) { it.cause }.firstOrNull { it is InvalidArticlesException }
            .shouldBeInstanceOf<InvalidArticlesException>().errors.single().toString() shouldBe "python/empty.md: File is empty"
    }

    @Test
    fun `fails startup on an agent-directed phrase, naming the file and line`() {
        val thrown = shouldThrowAny {
            testApplication {
                environment { config = config(articlesDir = fixture("articles-injection")) }
                application { module() }
                startApplication()
            }
        }

        generateSequence(thrown) { it.cause }.firstOrNull { it is InvalidArticlesException }
            .shouldBeInstanceOf<InvalidArticlesException>().errors.single().toString() shouldBe
            "python/helpful.md:5: Agent-directed phrase 'system prompt': articles must not address the agent reading them"
    }

    @Test
    fun `starts from the bundled knowledge base`() = testApplication {
        environment { config = config() }
        application { module() }

        client.get("/health") { header(HttpHeaders.Host, "localhost") }.status shouldBe HttpStatusCode.OK
    }

    @Test
    fun `starts from a knowledge directory`() = testApplication {
        environment { config = config(fixture("valid")) }
        application { module() }

        client.get("/health") { header(HttpHeaders.Host, "localhost") }.status shouldBe HttpStatusCode.OK
    }

    @Test
    fun `fails startup on an invalid knowledge base and lists every error`() {
        val thrown = shouldThrowAny {
            testApplication {
                environment { config = config(fixture("invalid")) }
                application { module() }
                startApplication()
            }
        }

        val cause = generateSequence(thrown) { it.cause }.firstOrNull { it is InvalidKnowledgeBaseException }
        cause.shouldBeInstanceOf<InvalidKnowledgeBaseException>().errors.map { "${it.path}: ${it.message}" } shouldContainExactly
            listOf(
                "org/a.md: Duplicate doc id 'org-dup' (also in org/b.md)",
                "org/a.md: Related doc 'missing-doc' does not exist",
                "org/b.md: Duplicate doc id 'org-dup' (also in org/a.md)",
                "org/c.md: Invalid kind 'howto': expected one of guideline, architecture, adr, library, service",
            )
    }
}
