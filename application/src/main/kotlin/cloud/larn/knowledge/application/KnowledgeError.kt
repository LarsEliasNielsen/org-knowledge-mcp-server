package cloud.larn.knowledge.application

/**
 * A problem in the knowledge base or the articles, located by file path (relative to its root) and 1-based line.
 * Used for article warnings too, which never stop loading.
 */
data class KnowledgeError(val path: String, val line: Int?, val message: String) {
    override fun toString(): String = if (line == null) "$path: $message" else "$path:$line: $message"
}
