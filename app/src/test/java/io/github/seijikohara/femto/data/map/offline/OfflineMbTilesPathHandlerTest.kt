package io.github.seijikohara.femto.data.map.offline

import org.junit.Test
import kotlin.test.assertNull

class OfflineMbTilesPathHandlerTest {
    private val handler = OfflineMbTilesPathHandler { null }

    @Test
    fun `tilejson is not served without an active region reader`() {
        assertNull(handler.handle("tilejson.json"))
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
