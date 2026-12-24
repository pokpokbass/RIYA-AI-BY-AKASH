package com.shery.leo

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSetupTest {
    private val tools = JSONArray().put(JSONObject().put("name", "get_time"))

    private fun build(handle: String? = null, dropped: List<Pair<List<String>, String>> = emptyList()) =
        LiveSetup.build("gemini-live-x", "Kore", "Be brief.", tools, handle, dropped).getJSONObject("setup")

    @Test fun theBasicsAreThere() {
        val s = build()
        assertEquals("models/gemini-live-x", s.getString("model"))
        assertEquals("AUDIO", s.getJSONObject("generationConfig").getJSONArray("responseModalities").getString(0))
        assertEquals(
            "Kore",
            s.getJSONObject("generationConfig").getJSONObject("speechConfig").getJSONObject("voiceConfig")
                .getJSONObject("prebuiltVoiceConfig").getString("voiceName"),
        )
        assertEquals("Be brief.", s.getJSONObject("systemInstruction").getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("get_time", s.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations").getJSONObject(0).getString("name"))
        assertTrue(s.has("inputAudioTranscription"))
        assertTrue(s.has("outputAudioTranscription"))
        assertTrue(s.getJSONObject("contextWindowCompression").has("slidingWindow"))
    }

    @Test fun resumptionIsEmptyFirstAndCarriesTheHandleWhenRejoining() {
        assertFalse(build().getJSONObject("sessionResumption").has("handle"))
        assertEquals("abc123", build(handle = "abc123").getJSONObject("sessionResumption").getString("handle"))
    }

    @Test fun fieldsTheServerDidNotKnowAreRemoved() {
        val s = build(dropped = listOf(emptyList<String>() to "contextWindowCompression", listOf("generationConfig") to "speechConfig"))
        assertFalse(s.has("contextWindowCompression"))
        assertFalse(s.getJSONObject("generationConfig").has("speechConfig"))
        assertTrue(s.has("sessionResumption"))
    }
}
