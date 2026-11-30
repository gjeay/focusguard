package app.focusguard.rules

/**
 * Keywords block anything whose name or address contains them: "instagram" matches instagram.com,
 * instagram.fr, m.instagram.com, the Instagram app (com.instagram.android) and Instagram Lite;
 * "porn" matches any website address or search containing "porn".
 * Matched against the browser address bar (address or search words) and app package names only,
 * never page content.
 */
object Keywords {
    const val MIN_LENGTH = 3

    /** Lowercase letters, digits and dashes; at least [MIN_LENGTH] characters (so "a" cannot block everything). */
    fun normalize(input: String): String? {
        val k = input.trim().lowercase().filter { it.isLetterOrDigit() || it == '-' }
        return k.takeIf { it.length >= MIN_LENGTH }
    }

    fun inText(keywords: Set<String>, text: String?): Boolean =
        text != null && keywords.any { text.contains(it) }
}
