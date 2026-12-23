package com.shery.leo

/** The privacy information shown in the app. docs/PRIVACY_POLICY.md says the same, for a web page. */
object PrivacyText {
    class Block(val title: String, val body: String)

    const val SUMMARY =
        "RIYA has no account, no ads, no analytics and no tracking, and the developer has no server that receives your data. " +
            "Everything RIYA keeps stays on your phone. Information leaves the phone only when a feature that you switch on needs " +
            "an online service that you chose, and only what that feature needs."

    /** Who can receive information, and when. */
    val flows = listOf(
        Block(
            "Gemini (Google)",
            "Used with your own Gemini key for the live voice, speech, pictures and as a backup for chat. It receives what you say " +
                "in a call (as audio), your typed messages, picture descriptions, and whatever RIYA adds so she can answer: " +
                "the results of phone actions (for example what a tool read from the screen), and the things she remembers about you.",
        ),
        Block(
            "Groq",
            "Used with your own Groq keys for typed chat, for writing your spoken sentences down (Groq voice engine), and for web research. " +
                "It receives the same kind of text as Gemini does. Nothing is sent to it if you have no Groq key.",
        ),
        Block(
            "Hand tracking model download",
            "Once, when you ask for it, RIYA downloads a model file from Google's MediaPipe storage. Nothing about you is sent; " +
                "the camera pictures are looked at on the phone and are not recorded.",
        ),
        Block(
            "Web addresses you set yourself",
            "If you set a webhook for Guard alerts, RIYA sends the alert (and a picture if you allow it) to that address. " +
                "That server is yours; the developer does not see it.",
        ),
        Block(
            "People you set up",
            "The secretary replies to WhatsApp messages and calls only for the contacts you choose. Guard alerts go to the number you enter " +
                "as an SMS or a call. To write a reply, the secretary sends the message it is answering to Gemini or Groq.",
        ),
    )

    /** What is stored on the phone. */
    val stored = listOf(
        Block("API keys, chats, memory, secretary log, intruder pictures, face data", "Locked with Android's secure storage (Keystore) on this phone only."),
        Block("Settings, usage counts, wallpapers and characters you added", "On this phone only. Usage counts are plain numbers per day."),
        Block("Activity log", "Kept in memory only, the newest 500 lines. Gone when RIYA is closed. It never holds keys, typed text or screen text."),
        Block("Backups", "A file that you create and keep. It contains your keys and is locked with your passphrase."),
    )

    val never = listOf(
        "No analytics, crash reporting, advertising or tracking code.",
        "No account, no sign-in, no advertising ID, no location.",
        "Passwords typed into other apps are never read or sent.",
        "The camera and microphone are used only while a visible notification is shown (a call, Guard mode or hand control).",
        "Pictures of your face stay on the phone; the face check works without internet.",
    )

    class Permission(val name: String, val why: String)

    val permissions = listOf(
        Permission("Microphone", "To hear you in a call."),
        Permission("Camera", "For Guard mode, the face lock and hand tracking."),
        Permission("Contacts", "To find the person when you say \"call Ali\"."),
        Permission("Phone and SMS", "For the secretary to reject a call and send an SMS, and for Guard alerts."),
        Permission("Notification access", "So the secretary can see WhatsApp messages and reply to the contacts you chose."),
        Permission("Accessibility", "To read the screen, tap, type and scroll for you, to lock other apps you choose, and to open apps."),
        Permission("Display over other apps", "For the floating call button and character."),
        Permission("All files access", "To find a file you ask for and send it on WhatsApp."),
        Permission("Unrestricted battery", "So a call keeps running with the screen off."),
    )
}
