package com.dculus.tepal.feature.viewer

enum class NameProblem { Empty, BadCharacter, Hidden, TooLong, Taken }

/** Rules for renaming. The extension is never edited. */
object FileNames {
    /** Android's file systems allow 255 bytes in a name. */
    private const val MAX_BYTES = 255
    private const val FORBIDDEN = "/\\:*?\"<>|"

    /** With its dot, or empty. A leading dot alone is not an extension. */
    fun extension(name: String): String {
        val dot = name.lastIndexOf('.')
        return if (dot <= 0) "" else name.substring(dot)
    }

    fun base(name: String): String = name.removeSuffix(extension(name))

    fun rename(current: String, newBase: String): String = newBase.trim() + extension(current)

    fun problem(current: String, newBase: String, siblings: Collection<String>): NameProblem? {
        val base = newBase.trim()
        val name = base + extension(current)
        return when {
            name == current -> null
            base.isEmpty() -> NameProblem.Empty
            base.any { it in FORBIDDEN || it.isISOControl() } -> NameProblem.BadCharacter
            base.startsWith('.') -> NameProblem.Hidden
            name.toByteArray().size > MAX_BYTES -> NameProblem.TooLong
            // Shared storage ignores case, so "a.jpg" and "A.jpg" are the same file.
            siblings.any { it.equals(name, ignoreCase = true) } -> NameProblem.Taken
            else -> null
        }
    }
}
