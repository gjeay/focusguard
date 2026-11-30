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

    /** "a.b.example.com" → [a.b.example.com, b.example.com, example.com]: what to look up in a blocklist. */
    fun parents(host: String): List<String> {
        val labels = host.split('.')
        return (0 until labels.size - 1).map { labels.drop(it).joinToString(".") }
    }

    /**
     * One line of a public blocklist, in hosts format ("0.0.0.0 example.com # comment")
     * or plain format ("example.com"). Null for comments, IP addresses and local names.
     */
    fun parseBlocklistLine(line: String): String? {
        val parts = line.substringBefore('#').trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val first = parts[0]
        val token = if (parts.size >= 2 && (isIp(first) || first == "::1")) parts[1] else first
        if (isIp(token)) return null
        return normalize(token)
    }

    private fun isIp(value: String): Boolean = value.isNotEmpty() && value.all { it.isDigit() || it == '.' }
}
