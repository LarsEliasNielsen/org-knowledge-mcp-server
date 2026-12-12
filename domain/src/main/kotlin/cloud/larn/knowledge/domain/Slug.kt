package cloud.larn.knowledge.domain

/**
 * Heading anchor, close to GitHub's: `## Logging and context` -> `logging-and-context`. Unlike GitHub, runs of hyphens
 * collapse into one, so `Error modelling - exceptions` becomes `error-modelling-exceptions`, not `error-modelling---exceptions`.
 */
@JvmInline
value class Slug(val value: String) {
    override fun toString(): String = value

    companion object {
        private val REMOVED = Regex("[^\\p{L}\\p{N}\\p{M}\\p{Pc} -]")
        private val HYPHEN_RUN = Regex("-{2,}")

        /**
         * Lowercases, drops punctuation (keeping letters, digits, `-` and `_`), turns each space into `-`, collapses
         * runs of `-` into one and trims `-` from both ends.
         */
        fun of(heading: String): Slug =
            Slug(
                heading.trim().lowercase()
                    .replace(REMOVED, "")
                    .replace(' ', '-')
                    .replace(HYPHEN_RUN, "-")
                    .trim('-'),
            )
    }
}
