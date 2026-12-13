package cloud.larn.knowledge.server

import cloud.larn.knowledge.application.GetGuidelines
import cloud.larn.knowledge.domain.OverrideAction
import cloud.larn.knowledge.domain.ProjectContext
import cloud.larn.knowledge.infrastructure.parsing.ManifestResult
import cloud.larn.knowledge.infrastructure.parsing.ProjectManifestParser
import io.kotest.matchers.collections.shouldBeEmpty
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.test.Test

/**
 * A project repo wired to the server: `corpus/sample-project` against the corpus rule base, plus the shape of
 * `examples/sample-project`, the template users copy. The template is not resolved against `rules/`, since users
 * replace the example rules with their own.
 */
class SampleProjectTest {
    private val corpusProject = McpTestSupport.corpus("sample-project")
    private val exampleProject = Path.of(checkNotNull(System.getProperty("sampleProject")) { "sampleProject system property not set" })

    private fun manifest(projectDir: Path): ProjectContext =
        ProjectManifestParser.parse(".rules.yaml", projectDir.resolve(".rules.yaml").readText())
            .shouldBeInstanceOf<ManifestResult.Success>().context

    private val context = manifest(corpusProject)
    private val guidelines = GetGuidelines({ McpTestSupport.corpusRuleBase })(context)

    @Test
    fun `manifest resolves without warnings`() {
        guidelines.warnings.shouldBeEmpty()
    }

    @Test
    fun `replaced and extended rules are in effect and their project docs exist`() {
        val marked = guidelines.rules.mapNotNull { rule -> rule.projectOverride?.let { rule.rule.id to it } }.toMap()

        marked.keys shouldContainAll context.overrides.filter { it.action != OverrideAction.WAIVE }.map { it.rule }
        marked.values.forEach { override -> corpusProject.resolve(override.doc!!).exists() shouldBe true }
    }

    @Test
    fun `the example project's manifest parses and every project doc it names exists`() {
        manifest(exampleProject).overrides.mapNotNull { it.doc }.forEach { exampleProject.resolve(it).exists() shouldBe true }
    }

    @Test
    fun `CLAUDE md tells the agent to call get_guidelines with the manifest`() {
        listOf(corpusProject, exampleProject).forEach { projectDir ->
            val instructions = projectDir.resolve("CLAUDE.md").readText()
            listOf(".rules.yaml", "get_guidelines", "docs/rules/").forEach { (it in instructions) shouldBe true }
        }
    }
}
