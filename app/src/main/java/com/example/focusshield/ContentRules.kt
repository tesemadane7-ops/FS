package com.example.focusshield

class ContentRule(val key: String, val title: String, val desc: String)

/**
 * All the "block part of an app" rules live here.
 * Apps change their screens often, so if a rule stops working this is the
 * only file that needs tweaking.
 */
object ContentRules {

    val all = listOf(
        ContentRule("adult", "Block adult content", "Closes browser pages whose address has adult keywords"),
        ContentRule("reels", "Block Facebook reels", "Kicks you out of the Reels screens"),
        ContentRule("ig_search", "Block Instagram search", "Blocks the Search & Explore tab"),
        ContentRule("yt_shorts", "Block YouTube Shorts", "Kicks you out of the Shorts player"),
        ContentRule("snap_stories", "Block Snapchat Stories", "Blocks the Stories tab"),
        ContentRule("x_search", "Block X(twitter) search", "Blocks the Search & Explore tab and the search box"),
        // in the all list:
        ContentRule("tg_search", "Block Telegram search", "Closes the search box"),
        )

    private val YOUTUBE = setOf("com.google.android.youtube")
    val INSTAGRAM = setOf("com.instagram.android")
    private val FACEBOOK = setOf("com.facebook.katana", "com.facebook.lite")
    val SNAPCHAT = setOf("com.snapchat.android")
    val TWITTER = setOf("com.twitter.android")

    // with the other app lists, public and above watched:
    val TELEGRAM = setOf(
        "org.telegram.messenger", "org.telegram.messenger.web",
        "org.thunderdog.challegram", "org.telegram.plus"
    )
    private val BROWSERS = setOf(
        "com.android.chrome", "org.mozilla.firefox", "com.sec.android.app.sbrowser",
        "com.microsoft.emmx", "com.opera.browser", "com.brave.browser",
        "com.duckduckgo.mobile.android"
    )

    /** Only these apps are ever scanned, which keeps the phone fast. */
    val watched: Set<String> = YOUTUBE + INSTAGRAM + FACEBOOK + SNAPCHAT + TWITTER + TELEGRAM + BROWSERS

    private val adultWords = listOf(
        "porn", "xvideos", "xnxx", "xhamster", "redtube", "youporn", "xxx",
        "hentai", "brazzers", "chaturbate", "stripchat", "onlyfans", "nsfw",
        "tgstat", "x", "et.tgstat", "ebony", "thick", "ass", "tits"
    )

    /** One on-screen element, with text already lowercased. */
    class Info(
        val id: String,
        val text: String,
        val desc: String,
        val cls: String,
        val hint: String,
        val selected: Boolean,
        val focused: Boolean
    )

    /** Returns the name of the blocked thing, or null if the screen is fine. */
    fun detect(
        pkg: String, n: List<Info>, on: Set<String>,
        extraWords: Collection<String> = emptyList(), tapped: Boolean = false
    ): String? {

        if (pkg in YOUTUBE && "yt_shorts" in on &&
            n.any { it.id.contains("reel_recycler") || it.id.contains("reel_player_page_container") }
        ) return "YouTube Shorts"

        if (pkg in INSTAGRAM) {
            if ("ig_search" in on && n.any {
                    it.id.contains("action_bar_search_edit_text") ||
                        (it.selected && it.desc.contains("search and explore"))
                }
            ) return "Instagram search"
        }

        if (pkg in FACEBOOK && "reels" in on &&
            n.any { it.selected && (it.desc.startsWith("reels") || it.text == "reels") }
        ) return "Facebook Reels"

        if (pkg in SNAPCHAT && "snap_stories" in on &&
            n.any { it.cls.endsWith("TextView") && it.text == "stories" }
        ) return "Snapchat Stories"

        // X (Twitter): the search screen (box, suggestions, results)
        if (pkg in TWITTER && "x_search" in on &&
            n.any {
                it.id.contains("searchquery", ignoreCase = true) ||
                        it.desc == "clear search" ||
                        it.text.startsWith("search for ") ||
                        (it.cls.endsWith("EditText") && (it.hint.contains("search") || it.desc.contains("search")))
            }
        ) return "X search"

        if (pkg in TELEGRAM && "tg_search" in on &&
            n.any {
                it.cls.endsWith("EditText") && it.focused &&
                        (it.hint.contains("search") || it.desc.contains("search") || it.text.contains("search"))
            }
        ) return "Telegram search"

        if (pkg in BROWSERS && "adult" in on) {
            val bars = n.filter { (it.id.contains("url") || it.id.contains("location_bar")) && it.text.isNotEmpty() }
            val words = adultWords + extraWords
            if (bars.any { b -> words.any { w -> b.text.contains(w) } }) return "blocked keyword"
        }
        return null
    }
}
