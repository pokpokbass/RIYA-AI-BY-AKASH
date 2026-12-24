package com.shery.leo

/** Ready prompts for wallpapers and characters made with the user's own Gemini key. All characters are fictional adults. */
object AiArt {
    class Preset(val title: String, val prompt: String)

    private const val WALLPAPER_TAIL =
        " Anime illustration, aesthetic, highly detailed, soft cinematic lighting, vertical phone wallpaper, 9:16, no text, no watermark."
    private const val CHARACTER_TAIL =
        " Anime illustration, centered portrait, highly detailed, soft lighting, plain softly blurred background, no text, no watermark."

    val girls = listOf(
        "Sakura girl" to "a young adult anime woman with long dark hair standing under glowing cherry blossoms at night",
        "Neon cyber girl" to "a young adult anime woman in a neon-lit techwear jacket with headphones in a rainy cyberpunk city",
        "Rainy window" to "a young adult anime woman with a cozy sweater looking out of a rainy window with warm lamp light",
        "Moonlight shrine" to "a young adult anime woman in a traditional kimono at a quiet shrine under a huge moon",
        "Pastel dream" to "a young adult anime woman with pastel pink hair among soft clouds, stars and floating flowers",
        "Gamer girl" to "a young adult anime woman with a headset in a dark room lit by colourful monitors and neon lights",
    )

    val boys = listOf(
        "Hoodie night city" to "a young adult anime man in a hoodie walking in a glowing night city, calm and cool",
        "Samurai moon" to "a young adult anime man in dark samurai clothes on a rooftop under a full moon",
        "Headphones boy" to "a young adult anime man with headphones and messy dark hair on a quiet evening balcony",
        "Cyberpunk boy" to "a young adult anime man with a glowing visor and a neon jacket in a futuristic street",
        "Fantasy prince" to "a young adult anime man in elegant fantasy royal clothes in a moonlit garden",
        "Reading by window" to "a young adult anime man reading a book by a sunny window with soft floating dust and plants",
    )

    fun wallpaper(subject: String): String = subject.trim().trimEnd('.') + "." + WALLPAPER_TAIL
    fun character(subject: String): String = subject.trim().trimEnd('.') + "." + CHARACTER_TAIL
}
