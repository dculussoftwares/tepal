package com.dculus.tepal.core.media.changes

enum class AlbumNameProblem { Empty, TooLong, BadCharacter, DotsOrSpacesAtTheEnds }

object AlbumNames {
    private const val MAX_CHARACTERS = 100

    // File systems limit a name to 255 bytes; Tamil and emoji take three or four each.
    private const val MAX_BYTES = 240

    // Not allowed on the FAT file systems of SD cards, so Android would silently change them.
    private const val FORBIDDEN = "/\\:*?\"<>|"

    /** Null when [name] can be used for a new album. */
    fun problem(name: String): AlbumNameProblem? = when {
        name.isBlank() -> AlbumNameProblem.Empty
        name.codePointCount(0, name.length) > MAX_CHARACTERS || name.toByteArray().size > MAX_BYTES ->
            AlbumNameProblem.TooLong
        name.any { it in FORBIDDEN || it.isISOControl() } -> AlbumNameProblem.BadCharacter
        name.first() == '.' || name.first().isWhitespace() || name.last() == '.' || name.last().isWhitespace() ->
            AlbumNameProblem.DotsOrSpacesAtTheEnds
        else -> null
    }

    /** Where a new album with this (valid) name lives. */
    fun relativePath(name: String) = "Pictures/$name/"
}

/** Android lets apps create photos only under DCIM and Pictures, and videos also under Movies. */
fun isAllowedFolder(relativePath: String, isVideo: Boolean): Boolean {
    val segments = relativePath.removeSuffix("/").split('/')
    if (segments.any { it.isBlank() || it == "." || it == ".." }) return false
    val allowed = if (isVideo) listOf("DCIM", "Movies", "Pictures") else listOf("DCIM", "Pictures")
    return allowed.any { it.equals(segments.first(), ignoreCase = true) }
}

private val EDITED = Regex("_edited(_\\d+)?$")
private const val MAX_STEM_BYTES = 180

/** IMG_1.heic becomes IMG_1_edited.jpg, then IMG_1_edited_2.jpg. */
fun editedName(source: String, extension: String, attempt: Int): String {
    var stem = source.substringBeforeLast('.').replace(EDITED, "")
    while (stem.toByteArray().size > MAX_STEM_BYTES) {
        stem = stem.substring(0, stem.offsetByCodePoints(stem.length, -1))
    }
    val number = if (attempt > 1) "_$attempt" else ""
    return "${stem}_edited$number.$extension"
}

/**
 * The type to give MediaStore. It appends a second extension when the type and the name disagree, so the name's own
 * type wins when it is the same kind of media.
 */
fun mimeFor(name: String, stored: String, isVideo: Boolean, typeOfExtension: (String) -> String?): String {
    val kind = if (isVideo) "video/" else "image/"
    val fromName = name.substringAfterLast('.', "").lowercase().takeIf { it.isNotEmpty() }?.let(typeOfExtension)
    return fromName?.takeIf { it.startsWith(kind) }
        ?: stored.takeIf { it.startsWith(kind) }
        ?: if (isVideo) "video/mp4" else "image/jpeg"
}

/** True when MediaStore could have given a file requested as [requested] the name [actual]. */
fun isVariantName(actual: String, requested: String): Boolean {
    val stem = requested.substringBeforeLast('.')
    return actual == requested || Regex("${Regex.escape(stem)}( \\(\\d+\\))?(\\.[^.]*){0,2}").matches(actual)
}
