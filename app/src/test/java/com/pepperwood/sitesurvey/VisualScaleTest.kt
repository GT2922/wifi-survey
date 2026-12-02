package com.pepperwood.sitesurvey

import com.pepperwood.sitesurvey.ui.components.initialsOf
import com.pepperwood.sitesurvey.ui.components.rssiFraction
import com.pepperwood.sitesurvey.ui.components.signalWord
import org.junit.Assert.assertEquals
import org.junit.Test

class VisualScaleTest {
    @Test
    fun rssiGaugeRunsFromEmptyToFull() {
        assertEquals(0f, rssiFraction(-100), 0.001f)
        assertEquals(1f, rssiFraction(-30), 0.001f)
        assertEquals(1f, rssiFraction(-10), 0.001f)
        assertEquals(0f, rssiFraction(-120), 0.001f)
    }

    @Test
    fun signalWordsMatchTheSurveyBands() {
        assertEquals("Strong", signalWord(-55))
        assertEquals("Fair", signalWord(-70))
        assertEquals("Weak", signalWord(-80))
    }

    @Test
    fun avatarsKeepTheApNumber() {
        assertEquals("MD1", initialsOf("MDRAP1"))
        assertEquals("MD", initialsOf("MDROAP").take(2))
    }
}
