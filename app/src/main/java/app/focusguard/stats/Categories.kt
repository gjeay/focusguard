package app.focusguard.stats

import app.focusguard.web.Domains

enum class Category { DISTRACTING, NEUTRAL, PRODUCTIVE }

/** Where an item's category comes from. */
enum class CategorySource {
    /** Nothing known about it: neutral. */
    DEFAULT,
    /** Set automatically from FocusGuard's built-in list (M6: AI classification). */
    AUTO,
    /** Changed by hand: always wins. */
    MANUAL,
}

/**
 * Category of an app ("app:<package>") or website ("web:<domain>").
 * The user's choice always wins; then a small built-in list; everything else is neutral.
 * M6 will fill unknown items with an AI classification (still overridable by the user).
 */
object Categories {

    fun of(key: String, overrides: Map<String, Category>): Category {
        overrides[key]?.let { return it }
        if (key.startsWith(WEB)) {
            // m.youtube.com → youtube.com
            for (domain in Domains.parents(key.removePrefix(WEB))) {
                overrides[WEB + domain]?.let { return it }
                DEFAULT_SITES[domain]?.let { return it }
            }
            return Category.NEUTRAL
        }
        return DEFAULT_APPS[key.removePrefix(APP)] ?: Category.NEUTRAL
    }

    fun sourceOf(key: String, overrides: Map<String, Category>): CategorySource {
        if (key in overrides) return CategorySource.MANUAL
        if (key.startsWith(WEB)) {
            for (domain in Domains.parents(key.removePrefix(WEB))) {
                if (WEB + domain in overrides) return CategorySource.MANUAL
                if (domain in DEFAULT_SITES) return CategorySource.AUTO
            }
            return CategorySource.DEFAULT
        }
        return if (key.removePrefix(APP) in DEFAULT_APPS) CategorySource.AUTO else CategorySource.DEFAULT
    }

    /** Category the item gets when the user's own choice is removed. */
    fun automatic(key: String): Category = of(key, emptyMap())

    private const val APP = "app:"
    private const val WEB = "web:"

    private val DEFAULT_APPS: Map<String, Category> =
        listOf(
            "com.instagram.android", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.facebook.katana",
            "com.twitter.android", "com.reddit.frontpage", "com.google.android.youtube", "com.snapchat.android",
            "app.revanced.android.youtube", "app.rvx.android.youtube",
            "com.pinterest", "com.netflix.mediaclient", "tv.twitch.android.app", "com.disney.disneyplus",
            "com.amazon.avod.thirdpartyclient", "com.tinder", "com.king.candycrushsaga",
        ).associateWith { Category.DISTRACTING } +
            listOf(
                "com.google.android.gm", "com.google.android.calendar", "com.google.android.apps.docs",
                "com.google.android.apps.docs.editors.docs", "com.google.android.apps.docs.editors.sheets",
                "com.google.android.apps.docs.editors.slides", "com.google.android.keep", "com.microsoft.office.outlook",
                "com.microsoft.teams", "com.microsoft.office.word", "com.microsoft.office.excel", "com.Slack",
                "notion.id", "com.todoist", "com.duolingo", "com.anthropic.claude",
            ).associateWith { Category.PRODUCTIVE }

    private val DEFAULT_SITES: Map<String, Category> =
        listOf(
            "instagram.com", "tiktok.com", "facebook.com", "x.com", "twitter.com", "reddit.com", "youtube.com",
            "youtu.be", "snapchat.com", "pinterest.com", "netflix.com", "twitch.tv",
        ).associateWith { Category.DISTRACTING } +
            listOf(
                "mail.google.com", "calendar.google.com", "docs.google.com", "drive.google.com", "notion.so",
                "github.com", "claude.ai", "wikipedia.org", "linkedin.com",
            ).associateWith { Category.PRODUCTIVE }
}
