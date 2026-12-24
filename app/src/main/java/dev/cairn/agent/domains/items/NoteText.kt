package dev.cairn.agent.domains.items

/** Au-delà, la première ligne est un paragraphe : elle est abrégée pour servir de titre. */
internal const val MAX_TITLE_CHARS = 100

/**
 * Découpe un texte libre en description courte et détails. [joinNoteText] fait l'inverse :
 * le fichier Obsidian ne contient que le texte, sans format propre à Cairn.
 */
internal fun splitNoteText(text: String): Pair<String, String> {
    val clean = text.trim()
    val first = clean.lineSequence().first().trimEnd()
    if (first.length <= MAX_TITLE_CHARS) return first to clean.drop(first.length).trim()
    val cut = first.take(MAX_TITLE_CHARS - 1)
    return (cut.substringBeforeLast(' ', cut).trimEnd() + "…") to clean
}

internal fun joinNoteText(title: String, details: String): String {
    val short = title.trim()
    val rest = details.trim()
    return when {
        rest.isEmpty() -> short
        short.endsWith("…") && rest.startsWith(short.dropLast(1)) -> rest
        else -> "$short\n\n$rest"
    }
}

/** Vrai si les deux textes donnent le même item : les lignes vides autour du titre ne comptent pas. */
internal fun sameNoteText(a: String, b: String): Boolean = normalized(a) == normalized(b)

private fun normalized(text: String) = splitNoteText(text).let { (title, details) -> joinNoteText(title, details) }

/** Titre à afficher : une note Obsidian commence souvent par « # ». */
internal val ItemEntity.displayTitle: String
    get() = title.trimStart('#').trim().ifEmpty { "Sans titre" }
