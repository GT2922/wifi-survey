package com.pepperwood.sitesurvey.domain.map

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

data class ImagePoint(val x: Double, val y: Double)

data class PlanPoint(val x: Double, val y: Double)

data class LatLon(val lat: Double, val lon: Double)

/**
 * Floor-plan scale. Image y grows downward; plan y grows upward.
 * The origin of the plan is the top-left of the image.
 */
data class PlanScale(
    val metresPerPixel: Double,
    val imageWidthPx: Double,
    val imageHeightPx: Double,
) {
    fun toPlan(pixel: ImagePoint): PlanPoint = PlanPoint(
        x = pixel.x * metresPerPixel,
        y = (imageHeightPx - pixel.y) * metresPerPixel,
    )

    fun toImage(plan: PlanPoint): ImagePoint = ImagePoint(
        x = plan.x / metresPerPixel,
        y = imageHeightPx - plan.y / metresPerPixel,
    )
}

fun metresPerPixel(a: ImagePoint, b: ImagePoint, distanceM: Double): Double {
    val pixels = hypot(b.x - a.x, b.y - a.y)
    require(pixels > 1.0) { "The two scale points are too close." }
    require(distanceM > 0.0) { "Distance must be positive." }
    return distanceM / pixels
}

/** 2D similarity: p' = s * R * p + t. Maps plan metres onto local east/north metres. */
data class Similarity(
    val scale: Double,
    val rotationRad: Double,
    val tx: Double,
    val ty: Double,
) {
    fun apply(point: PlanPoint): PlanPoint {
        val c = cos(rotationRad)
        val s = sin(rotationRad)
        return PlanPoint(
            x = tx + scale * (c * point.x - s * point.y),
            y = ty + scale * (s * point.x + c * point.y),
        )
    }

    fun inverse(point: PlanPoint): PlanPoint {
        val c = cos(rotationRad)
        val s = sin(rotationRad)
        val dx = (point.x - tx) / scale
        val dy = (point.y - ty) / scale
        return PlanPoint(
            x = c * dx + s * dy,
            y = -s * dx + c * dy,
        )
    }
}

data class GeoFrame(
    val origin: LatLon,
    val similarity: Similarity,
) {
    fun toLatLon(plan: PlanPoint): LatLon {
        val enu = similarity.apply(plan)
        val north = metresPerDegreeLat(origin.lat)
        val east = metresPerDegreeLon(origin.lat)
        return LatLon(
            lat = origin.lat + enu.y / north,
            lon = origin.lon + enu.x / east,
        )
    }

    fun toPlan(latLon: LatLon): PlanPoint {
        val north = metresPerDegreeLat(origin.lat)
        val east = metresPerDegreeLon(origin.lat)
        val enu = PlanPoint(
            x = (latLon.lon - origin.lon) * east,
            y = (latLon.lat - origin.lat) * north,
        )
        return similarity.inverse(enu)
    }
}

data class GeoAnchor(val plan: PlanPoint, val latLon: LatLon)

fun fitGeoFrame(anchors: List<GeoAnchor>): GeoFrame {
    require(anchors.size >= 2) { "Georeference needs two anchors." }
    val origin = LatLon(
        lat = anchors.map { it.latLon.lat }.average(),
        lon = anchors.map { it.latLon.lon }.average(),
    )
    val src = anchors.map { it.plan }
    val dst = anchors.map { enuMetres(it.latLon, origin) }
    return GeoFrame(origin, fitSimilarity(src, dst))
}

/** Image pixels of one layer onto the same east/north frame, for the satellite. */
data class ImageGeoFrame(
    val origin: LatLon,
    val similarity: Similarity,
) {
    fun toLatLon(pixel: ImagePoint): LatLon {
        val enu = similarity.apply(PlanPoint(pixel.x, pixel.y))
        return LatLon(
            lat = origin.lat + enu.y / metresPerDegreeLat(origin.lat),
            lon = origin.lon + enu.x / metresPerDegreeLon(origin.lat),
        )
    }

    fun toImage(latLon: LatLon): ImagePoint {
        val enu = enuMetres(latLon, origin)
        val pixel = similarity.inverse(enu)
        return ImagePoint(pixel.x, pixel.y)
    }
}

data class ImageAnchor(val pixel: ImagePoint, val latLon: LatLon)

fun fitImageGeoFrame(anchors: List<ImageAnchor>): ImageGeoFrame {
    require(anchors.size >= 2) { "Georeference needs two anchors." }
    val origin = LatLon(
        lat = anchors.map { it.latLon.lat }.average(),
        lon = anchors.map { it.latLon.lon }.average(),
    )
    val src = anchors.map { PlanPoint(it.pixel.x, it.pixel.y) }
    val dst = anchors.map { enuMetres(it.latLon, origin) }
    return ImageGeoFrame(origin, fitSimilarity(src, dst))
}

fun fitSimilarity(source: List<PlanPoint>, destination: List<PlanPoint>): Similarity {
    require(source.size == destination.size && source.size >= 2)
    val n = source.size.toDouble()
    val srcMeanX = source.sumOf { it.x } / n
    val srcMeanY = source.sumOf { it.y } / n
    val dstMeanX = destination.sumOf { it.x } / n
    val dstMeanY = destination.sumOf { it.y } / n
    var a = 0.0
    var b = 0.0
    var c = 0.0
    for (i in source.indices) {
        val sx = source[i].x - srcMeanX
        val sy = source[i].y - srcMeanY
        val dx = destination[i].x - dstMeanX
        val dy = destination[i].y - dstMeanY
        a += sx * dx + sy * dy
        b += sx * dy - sy * dx
        c += sx * sx + sy * sy
    }
    require(c > 1e-9) { "Anchor positions are identical." }
    val scale = hypot(a, b) / c
    val rotation = atan2(b, a)
    val cosR = cos(rotation)
    val sinR = sin(rotation)
    val tx = dstMeanX - scale * (cosR * srcMeanX - sinR * srcMeanY)
    val ty = dstMeanY - scale * (sinR * srcMeanX + cosR * srcMeanY)
    return Similarity(scale, rotation, tx, ty)
}

fun metresPerDegreeLat(latDeg: Double): Double = 111_132.92 - 559.82 * cos(2 * Math.toRadians(latDeg))

fun metresPerDegreeLon(latDeg: Double): Double = 111_412.84 * cos(Math.toRadians(latDeg))

fun enuMetres(point: LatLon, origin: LatLon): PlanPoint = PlanPoint(
    x = (point.lon - origin.lon) * metresPerDegreeLon(origin.lat),
    y = (point.lat - origin.lat) * metresPerDegreeLat(origin.lat),
)
