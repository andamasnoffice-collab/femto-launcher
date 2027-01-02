package io.github.seijikohara.femto.ui.home.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import io.github.seijikohara.femto.data.display.MapColorScheme

// "#rrggbb" for a map style / CSS, dropping the alpha (style colours are opaque).
internal fun Color.toCssHex(): String = "#%06X".format(0xFFFFFF and toArgb())

// VersaTiles prebuilt MapLibre styles. The style documents point to the
// matching VersaTiles vector tiles, glyphs and sprites on the same host.
internal const val VERSATILES_STYLE_BASE = "https://tiles.versatiles.org/assets/styles/"
internal const val POSITRON_STYLE_URL = VERSATILES_STYLE_BASE + "muted/style.json"
internal const val LIGHT_STYLE_ASSET = "map/light.json"
internal const val DARK_STYLE_ASSET = "map/dark.json"

/**
 * Where a [MapColorScheme] gets its style from, resolved for the active light/dark
 * context. Only the OSM backend consumes this — Google Maps picks its style
 * through its own GoogleMapType setting instead. [WebMapView]
 * turns the ref into a URL: [MapStyleRef.Hosted] loads its URL directly, while
 * [MapStyleRef.Accent] loads a hosted VersaTiles base and applies the app palette;
 * [MapStyleRef.Bundled] remains available for local fallback assets.
 */
internal sealed interface MapStyleRef {
    // [custom] marks a user-supplied URL: its credits come from the style
    // itself, so the host hides its own credit overlay and the page shows
    // MapLibre's attribution control instead (see showsNativeAttribution).
    data class Hosted(
        val url: String,
        val custom: Boolean = false,
    ) : MapStyleRef

    data class Bundled(
        val asset: String,
    ) : MapStyleRef

    // The hosted VersaTiles style recoloured with the Material accent palette.
    data class Accent(
        val styleUrl: String,
    ) : MapStyleRef
}

internal fun mapStyleRefFor(
    scheme: MapColorScheme,
    isDark: Boolean,
    customStyleUrl: String = "",
): MapStyleRef {
    val suffix = if (isDark) "-dark" else ""
    val styleId =
        when (scheme) {
            MapColorScheme.ACCENT -> {
                return MapStyleRef.Accent(
                    VERSATILES_STYLE_BASE + "colorful" + suffix + "/style.json",
                )
            }

            MapColorScheme.BRIGHT -> {
                "colorful"
            }

            MapColorScheme.POSITRON -> {
                "muted"
            }

            MapColorScheme.LIBERTY -> {
                "natural"
            }

            MapColorScheme.DARK -> {
                "colorful"
            }

            MapColorScheme.FIORD -> {
                "gray"
            }

            MapColorScheme.DARK_MATTER -> {
                "toner"
            }

            MapColorScheme.CUSTOM -> {
                return customStyleUrl
                    .trim()
                    .takeIf { it.isNotBlank() }
                    ?.let { MapStyleRef.Hosted(it, custom = true) }
                    ?: MapStyleRef.Accent(VERSATILES_STYLE_BASE + "colorful" + suffix + "/style.json")
            }
        }
    return MapStyleRef.Hosted(VERSATILES_STYLE_BASE + styleId + suffix + "/style.json")
}

/**
 * The Material colours the ACCENT scheme paints onto the map, as "#rrggbb" hex.
 * [background] tints the map background, [water] the water bodies, [land] the
 * landcover / landuse / parks, [roadMajor] / [roadMinor] / [roadCasing] the
 * transportation lines, and [building] the 2D building fills. Derived from the
 * theme so they track light/dark and the user's accent. The same layer groups are
 * recoloured in both backends.
 *
 * [building] doubles as the 3D fill-extrusion colour for EVERY scheme (not just
 * ACCENT): the LIVE backend's injected buildings are theme-tracked so they stay
 * subdued on any base style (see the features push in WebMapView.kt).
 */
internal data class AccentMapColors(
    val background: String,
    val water: String,
    val land: String,
    val roadMajor: String,
    val roadMinor: String,
    val roadCasing: String,
    val building: String,
    // Label text colour ([label]); the halo reuses [background], so labels stay
    // separated from whatever they overlap. The bundled bases' label colours
    // are tuned to their own backgrounds and go illegible on the Material
    // surface (verified on TBox-Mock: dark-base grey-101 text on the near-black
    // dark surface), so ACCENT recolours them like every other layer group.
    val label: String,
)

// The accent palette both backends paint onto the ACCENT scheme, mapped from the
// Material roles in one place. Both modes follow the same readability rule —
// roads float above the ground — but reach it from opposite directions, so the
// role mapping is mode-dependent:
//  - Light: near-white roads on a slightly darker ground (the classic light
//    car-nav look), with a visible casing edge; background = surfaceContainer
//    also matches the map card surface (MapPanel), so the pre-first-frame card
//    and the map read as one plane.
//  - Dark: the ground drops to the darkest surface tone and roads brighten
//    above it (ground < buildings < minor < major), so the road network — not
//    the buildings — is the brightest shape on the panel. The road roles sit
//    deliberately high (outline / outlineVariant): the surfaceContainer* tones
//    used before measured ~2:1 against the surface ground on the head-unit
//    panel and the network disappeared (user report, 2026-06-12).
@Composable
internal fun accentMapColors(isDark: Boolean): AccentMapColors =
    if (isDark) {
        AccentMapColors(
            background = MaterialTheme.colorScheme.surface.toCssHex(),
            water = MaterialTheme.colorScheme.primaryContainer.toCssHex(),
            land = MaterialTheme.colorScheme.surfaceContainerLow.toCssHex(),
            roadMajor = MaterialTheme.colorScheme.onSurfaceVariant.toCssHex(),
            roadMinor = MaterialTheme.colorScheme.outline.toCssHex(),
            roadCasing = MaterialTheme.colorScheme.surfaceContainer.toCssHex(),
            building = MaterialTheme.colorScheme.surfaceContainerHigh.toCssHex(),
            label = MaterialTheme.colorScheme.onSurface.toCssHex(),
        )
    } else {
        AccentMapColors(
            background = MaterialTheme.colorScheme.surfaceContainer.toCssHex(),
            water = MaterialTheme.colorScheme.primaryContainer.toCssHex(),
            land = MaterialTheme.colorScheme.surfaceContainerHigh.toCssHex(),
            roadMajor = MaterialTheme.colorScheme.surface.toCssHex(),
            roadMinor = MaterialTheme.colorScheme.surfaceContainerHighest.toCssHex(),
            roadCasing = MaterialTheme.colorScheme.outline.toCssHex(),
            building = MaterialTheme.colorScheme.surfaceContainerHighest.toCssHex(),
            label = MaterialTheme.colorScheme.onSurface.toCssHex(),
        )
    }
