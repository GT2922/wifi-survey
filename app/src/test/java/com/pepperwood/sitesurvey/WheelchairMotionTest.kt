package com.pepperwood.sitesurvey

import com.pepperwood.sitesurvey.domain.position.ImuMotion
import com.pepperwood.sitesurvey.domain.position.Particle
import com.pepperwood.sitesurvey.domain.position.RttCalibration
import com.pepperwood.sitesurvey.domain.position.SpeedPrior
import com.pepperwood.sitesurvey.domain.position.WalkerStepMotion
import com.pepperwood.sitesurvey.domain.position.WheelchairMotion
import com.pepperwood.sitesurvey.domain.position.learnSpeed
import com.pepperwood.sitesurvey.domain.position.motionModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI

class WheelchairMotionTest {
    private val start = listOf(Particle(0.0, 0.0, 0.9, 1.0))

    @Test
    fun defaultPhoneHeight_isSeated() {
        assertEquals(0.8, RttCalibration.DEFAULT_PHONE_HEIGHT_M, 0.0)
    }

    @Test
    fun wheelchairSetting_doesNotUseTheStepDetector() {
        val model = motionModel(wheelchair = true)
        assertFalse(model.usesStepDetector)
        assertTrue(model is WheelchairMotion)
        val stepped = model.propagate(
            start,
            ImuMotion(moving = true, headingRad = 0.0),
            SpeedPrior(learnedMps = 1.0),
            dtSec = 1.0,
        )
        assertEquals(1.0, stepped[0].x, 1e-9)
        assertEquals(0.0, stepped[0].y, 1e-9)
    }

    @Test
    fun stationary_doesNotChangePosition() {
        val stayed = WheelchairMotion.propagate(
            start,
            ImuMotion(moving = false, headingRad = 0.0),
            SpeedPrior(learnedMps = 1.0),
            dtSec = 2.0,
        )
        assertEquals(0.0, stayed[0].x, 0.0)
        assertEquals(0.0, stayed[0].y, 0.0)
    }

    @Test
    fun moving_followsHeadingAtTheLearnedSpeed() {
        val moved = WheelchairMotion.propagate(
            start,
            ImuMotion(moving = true, headingRad = PI / 2.0),
            SpeedPrior(learnedMps = 0.8),
            dtSec = 2.0,
        )
        assertEquals(0.0, moved[0].x, 1e-9)
        assertEquals(1.6, moved[0].y, 1e-9)
    }

    @Test
    fun learnedSpeed_staysInsideThePrior() {
        val slow = learnSpeed(distanceM = 0.2, dtSec = 2.0)
        val fast = learnSpeed(distanceM = 10.0, dtSec = 2.0)
        val mid = learnSpeed(distanceM = 1.6, dtSec = 2.0)
        assertEquals(0.5, slow.metresPerSecond(), 1e-9)
        assertEquals(1.2, fast.metresPerSecond(), 1e-9)
        assertEquals(0.8, mid.metresPerSecond(), 1e-9)
    }

    @Test
    fun walkingMode_isTheOnlyStepModel() {
        val walking = motionModel(wheelchair = false)
        assertTrue(walking.usesStepDetector)
        val untouched = walking.propagate(start, ImuMotion(moving = true, headingRad = 0.0), SpeedPrior(), 1.0)
        assertEquals(0.0, untouched[0].x, 0.0)
        val afterStep = WalkerStepMotion.onStep(start, stepLengthM = 0.7, headingRad = 0.0)
        assertEquals(0.7, afterStep[0].x, 1e-9)
    }
}
