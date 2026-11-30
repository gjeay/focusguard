package app.focusguard.web

/**
 * View IDs of the address bar in each supported browser (read by the accessibility service).
 * Browsers rename these from time to time: if a browser stops being detected, check its current ID
 * and add it to the list (several IDs per browser are tried in order).
 */
object Browsers {
    val addressBarIds: Map<String, List<String>> = mapOf(
        "com.android.chrome" to listOf("url_bar"),
        "com.chrome.beta" to listOf("url_bar"),
        "com.brave.browser" to listOf("url_bar"),
        "com.microsoft.emmx" to listOf("url_bar"),
        "com.sec.android.app.sbrowser" to listOf("location_bar_edit_text"),
        "org.mozilla.firefox" to listOf("mozac_browser_toolbar_url_view", "url_bar_title"),
        "com.opera.browser" to listOf("url_field"),
        "com.duckduckgo.mobile.android" to listOf("omnibarTextInput"),
    )

    fun isBrowser(packageName: String): Boolean = packageName in addressBarIds
}
