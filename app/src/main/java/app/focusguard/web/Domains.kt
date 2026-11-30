package app.focusguard.web

object Domains {

    /**
     * Host from what a browser address bar shows ("instagram.com/explore", "https://m.youtube.com/watch?v=1").
     * Null when it is not a web address (a search being typed, "chrome://newtab", a hint text).
     */
    fun hostOf(text: String): String? {
        var s = text.trim().lowercase()
        if (s.isEmpty() || s.contains(' ')) return null
        s = s.substringAfter("://", s)
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
        s = s.substringAfter('@').substringBefore(':')
        s = s.removePrefix("www.").trim('.')
        val valid = s.contains('.') && s.all { it.isLetterOrDigit() || it == '.' || it == '-' }
        return if (valid) s else null
    }

    /** What the user types or a blocklist entry ("*.instagram.com", "https://www.instagram.com/") → "instagram.com". */
    fun normalize(input: String): String? = hostOf(input.trim().removePrefix("*."))

    /** A domain always covers its subdomains: "instagram.com" matches "m.instagram.com". */
    fun matches(host: String, domain: String): Boolean = host == domain || host.endsWith(".$domain")
}
