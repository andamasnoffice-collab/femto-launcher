package io.github.seijikohara.femto.data.map.offline

import kotlin.math.PI
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

private const val EARTH_RADIUS_METERS = 6_371_008.8
private const val MAX_MERCATOR_LATITUDE = 85.05112878

/** XYZ address of one vector tile. */
internal data class RadiusTile(
    val zoom: Int,
    val x: Int,
    val y: Int,
)

/**
 * Builds a bounded XYZ tile set for a circular offline area.
 *
 * Tiles are selected when their geographic rectangle intersects the circle, not merely when their centre does;
 * this avoids missing roads and labels near the edge. The result includes every zoom from [minZoom] through
 * [maxZoom], ready to be fetched into an MBTiles database by the offline downloader.
 */
internal object OfflineRadiusTilePlan {
    fun tiles(
        longitude: Double,
        latitude: Double,
        radiusMeters: Int,
        minZoom: Int = 6,
        maxZoom: Int = 16,
    ): List<RadiusTile> {
        require(longitude.isFinite() && longitude in -180.0..180.0)
        require(latitude.isFinite() && latitude in -MAX_MERCATOR_LATITUDE..MAX_MERCATOR_LATITUDE)
        require(radiusMeters in 1_000..100_000)
        require(minZoom in 0..maxZoom && maxZoom <= 16)

        val latRadians = Math.toRadians(latitude)
        val latitudeDelta = Math.toDegrees(radiusMeters / EARTH_RADIUS_METERS)
        val longitudeDelta = Math.toDegrees(radiusMeters / (EARTH_RADIUS_METERS * cos(latRadians)))
        val south = max(-MAX_MERCATOR_LATITUDE, latitude - latitudeDelta)
        val north = min(MAX_MERCATOR_LATITUDE, latitude + latitudeDelta)
        val west = longitude - longitudeDelta
        val east = longitude + longitudeDelta
        val result = ArrayList<RadiusTile>()

        for (zoom in minZoom..maxZoom) {
            val side = 1 shl zoom
            val minY = tileY(north, zoom).coerceIn(0, side - 1)
            val maxY = tileY(south, zoom).coerceIn(0, side - 1)
            val firstX = tileX(west, zoom)
            val lastX = tileX(east, zoom)
            for (rawX in firstX..lastX) {
                val x = Math.floorMod(rawX, side)
                for (y in minY..maxY) {
                    val bounds = bounds(x, y, zoom)
                    // Shift the tile bounds onto the same longitude copy as the centre near the antimeridian.
                    val longitudeShift =
                        360.0 * kotlin.math.round((longitude - (bounds.west + bounds.east) / 2.0) / 360.0)
                    val closestLongitude = longitude.coerceIn(
                        bounds.west + longitudeShift,
                        bounds.east + longitudeShift,
                    )
                    val closestLatitude = latitude.coerceIn(bounds.south, bounds.north)
                    if (distanceMeters(latitude, longitude, closestLatitude, closestLongitude) <= radiusMeters) {
                        result += RadiusTile(zoom, x, y)
                    }
                }
            }
        }
        return result.distinct().sortedWith(compareBy<RadiusTile> { it.zoom }.thenBy { it.y }.thenBy { it.x })
    }

    private data class Bounds(
        val west: Double,
        val south: Double,
        val east: Double,
        val north: Double,
    )

    private fun tileX(
        longitude: Double,
        zoom: Int,
    ): Int {
        val side = 1 shl zoom
        return kotlin.math.floor((longitude + 180.0) / 360.0 * side).toInt()
    }

    private fun tileY(
        latitude: Double,
        zoom: Int,
    ): Int {
        val lat = Math.toRadians(latitude.coerceIn(-MAX_MERCATOR_LATITUDE, MAX_MERCATOR_LATITUDE))
        val side = 1 shl zoom
        return kotlin.math.floor((1.0 - asinh(tan(lat)) / PI) / 2.0 * side).toInt()
    }

    private fun bounds(
        x: Int,
        y: Int,
        zoom: Int,
    ): Bounds {
        val side = 1 shl zoom
        val west = x.toDouble() / side * 360.0 - 180.0
        val east = (x + 1.0) / side * 360.0 - 180.0
        val north = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * y / side))))
        val south = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * (y + 1.0) / side))))
        return Bounds(west, south, east, north)
    }

    private fun distanceMeters(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double,
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * EARTH_RADIUS_METERS * atan2(sqrt(a), sqrt(1 - a))
    }

    private fun asinh(value: Double): Double = kotlin.math.ln(value + sqrt(value * value + 1.0))
}
