package io.github.seijikohara.femto.ui.home.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapOfflineCacheTest {
    @Test
    fun `regional tile selection includes the centre tile`() {
        val tiles = MapOfflineCache.tilesInCircle(-7.56, 110.82, 5.0, 12)
        val centreX = Math.floor((110.82 + 180.0) / 360.0 * (1 shl 12)).toInt()
        val latitudeRadians = Math.toRadians(-7.56)
        val centreY =
            Math
                .floor(
                    (
                        1.0 -
                            kotlin.math.ln(
                                kotlin.math.tan(latitudeRadians) + 1.0 / kotlin.math.cos(latitudeRadians),
                            ) / Math.PI
                    ) / 2.0 * (1 shl 12),
                ).toInt()
        assertTrue(tiles.any { it.x == centreX && it.y == centreY })
    }

    @Test
    fun `regional tile selection stays within the requested zoom and tile matrix`() {
        val tiles = MapOfflineCache.tilesInCircle(0.0, 0.0, 20.0, 8)
        assertTrue(tiles.isNotEmpty())
        assertTrue(tiles.all { it.z == 8 && it.x in 0 until 256 && it.y in 0 until 256 })
    }

    @Test
    fun `tile selection does not duplicate coordinates`() {
        val tiles = MapOfflineCache.tilesInCircle(-7.56, 110.82, 10.0, 13)
        assertEquals(tiles.size, tiles.distinct().size)
    }

    @Test
    fun `download zoom limit matches the published VersaTiles vector coverage`() {
        assertEquals(14, MapOfflineCache.MAX_DOWNLOAD_ZOOM)
        assertFalse(MapOfflineCache.MAX_DOWNLOAD_ZOOM >= 15)
    }

    @Test
    fun `tile host is the official VersaTiles origin`() {
        assertEquals("https://tiles.versatiles.org", MapOfflineCache.VERSATILES_ORIGIN)
    }

    @Test
    fun `tile urls are rewritten to the configured mirror origin`() {
        assertEquals(
            "https://maps.example.test/tiles/osm-vector/12/3/4",
            MapOfflineCache.rewriteOrigin(
                "https://tiles.versatiles.org/tiles/osm-vector/12/3/4",
                "https://maps.example.test",
            ),
        )
    }

    @Test
    fun `offline interception accepts only the configured host`() {
        assertTrue(
            MapOfflineCache.isTileHostUrl(
                "https://maps.example.test/tiles/osm-vector/12/3/4",
                "https://maps.example.test",
            ),
        )
        assertFalse(
            MapOfflineCache.isTileHostUrl(
                "https://maps.example.test.evil/tiles/osm-vector/12/3/4",
                "https://maps.example.test",
            ),
        )
    }
}
