package io.github.seijikohara.femto.data.map.offline

import org.junit.Test
import kotlin.test.assertContains
import kotlin.test.assertNull

class OfflineMbTilesPathHandlerTest {
    private val handler = OfflineMbTilesPathHandler { null }

    @Test
    fun `tilejson points MapLibre at the local XYZ vector tile route`() {
        val json = handler.handle("tilejson.json")!!.bufferedReader().use { it.readText() }

        assertContains(json, "`scheme`: `xyz`".replace('`', '"'))
        assertContains(json, "https://appassets.androidplatform.net/offline/{z}/{x}/{y}.pbf")
        assertContains(json, "`maxzoom`: 14".replace('`', '"'))
    }

    @Test
    fun `malformed tile paths are not served`() {
        assertNull(handler.handle("not-a-tile"))
        assertNull(handler.handle("z/x/y.pbf"))
        assertNull(handler.handle("-1/0/0.pbf"))
        assertNull(handler.handle("23/0/0.pbf"))
    }

    @Test
    fun `tile paths are not served when no region reader is active`() {
        assertNull(handler.handle("10/512/512.pbf"))
    }
}
