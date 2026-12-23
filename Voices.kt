package com.shery.leo

data class LeoVoice(val name: String, val female: Boolean, val style: String)

/** Gemini's 30 prebuilt voices. Google does not publish genders; this is how they sound. */
val RIYA_VOICES = listOf(
    LeoVoice("Aoede", true, "Breezy"),
    LeoVoice("Leda", true, "Youthful"),
    LeoVoice("Sulafat", true, "Warm"),
    LeoVoice("Kore", true, "Firm"),
    LeoVoice("Zephyr", true, "Bright"),
    LeoVoice("Callirrhoe", true, "Easy-going"),
    LeoVoice("Autonoe", true, "Bright"),
    LeoVoice("Despina", true, "Smooth"),
    LeoVoice("Erinome", true, "Clear"),
    LeoVoice("Laomedeia", true, "Upbeat"),
    LeoVoice("Achernar", true, "Soft"),
    LeoVoice("Gacrux", true, "Mature"),
    LeoVoice("Pulcherrima", true, "Forward"),
    LeoVoice("Vindemiatrix", true, "Gentle"),
    LeoVoice("Puck", false, "Upbeat"),
    LeoVoice("Charon", false, "Informative"),
    LeoVoice("Fenrir", false, "Excitable"),
    LeoVoice("Orus", false, "Firm"),
    LeoVoice("Enceladus", false, "Breathy"),
    LeoVoice("Iapetus", false, "Clear"),
    LeoVoice("Umbriel", false, "Easy-going"),
    LeoVoice("Algieba", false, "Smooth"),
    LeoVoice("Algenib", false, "Gravelly"),
    LeoVoice("Rasalgethi", false, "Informative"),
    LeoVoice("Alnilam", false, "Firm"),
    LeoVoice("Schedar", false, "Even"),
    LeoVoice("Achird", false, "Friendly"),
    LeoVoice("Zubenelgenubi", false, "Casual"),
    LeoVoice("Sadachbia", false, "Lively"),
    LeoVoice("Sadaltager", false, "Knowledgeable"),
)
