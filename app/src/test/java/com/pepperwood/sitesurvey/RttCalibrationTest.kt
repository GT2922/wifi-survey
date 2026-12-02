package com.pepperwood.sitesurvey

import com.pepperwood.sitesurvey.domain.model.KnownAp
import com.pepperwood.sitesurvey.domain.model.groupReadings
import com.pepperwood.sitesurvey.domain.model.parseReadings
import com.pepperwood.sitesurvey.domain.position.ApAnchor
import com.pepperwood.sitesurvey.domain.position.FilterMeasurement
import com.pepperwood.sitesurvey.domain.position.Particle
import com.pepperwood.sitesurvey.domain.position.ParticleFilter
import com.pepperwood.sitesurvey.domain.position.RttBurstReport
import com.pepperwood.sitesurvey.domain.position.RttCalibration
import com.pepperwood.sitesurvey.domain.position.RttCapture
import com.pepperwood.sitesurvey.domain.position.rttFilterMeasurement
import com.pepperwood.sitesurvey.domain.position.slantRangeM
import com.pepperwood.sitesurvey.domain.registry.ApRegistryParser
import com.pepperwood.sitesurvey.domain.sample.SampleSurvey
import com.pepperwood.sitesurvey.domain.wifi.bandOfMhz
import com.pepperwood.sitesurvey.domain.wifi.channelOfMhz
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

class RttCalibrationTest {
    private val mdrAp1 = "60:32:b1:37:0f:bb"

    @Test
    fun underAp_slantIsHeightDifference() {
        val slant = RttCalibration.trueSlantFromHorizontal(
            horizontalM = 0.0,
            apZM = 2.4,
            phoneHeightM = 1.0,
        )
        assertEquals(1.4, slant, 1e-9)
    }

    @Test
    fun fiveMetresHorizontal_slantMatchesFieldGeometry() {
        val slant = RttCalibration.trueSlantFromHorizontal(5.0, apZM = 2.4, phoneHeightM = 1.0)
        assertEquals(hypot(5.0, 1.4), slant, 1e-9)
        assertEquals(5.2, slant, 0.02)
        assertTrue(abs(slant - 5.0) > 0.15)
    }

    @Test
    fun phoneHeight_changesSlant() {
        val lower = RttCalibration.trueSlantFromHorizontal(5.0, 2.4, phoneHeightM = 1.0)
        val higher = RttCalibration.trueSlantFromHorizontal(5.0, 2.4, phoneHeightM = 1.5)
        assertTrue(higher < lower)
    }

    @Test
    fun planTap_usesThreeDimensions() {
        val slant = RttCalibration.trueSlantFromPlan(
            phoneX = 5.0,
            phoneY = 0.0,
            phoneZ = 1.0,
            apX = 0.0,
            apY = 0.0,
            apZ = 2.4,
        )
        assertEquals(hypot(5.0, 1.4), slant, 1e-9)
    }

    @Test
    fun prior_correctsTheUnderApReading() {
        val prior = RttCalibration.prior()
        assertEquals(1.0, prior.a, 0.0)
        assertEquals(-2.4, prior.bM, 0.0)
        assertEquals(1.41, prior.apply(3.81), 0.001)
        assertEquals(1.4, RttCalibration.trueSlantFromHorizontal(0.0, 2.4, 1.0), 0.001)
    }

    @Test
    fun twoCaptures_fitTheVerifiedMdrAp1Line() {
        val underTrue = RttCalibration.trueSlantFromHorizontal(0.0, 2.4, 1.0)
        val farTrue = RttCalibration.trueSlantFromHorizontal(5.0, 2.4, 1.0)
        val fit = RttCalibration.fit(
            listOf(
                RttCapture(3.81, underTrue, 0.10, successes = 8),
                RttCapture(8.69, farTrue, 0.11, successes = 8),
            ),
        )
        assertTrue(!fit.fromPrior)
        assertEquals(2, fit.captureCount)
        assertEquals(underTrue, fit.apply(3.81), 1e-6)
        assertEquals(farTrue, fit.apply(8.69), 1e-6)
        assertTrue(fit.a < 1.0)
        assertTrue(fit.bM > RttCalibration.PRIOR_B_M)
    }

    @Test
    fun oneCapture_keepsThePrior() {
        val fit = RttCalibration.fit(listOf(RttCapture(3.81, 1.4, 0.10, successes = 8)))
        assertTrue(fit.fromPrior)
        assertEquals(RttCalibration.PRIOR_A, fit.a, 0.0)
        assertEquals(RttCalibration.PRIOR_B_M, fit.bM, 0.0)
    }

    @Test
    fun gate_matchesBurstOfEight() {
        assertTrue(RttCalibration.burstAccepted(8, 0.10))
        assertTrue(RttCalibration.burstAccepted(4, 1.0))
        assertTrue(!RttCalibration.burstAccepted(3, 0.10))
        assertTrue(!RttCalibration.burstAccepted(8, 1.01))
        assertTrue(!RttCalibration.burstAccepted(8, null))
    }

    @Test
    fun gatedOutCapture_doesNotMoveTheFit() {
        val fit = RttCalibration.fit(
            listOf(
                RttCapture(3.81, 1.4, stdDevM = 2.5, successes = 8),
                RttCapture(8.69, 5.19, stdDevM = 0.11, successes = 2),
            ),
        )
        assertTrue(fit.fromPrior)
    }

    @Test
    fun filter_takesEveryMcResponderThatPassesTheGate() {
        val accepted = rttFilterMeasurement(
            RttBurstReport(mdrAp1, mcResponder = true, meanM = 3.81, stdDevM = 0.10, successes = 8, oneSided = false),
            model = null,
        )
        assertNotNull(accepted)
        assertEquals(1.41, accepted!!.distanceM, 0.001)
        assertEquals(RttCalibration.PRIOR_SIGMA_FLOOR_M, accepted.sigmaM, 0.0)

        assertNull(
            rttFilterMeasurement(
                RttBurstReport("60:32:b1:37:0f:ba", mcResponder = false, meanM = 3.0, stdDevM = 0.1, successes = 8, oneSided = false),
                null,
            ),
        )
        assertNull(
            rttFilterMeasurement(
                RttBurstReport(mdrAp1, mcResponder = true, meanM = 3.81, stdDevM = 1.4, successes = 8, oneSided = false),
                null,
            ),
        )
        assertNull(
            rttFilterMeasurement(
                RttBurstReport(mdrAp1, mcResponder = true, meanM = 9.0, stdDevM = 0.2, successes = 8, oneSided = true),
                null,
            ),
        )
    }

    @Test
    fun particleUpdate_prefersTheThreeDimensionalSlant() {
        val anchor = ApAnchor("MDRAP1", mdrAp1, x = 0.0, y = 0.0, z = 2.4)
        val truth = RttCalibration.trueSlantFromPlan(5.0, 0.0, 1.0, 0.0, 0.0, 2.4)
        val filter = ParticleFilter(
            listOf(
                Particle(5.0, 0.0, 1.0, 1.0),
                Particle(truth, 0.0, 1.0, 1.0),
            ),
        )
        filter.update(
            listOf(FilterMeasurement.Rtt(mdrAp1, distanceM = truth, sigmaM = 0.4)),
            mapOf(mdrAp1 to anchor),
        )
        val atPhone = filter.particles.first { it.x == 5.0 }
        val asIfFlat = filter.particles.first { it.x == truth }
        assertTrue(atPhone.weight > asIfFlat.weight)
        assertEquals(truth, slantRangeM(5.0, 0.0, 1.0, anchor), 1e-9)
        assertTrue(abs(slantRangeM(5.0, 0.0, 1.0, anchor) - 5.0) > 0.1)
    }
}

class RegistryAndScanTest {
    @Test
    fun seed_matchesOwnerHeightsAliasAndFieldRadios() {
        val file = listOf(File("src/main/assets/ap_registry.json"), File("app/src/main/assets/ap_registry.json"))
            .first { it.isFile }
        val doc = ApRegistryParser.parse(file.readText())
        val byName = doc.accessPoints.associateBy { it.name }
        assertEquals(2.4, byName.getValue("MDRAP1").zM, 0.001)
        assertEquals(2.4, byName.getValue("MDRAP2").zM, 0.001)
        assertEquals(2.4, byName.getValue("MDRAP3").zM, 0.001)
        assertEquals(1.7, byName.getValue("MDROAP1").zM, 0.001)
        assertEquals("ceiling", byName.getValue("MDRAP1").mount)
        assertEquals("wall", byName.getValue("MDROAP1").mount)
        assertEquals(listOf("66:32:b1:37:0f:cf"), byName.getValue("MDRAP3").aliasBssids)
        assertTrue(byName.getValue("MDRAP2").positionConfirmed)
        assertTrue(byName.getValue("MDRAP2").notes.contains("garage door"))
        assertTrue(doc.fieldNotes.contains("60:32:b1:37:0f:bb"))
        val all = doc.accessPoints.flatMap { it.bssids + it.aliasBssids }
        assertEquals(all.size, all.toSet().size)
    }

    @Test
    fun band_comesFromFrequencyEvenWhenSsidSaysOtherwise() {
        assertEquals("5", bandOfMhz(5180).wire)
        assertEquals(36, channelOfMhz(5180))
        assertEquals("2.4", bandOfMhz(2437).wire)
        assertEquals(6, channelOfMhz(2437))
        assertEquals(1, channelOfMhz(5955))
        assertEquals("6", bandOfMhz(5955).wire)
    }

    @Test
    fun aliasAndSample_groupOntoMdrAp3() {
        val known = listOf(
            KnownAp("MDRAP1", setOf("60:32:b1:37:0f:ba", "60:32:b1:37:0f:bb"), emptySet(), true, 1, 2.4, "ceiling"),
            KnownAp("MDRAP2", setOf("60:32:b1:37:0f:a6", "60:32:b1:37:0f:a7"), emptySet(), true, 2, 2.4, "ceiling"),
            KnownAp(
                "MDRAP3",
                setOf("60:32:b1:37:0f:ce", "60:32:b1:37:0f:cf", "66:32:b1:37:0f:cf"),
                setOf("66:32:b1:37:0f:cf"),
                true,
                3,
                2.4,
                "ceiling",
            ),
            KnownAp("MDROAP1", setOf("f6:a7:31:50:17:b6", "f6:a7:31:50:17:b7"), emptySet(), true, 4, 1.7, "wall"),
        )
        val readings = parseReadings(SampleSurvey.rawReadings(), known, SampleSurvey.link())
        val alias = readings.first { it.bssid == "66:32:b1:37:0f:cf" }
        assertEquals("MDRAP3", alias.apName)
        assertTrue(alias.viaAlias)
        assertEquals("5", alias.band)
        assertNull(alias.ssid)
        val groups = groupReadings(readings, known)
        assertEquals(listOf("MDRAP1", "MDRAP2", "MDRAP3", "MDROAP1", "Other networks"), groups.map { it.title })
        assertEquals(3, groups.first { it.apName == "MDRAP3" }.rows.size)
        assertTrue(readings.first { it.bssid == "60:32:b1:37:0f:cf" }.connected)
        assertEquals(390, readings.first { it.connected }.linkMbps)
        assertTrue(readings.all { it.noiseDbm == null })
        assertTrue(readings.first { it.bssid == "60:32:b1:37:0f:bb" }.is80211mcResponder)
        assertTrue(!readings.first { it.bssid == "60:32:b1:37:0f:ba" }.is80211mcResponder)
    }
}
