package com.shery.leo

import org.json.JSONObject

/**
 * Plain phone commands that need no internet and no AI model: open an app, read the screen,
 * back/home, scroll, torch, lock, time. Understands English and Roman Urdu/Hindi. Anything with
 * more than one step ("YouTube kholo aur song chalao") is left to the assistant.
 */
object OfflineCommands {
    private val FILLER = Regex("""\b(please|plz|zara|jaldi|mujhe|mera|meri|leo|hey|ok|okay|yaar|yar|bhai|ji|the|my)\b""")
    private val MORE = Regex(
        """\b(and|then|aur|phir|fir|karke|kar ke|ke baad|search|play|message|msg|type|write|click|tap|dhoond\w*|talash|chal[ae]\w*|laga\w*|bhej\w*|likh\w*|video|song|gana|gaana|reel|chat|call)\b|;""",
    )
    private val OPEN_EN = Regex("""^(?:open|launch|start)\s+(.+?)(?:\s+app)?$""")
    private val OPEN_UR = Regex(
        """^(.+?)(?:\s+(?:app|ko|ka))*\s+(?:kholo|khol\s*do|khol\s*de|khol\s*dena|kholna|khulao|open\s*karo|open\s*kar\s*do|open\s*kar\s*de|open\s*kro|chalu\s*karo)$""",
    )
    private val READ = Regex("""^(?:screen\s+(?:padho|padh\s*do|read\s*karo|read\s*kar\s*do|par\s+kya\s+(?:likha|hai)(?:\s+hai)?)|read\s+(?:the\s+)?screen|what\s*(?:'?s|\s+is)\s+on\s+(?:the\s+|my\s+)?screen)$""")
    private val BACK = Regex("""^(?:(?:back|peeche|wapas)\s+(?:jao|jaao|karo|chalo)|go\s+back)$""")
    private val HOME = Regex("""^(?:(?:home|ghar)\s+(?:jao|jaao|chalo|par\s+jao)|go\s+home)$""")
    private val DOWN = Regex("""^(?:scroll\s+down|(?:neeche|niche)\s+scroll\s+karo|(?:neeche|niche)\s+karo|scroll\s+karo)$""")
    private val UP = Regex("""^(?:scroll\s+up|(?:upar|oopar)\s+scroll\s+karo|(?:upar|oopar)\s+karo)$""")
    private val TORCH_ON = Regex("""^(?:torch|flashlight|light)\s+(?:on|chalu|jalao)(?:\s+karo)?$""")
    private val TORCH_OFF = Regex("""^(?:torch|flashlight|light)\s+(?:off|band|bujhao)(?:\s+karo)?$""")
    private val LOCK = Regex("""^(?:lock\s+(?:the\s+)?(?:phone|screen|mobile)|(?:phone|screen|mobile)\s+lock\s*(?:karo|kar\s*do)?)$""")
    private val TIME = Regex("""^(?:what\s+(?:is\s+the\s+)?time(?:\s+is\s+it)?|time\s+(?:kya|kia)\s+(?:hai|hua)|kitne\s+baje\s+hain?)$""")

    private fun clean(text: String): String = text.lowercase()
        .replace(Regex("""[.!?,"'\u201C\u201D]"""), " ")
        .replace(FILLER, " ")
        .replace(Regex("""\s+"""), " ")
        .trim()

    /** The app named by a plain "open X" request, or null. */
    fun parseOpenApp(text: String): String? {
        val t = clean(text)
        if (t.isEmpty() || MORE.containsMatchIn(t)) return null
        val m = OPEN_EN.find(t) ?: OPEN_UR.find(t) ?: return null
        val name = m.groupValues[1].replace(Regex("""\s+(?:app|ko|ka)$"""), "").trim()
        if (name.isEmpty() || name.split(" ").size > 3) return null
        return name
    }

    /** Runs a matching command and returns what to show, or null when nothing matched. */
    fun tryRun(text: String, tools: PhoneTools): String? {
        val t = clean(text)
        if (t.isEmpty()) return null

        parseOpenApp(text)?.let { app ->
            val r = tools.execute("open_app", JSONObject().put("name", app))
            // A plain "not found" is left to the assistant (it may know the app by another name).
            return if (r.ok || r.message.contains("not allowed the app")) r.message else null
        }
        if (READ.matches(t)) {
            val r = tools.execute("read_screen", JSONObject())
            return if (r.ok) "The screen says:\n" + r.message else r.message
        }
        if (BACK.matches(t)) return tools.execute("press_button", JSONObject().put("button", "back")).message
        if (HOME.matches(t)) return tools.execute("press_button", JSONObject().put("button", "home")).message
        if (LOCK.matches(t)) return tools.execute("press_button", JSONObject().put("button", "lock")).message
        if (DOWN.matches(t)) return tools.execute("scroll_screen", JSONObject().put("direction", "down")).message
        if (UP.matches(t)) return tools.execute("scroll_screen", JSONObject().put("direction", "up")).message
        if (TORCH_ON.matches(t)) return tools.execute("torch", JSONObject().put("on", true)).message
        if (TORCH_OFF.matches(t)) return tools.execute("torch", JSONObject().put("on", false)).message
        if (TIME.matches(t)) return tools.execute("get_time", JSONObject()).message
        return null
    }
}
