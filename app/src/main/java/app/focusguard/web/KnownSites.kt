package app.focusguard.web

/** Websites added automatically when the user picks one of these apps (they can remove them). */
object KnownSites {
    private val byPackage: Map<String, Set<String>> = mapOf(
        "com.instagram.android" to setOf("instagram.com"),
        "com.zhiliaoapp.musically" to setOf("tiktok.com"),
        "com.ss.android.ugc.trill" to setOf("tiktok.com"),
        "com.facebook.katana" to setOf("facebook.com"),
        "com.twitter.android" to setOf("x.com", "twitter.com"),
        "com.reddit.frontpage" to setOf("reddit.com"),
        "com.google.android.youtube" to setOf("youtube.com", "youtu.be"),
        "app.revanced.android.youtube" to setOf("youtube.com", "youtu.be"),
        "app.rvx.android.youtube" to setOf("youtube.com", "youtu.be"),
        "com.snapchat.android" to setOf("snapchat.com"),
        "com.pinterest" to setOf("pinterest.com"),
        "com.linkedin.android" to setOf("linkedin.com"),
        "com.netflix.mediaclient" to setOf("netflix.com"),
    )

    fun domainsFor(packageName: String): Set<String> = byPackage[packageName].orEmpty()
}
