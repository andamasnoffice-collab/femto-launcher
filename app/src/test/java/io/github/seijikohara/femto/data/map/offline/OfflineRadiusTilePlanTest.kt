package io.github.seijikohara.femto.data.map.offline

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class OfflineRadiusTilePlanTest {
    @Test
    fun `includes the centre tile at every requested zoom`() {
        val tiles =
            OfflineRadiusTilePlan.tiles(
                longitude = 110.0,
                latitude = -7.0,
                radiusMeters = 5_000,
            )
        for (zoom in 6..16) {
            val side = 1 shl zoom
            val x = kotlin.math.floor((110.0 + 180.0) / 360.0 * side).toInt()
            val lat = Math.toRadians(-7.0)
            val y =
                kotlin.math.floor(
                    (
                        1.0 -
                            kotlin.math.ln(
                                kotlin.math.tan(lat) + 1.0 / kotlin.math.cos(lat),
                            ) / Math.PI
                    ) / 2.0 * side,
                ).toInt()
            assertTrue(RadiusTile(zoom, x, y) in tiles)
        }
    }

    @Test
    fun `larger radius never returns fewer tiles`() {
        val small = OfflineRadiusTilePlan.tiles(110.0, -7.0, 10_000)
        val large = OfflineRadiusTilePlan.tiles(110.0, -7.0, 25_000)
        assertTrue(large.size >= small.size)
        assertTrue(large.containsAll(small))
    }

    @Test
    fun `rejects invalid radius and zoom range`() {
        assertFailsWith<IllegalArgumentException> { OfflineRadiusTilePlan.tiles(110.0, -7.0, 500) }
        assertFailsWith<IllegalArgumentException> {
            OfflineRadiusTilePlan.tiles(110.0, -7.0, 5_000, maxZoom = 17)
        }
    }

    @Test
    fun `wraps tile x at the antimeridian`() {
        val tiles =
            OfflineRadiusTilePlan.tiles(
                longitude = 179.99,
                latitude = 0.0,
                radiusMeters = 5_000,
                minZoom = 8,
                maxZoom = 8,
            )
        assertTrue(tiles.any { it.x == 0 })
        assertTrue(tiles.any { it.x == 255 })
        assertEquals(tiles.size, tiles.distinct().size)
    }
}
