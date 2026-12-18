package com.tandem.mobile.ui

import com.google.gson.Gson
import com.google.gson.JsonParser
import com.tandem.mobile.data.GoalCreate
import com.tandem.mobile.data.GoalDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoalPayloadTest {
    @Test fun creationIncludesSelectedProgressMode() {
        val request = GoalCreate("Read", null, "Study", "CUSTOM", null, progressMode = "MILESTONES")
        val json = JsonParser.parseString(Gson().toJson(request)).asJsonObject
        assertEquals("MILESTONES", json.get("progressMode").asString)
        assertEquals("MANUAL", GoalCreate("Read", null, "Study", "CUSTOM", null).progressMode)
    }

    @Test fun responsePreservesKnownAndMissingModes() {
        val json = """{"id":1,"title":"Read","progressMode":"MILESTONES"}"""
        assertEquals("MILESTONES", Gson().fromJson(json, GoalDto::class.java).progressMode)
        assertNull(Gson().fromJson("""{"id":1,"title":"Read"}""", GoalDto::class.java).progressMode)
    }
}
