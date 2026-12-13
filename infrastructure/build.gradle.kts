plugins {
    id("knowledge.kotlin-serialization")
}

dependencies {
    api(project(":application"))

    implementation(libs.commonmark)
    implementation(libs.kaml)
    // kaml is built against an older serialization runtime; align it with the rest of the project.
    implementation(libs.kotlinx.serialization.core)
}

// ArticleParserTest parses every article of the server's test corpus; rerun tests when it changes.
tasks.test {
    val corpusArticles = project(":server").layout.projectDirectory.dir("src/test/resources/corpus/articles")
    inputs.dir(corpusArticles).withPathSensitivity(PathSensitivity.RELATIVE)
    systemProperty("corpusArticles", corpusArticles.asFile.absolutePath)
}
