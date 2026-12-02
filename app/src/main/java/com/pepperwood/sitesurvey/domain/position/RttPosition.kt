package com.pepperwood.sitesurvey.domain.position

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Per-BSSID range model: range_true = a * range_meas + b.
 * The prior is a = 1, b = -2.4 m, from the verified MDRAP1 5 GHz radio
 * (60:32:b1:37:0f:bb), which reads about 2.4 m long under the AP.
 * Two or more gated captures replace the prior with a least-squares fit.
 */
data class RangeAffine(
    val a: Double,
    val bM: Double,
    val captureCount: Int,
    val fromPrior: Boolean,
) {
    fun apply(measuredM: Double): Double = a * measuredM + bM
}

data class RttCapture(
    val measuredM: Double,
    val trueSlantM: Double,
    val stdDevM: Double,
    val successes: Int,
)

data class ApAnchor(
    val name: String,
    val bssid: String,
    val x: Double,
    val y: Double,
    val z: Double,
)

data class Particle(
    val x: Double,
    val y: Double,
    val z: Double,
    val weight: Double,
)

data class RttBurstReport(
    val bssid: String,
    val mcResponder: Boolean,
    val meanM: Double,
    val stdDevM: Double?,
    val successes: Int,
    val oneSided: Boolean,
)

sealed interface FilterMeasurement {
    data class Rtt(
        val bssid: String,
        val distanceM: Double,
        val sigmaM: Double,
    ) : FilterMeasurement

    data class Gps(
        val lat: Double,
        val lon: Double,
        val sigmaM: Double,
    ) : FilterMeasurement

    /** GPS already projected into the floor-plan metre frame. */
    data class PlanGps(
        val x: Double,
        val y: Double,
        val sigmaM: Double,
    ) : FilterMeasurement
}

data class FilterEstimate(
    val x: Double,
    val y: Double,
    val z: Double,
    val sigmaM: Double,
)

object RttCalibration {
    const val PRIOR_A = 1.0
    const val PRIOR_B_M = -2.4
    const val MIN_SUCCESSES_IN_BURST = 4
    const val MAX_STDDEV_M = 1.0
    const val DEFAULT_PHONE_HEIGHT_M = 0.8
    const val PRIOR_SIGMA_FLOOR_M = 1.5
    const val FITTED_SIGMA_FLOOR_M = 0.4

    fun prior(): RangeAffine = RangeAffine(PRIOR_A, PRIOR_B_M, captureCount = 0, fromPrior = true)

    /** Reject a burst with fewer than 4 successes out of 8, or a stddev above 1 m. */
    fun burstAccepted(successes: Int, stdDevM: Double?): Boolean {
        if (successes < MIN_SUCCESSES_IN_BURST) return false
        val sd = stdDevM ?: return false
        return sd.isFinite() && sd >= 0.0 && sd <= MAX_STDDEV_M
    }

    /** 3D distance. Horizontal range alone is not the measurement. */
    fun slantM(dx: Double, dy: Double, dz: Double): Double = hypot(hypot(dx, dy), dz)

    fun trueSlantFromPlan(
        phoneX: Double,
        phoneY: Double,
        phoneZ: Double,
        apX: Double,
        apY: Double,
        apZ: Double,
    ): Double = slantM(phoneX - apX, phoneY - apY, phoneZ - apZ)

    fun trueSlantFromHorizontal(horizontalM: Double, apZM: Double, phoneHeightM: Double): Double =
        slantM(horizontalM, 0.0, phoneHeightM - apZM)

    fun fit(captures: List<RttCapture>): RangeAffine {
        val usable = captures.filter { burstAccepted(it.successes, it.stdDevM) && it.measuredM.isFinite() && it.trueSlantM.isFinite() }
        if (usable.size < 2) return prior().copy(captureCount = usable.size)
        val n = usable.size.toDouble()
        val meanX = usable.sumOf { it.measuredM } / n
        val meanY = usable.sumOf { it.trueSlantM } / n
        var sxx = 0.0
        var sxy = 0.0
        for (capture in usable) {
            val dx = capture.measuredM - meanX
            sxx += dx * dx
            sxy += dx * (capture.trueSlantM - meanY)
        }
        if (sxx < 1e-6) {
            return RangeAffine(PRIOR_A, meanY - PRIOR_A * meanX, usable.size, fromPrior = false)
        }
        val a = sxy / sxx
        val b = meanY - a * meanX
        return RangeAffine(a, b, usable.size, fromPrior = false)
    }

    fun sigmaM(stdDevM: Double, model: RangeAffine): Double {
        val scaled = abs(model.a) * stdDevM.coerceAtLeast(0.0)
        val floor = if (model.fromPrior) PRIOR_SIGMA_FLOOR_M else FITTED_SIGMA_FLOOR_M
        return maxOf(scaled, floor)
    }
}

/**
 * Every 802.11mc responder is a filter input once its burst passes the gate.
 * One-sided ranges and non-responders are not. The distance is the affine
 * correction of the measured mean; the sigma is not the raw 10 cm FTM stddev
 * while the model is still the prior.
 */
fun rttFilterMeasurement(report: RttBurstReport, model: RangeAffine?): FilterMeasurement.Rtt? {
    if (!report.mcResponder || report.oneSided) return null
    if (!RttCalibration.burstAccepted(report.successes, report.stdDevM)) return null
    val used = model ?: RttCalibration.prior()
    val stdDev = report.stdDevM ?: return null
    return FilterMeasurement.Rtt(
        bssid = report.bssid,
        distanceM = used.apply(report.meanM),
        sigmaM = RttCalibration.sigmaM(stdDev, used),
    )
}

fun slantRangeM(x: Double, y: Double, z: Double, anchor: ApAnchor): Double =
    RttCalibration.slantM(x - anchor.x, y - anchor.y, z - anchor.z)

fun gaussianLogLikelihood(predicted: Double, measured: Double, sigma: Double): Double {
    val safeSigma = sigma.coerceAtLeast(1e-3)
    val delta = (predicted - measured) / safeSigma
    return -0.5 * delta * delta - ln(safeSigma)
}

/**
 * Importance update. Predicted range is the 3D slant from the particle to the
 * AP, including AP z and the particle's phone height. GPS is carried on the
 * type and does not move particles until the paddock frame exists.
 */
class ParticleFilter(initial: List<Particle>) {
    var particles: List<Particle> = normalize(initial)
        private set

    fun update(measurements: List<FilterMeasurement>, anchors: Map<String, ApAnchor>) {
        val ranges = measurements.filterIsInstance<FilterMeasurement.Rtt>()
        val gpsFixes = measurements.filterIsInstance<FilterMeasurement.PlanGps>()
        if ((ranges.isEmpty() && gpsFixes.isEmpty()) || particles.isEmpty()) return
        val logged = particles.map { particle ->
            var logWeight = ln(particle.weight.coerceAtLeast(1e-300))
            for (range in ranges) {
                val anchor = anchors[range.bssid] ?: continue
                val predicted = slantRangeM(particle.x, particle.y, particle.z, anchor)
                logWeight += gaussianLogLikelihood(predicted, range.distanceM, range.sigmaM)
            }
            for (gps in gpsFixes) {
                val horizontal = hypot(particle.x - gps.x, particle.y - gps.y)
                logWeight += gaussianLogLikelihood(horizontal, 0.0, gps.sigmaM)
            }
            logWeight
        }
        val maxLog = logged.maxOrNull() ?: return
        val weights = logged.map { exp(it - maxLog) }
        val sum = weights.sum().coerceAtLeast(1e-300)
        particles = particles.zip(weights).map { (particle, weight) ->
            particle.copy(weight = weight / sum)
        }
    }

    fun estimate(): FilterEstimate? {
        if (particles.isEmpty()) return null
        val x = particles.sumOf { it.x * it.weight }
        val y = particles.sumOf { it.y * it.weight }
        val z = particles.sumOf { it.z * it.weight }
        val variance = particles.sumOf { particle ->
            val dx = particle.x - x
            val dy = particle.y - y
            particle.weight * (dx * dx + dy * dy)
        }
        return FilterEstimate(x, y, z, sqrt(variance.coerceAtLeast(0.0)))
    }

    private fun normalize(source: List<Particle>): List<Particle> {
        if (source.isEmpty()) return emptyList()
        val sum = source.sumOf { it.weight.coerceAtLeast(0.0) }.coerceAtLeast(1e-300)
        return source.map { it.copy(weight = it.weight.coerceAtLeast(0.0) / sum) }
    }
}
