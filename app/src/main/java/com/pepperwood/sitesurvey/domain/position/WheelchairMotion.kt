package com.pepperwood.sitesurvey.domain.position

import kotlin.math.cos
import kotlin.math.sin

/**
 * The surveyor uses a wheelchair, so distance does not come from a step detector.
 * Wheelchair mode is the default. Walking step PDR is a separate optional model.
 */
enum class Mobility { WHEELCHAIR, WALK }

data class ImuMotion(
    val moving: Boolean,
    val headingRad: Double?,
)

data class SpeedPrior(
    val minMps: Double = 0.5,
    val maxMps: Double = 1.2,
    val learnedMps: Double? = null,
) {
    fun metresPerSecond(): Double = (learnedMps ?: ((minMps + maxMps) / 2.0)).coerceIn(minMps, maxMps)
}

/** IMU moving/still plus rotation-vector heading. No step length. */
interface MotionModel {
    val usesStepDetector: Boolean
    fun propagate(
        particles: List<Particle>,
        motion: ImuMotion,
        speed: SpeedPrior,
        dtSec: Double,
    ): List<Particle>
}

fun motionModel(wheelchair: Boolean): MotionModel =
    if (wheelchair) WheelchairMotion else WalkerStepMotion

/**
 * Speed between two position fixes, clamped to the wheelchair prior.
 * A non-positive interval keeps the previous learned speed, or the middle of the prior.
 */
fun learnSpeed(distanceM: Double, dtSec: Double, previous: SpeedPrior = SpeedPrior()): SpeedPrior {
    if (dtSec <= 0.0 || !distanceM.isFinite()) return previous
    val raw = (distanceM / dtSec).coerceIn(previous.minMps, previous.maxMps)
    return previous.copy(learnedMps = raw)
}

object WheelchairMotion : MotionModel {
    override val usesStepDetector: Boolean = false

    override fun propagate(
        particles: List<Particle>,
        motion: ImuMotion,
        speed: SpeedPrior,
        dtSec: Double,
    ): List<Particle> {
        if (!motion.moving || dtSec <= 0.0) return particles
        val heading = motion.headingRad ?: return particles
        val step = speed.metresPerSecond() * dtSec
        val dx = step * cos(heading)
        val dy = step * sin(heading)
        return particles.map { it.copy(x = it.x + dx, y = it.y + dy) }
    }
}

/**
 * Optional mode for someone walking. Distance comes from a step event, not from the IMU moving flag.
 * Wheelchair mode never calls [onStep].
 */
object WalkerStepMotion : MotionModel {
    override val usesStepDetector: Boolean = true

    override fun propagate(
        particles: List<Particle>,
        motion: ImuMotion,
        speed: SpeedPrior,
        dtSec: Double,
    ): List<Particle> = particles

    fun onStep(particles: List<Particle>, stepLengthM: Double, headingRad: Double): List<Particle> {
        val dx = stepLengthM * cos(headingRad)
        val dy = stepLengthM * sin(headingRad)
        return particles.map { it.copy(x = it.x + dx, y = it.y + dy) }
    }
}
