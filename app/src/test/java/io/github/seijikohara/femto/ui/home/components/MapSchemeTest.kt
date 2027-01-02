package io.github.seijikohara.femto.ui.home.components

import io.github.seijikohara.femto.data.display.MapColorScheme
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MapSchemeTest {
    @Test
    fun `adaptive schemes resolve to VersaTiles light and dark style documents`() {
        assertEquals(
            MapStyleRef.Accent(VERSATILES_STYLE_BASE + "colorful/style.json"),
            mapStyleRefFor(MapColorScheme.ACCENT, isDark = false),
        )
        assertEquals(
            MapStyleRef.Accent(VERSATILES_STYLE_BASE + "colorful-dark/style.json"),
            mapStyleRefFor(MapColorScheme.ACCENT, isDark = true),
        )
    }

    @Test
    fun `fixed schemes resolve to VersaTiles theme URLs`() {
        val expected =
            mapOf(
                MapColorScheme.POSITRON to "muted",
                MapColorScheme.BRIGHT to "colorful",
                MapColorScheme.LIBERTY to "natural",
                MapColorScheme.DARK to "colorful",
                MapColorScheme.FIORD to "gray",
                MapColorScheme.DARK_MATTER to "toner",
            )
        expected.forEach { (scheme, theme) ->
            val suffix = if (scheme == MapColorScheme.DARK || scheme == MapColorScheme.DARK_MATTER) "-dark" else ""
            assertEquals(
                MapStyleRef.Hosted(VERSATILES_STYLE_BASE + theme + suffix + "/style.json"),
                mapStyleRefFor(scheme, isDark = scheme == MapColorScheme.DARK || scheme == MapColorScheme.DARK_MATTER),
            )
        }
    }

    @Test
    fun `custom resolves to the user's url marked custom`() {
        val ref =
            mapStyleRefFor(
                MapColorScheme.CUSTOM,
                isDark = false,
                customStyleUrl = " https://example.test/style.json?key=k ",
            )
        assertEquals(MapStyleRef.Hosted("https://example.test/style.json?key=k", custom = true), ref)
    }

    @Test
    fun `custom with no url falls back to VersaTiles colorful style`() {
        assertEquals(
            mapStyleRefFor(MapColorScheme.ACCENT, isDark = true),
            mapStyleRefFor(MapColorScheme.CUSTOM, isDark = true, customStyleUrl = "  "),
        )
    }

    @Test
    fun `style host is VersaTiles`() {
        assertTrue(POSITRON_STYLE_URL.startsWith("https://tiles.versatiles.org/"))
    }
}
