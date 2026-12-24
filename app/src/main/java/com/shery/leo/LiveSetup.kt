package com.shery.leo

import org.json.JSONArray
import org.json.JSONObject

/** The first message of a Gemini Live session, built from plain values so it can be tested. */
object LiveSetup {
    /**
     * [dropped] lists fields the server did not know: (path to the parent, field name). They are removed, so the session
     * can still start on an API that is older or newer than expected. [resumeHandle] rejoins an earlier session.
     */
    fun build(
        model: String,
        voice: String,
        systemPrompt: String,
        declarations: JSONArray,
        resumeHandle: String?,
        dropped: Collection<Pair<List<String>, String>>,
    ): JSONObject {
        val voiceConfig = JSONObject().put(
            "voiceConfig",
            JSONObject().put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice)),
        )
        val setup = JSONObject().put("model", "models/$model")
        setup.put(
            "generationConfig",
            JSONObject()
                .put("responseModalities", JSONArray().put("AUDIO"))
                .put("speechConfig", voiceConfig),
        )
        setup.put(
            "systemInstruction",
            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemPrompt))),
        )
        setup.put("tools", JSONArray().put(JSONObject().put("functionDeclarations", declarations)))
        val resumption = JSONObject()
        if (resumeHandle != null) resumption.put("handle", resumeHandle)
        setup.put("sessionResumption", resumption)
        setup.put("contextWindowCompression", JSONObject().put("slidingWindow", JSONObject()))
        setup.put("inputAudioTranscription", JSONObject())
        setup.put("outputAudioTranscription", JSONObject())
        for ((path, name) in dropped) {
            var node: JSONObject? = setup
            for (step in path) node = node?.optJSONObject(step)
            node?.remove(name)
        }
        return JSONObject().put("setup", setup)
    }
}
