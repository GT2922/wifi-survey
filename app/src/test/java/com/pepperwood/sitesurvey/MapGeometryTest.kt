package com.pepperwood.sitesurvey

import com.pepperwood.sitesurvey.domain.map.GeoAnchor
import com.pepperwood.sitesurvey.domain.map.ImageAnchor
import com.pepperwood.sitesurvey.domain.map.ImagePoint
import com.pepperwood.sitesurvey.domain.map.LatLon
import com.pepperwood.sitesurvey.domain.map.GeoFrame
import com.pepperwood.sitesurvey.domain.map.PlanPoint
import com.pepperwood.sitesurvey.domain.map.PlanScale
import com.pepperwood.sitesurvey.domain.map.Similarity
import com.pepperwood.sitesurvey.domain.map.fitGeoFrame
import com.pepperwood.sitesurvey.domain.map.fitImageGeoFrame
import com.pepperwood.sitesurvey.domain.map.metresPerPixel
import com.pepperwood.sitesurvey.domain.position.ApAnchor
import com.pepperwood.sitesurvey.domain.position.FilterMeasurement
import com.pepperwood.sitesurvey.domain.position.Particle
import com.pepperwood.sitesurvey.domain.position.ParticleFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class MapGeometryTest {
    @Test
    fun twoPointScale_recoversFiveMetreBar() {
        val a = ImagePoint(29.0, 833.0)
        val b = ImagePoint(191.0, 833.0)
        val metres = metresPerPixel(a, b, 5.0)
        assertEquals(5.0 / 162.0, metres, 1e-9)
        val scale = PlanScale(metres, imageWidthPx = 1434.0, imageHeightPx = 1014.0)
        val planA = scale.toPlan(a)
        val planB = scale.toPlan(b)
        assertEquals(5.0, hypot(planB.x - planA.x, planB.y - planA.y), 1e-6)
        val back = scale.toImage(planB)
        assertEquals(b.x, back.x, 1e-6)
        assertEquals(b.y, back.y, 1e-6)
    }

    @Test
    fun planY_growsUpTheDrawing() {
        val scale = PlanScale(0.03, 100.0, 200.0)
        val top = scale.toPlan(ImagePoint(0.0, 0.0))
        val bottom = scale.toPlan(ImagePoint(0.0, 200.0))
        assertTrue(top.y > bottom.y)
        assertEquals(0.0, bottom.y, 1e-9)
    }

    @Test
    fun twoGpsAnchors_roundTripPlanAndWgs84() {
        val anchors = listOf(
            GeoAnchor(PlanPoint(0.0, 0.0), LatLon(-33.67000, 151.01000)),
            GeoAnchor(PlanPoint(20.0, 0.0), LatLon(-33.67000, 151.01022)),
        )
        val frame = fitGeoFrame(anchors)
        val back = frame.toPlan(frame.toLatLon(PlanPoint(20.0, 0.0)))
        assertEquals(20.0, back.x, 0.05)
        assertEquals(0.0, back.y, 0.05)
        val origin = frame.toPlan(anchors[0].latLon)
        assertEquals(0.0, origin.x, 0.05)
        assertEquals(0.0, origin.y, 0.05)
    }

    @Test
    fun threeAnchors_recoverAKnownSimilarity() {
        val truth = GeoFrame(
            origin = LatLon(-33.67, 151.01),
            similarity = Similarity(scale = 1.0, rotationRad = Math.toRadians(30.0), tx = 5.0, ty = -3.0),
        )
        val plans = listOf(PlanPoint(0.0, 0.0), PlanPoint(30.0, 0.0), PlanPoint(0.0, 30.0))
        val fitted = fitGeoFrame(plans.map { GeoAnchor(it, truth.toLatLon(it)) })
        plans.forEach { plan ->
            val back = fitted.toPlan(truth.toLatLon(plan))
            assertEquals(plan.x, back.x, 0.05)
            assertEquals(plan.y, back.y, 0.05)
        }
    }

    @Test
    fun floorplanPoint_projectsOntoSatellitePixels() {
        val floor = fitGeoFrame(
            listOf(
                GeoAnchor(PlanPoint(0.0, 0.0), LatLon(-33.67000, 151.01000)),
                GeoAnchor(PlanPoint(40.0, 0.0), LatLon(-33.67000, 151.01040)),
            ),
        )
        val satellite = fitImageGeoFrame(
            listOf(
                ImageAnchor(ImagePoint(100.0, 500.0), LatLon(-33.67000, 151.01000)),
                ImageAnchor(ImagePoint(500.0, 500.0), LatLon(-33.67000, 151.01040)),
            ),
        )
        val latLon = floor.toLatLon(PlanPoint(40.0, 0.0))
        val pixel = satellite.toImage(latLon)
        assertEquals(500.0, pixel.x, 1.0)
        assertEquals(500.0, pixel.y, 1.0)
        val home = satellite.toImage(floor.toLatLon(PlanPoint(0.0, 0.0)))
        assertEquals(100.0, home.x, 1.0)
    }

    @Test
    fun gpsAndRtt_pullTheDotTowardTheFix() {
        val gps = FilterMeasurement.PlanGps(x = 10.0, y = 4.0, sigmaM = 2.0)
        val particles = List(40) { i ->
            Particle(x = i * 0.5, y = 4.0, z = 1.0, weight = 1.0)
        }
        val filter = ParticleFilter(particles)
        filter.update(listOf(gps), emptyMap())
        val estimate = filter.estimate()!!
        assertEquals(10.0, estimate.x, 1.5)
        assertTrue(estimate.sigmaM < 8.0)
        val withRange = ParticleFilter(particles)
        withRange.update(
            listOf(
                gps,
                FilterMeasurement.Rtt(bssid = "ap", distanceM = 1.4, sigmaM = 0.5),
            ),
            mapOf("ap" to ApAnchor("MDRAP3", "ap", x = 10.0, y = 4.0, z = 2.4)),
        )
        val fused = withRange.estimate()!!
        assertTrue(abs(fused.x - 10.0) < abs(estimate.x - 10.0) + 2.0)
    }
}
