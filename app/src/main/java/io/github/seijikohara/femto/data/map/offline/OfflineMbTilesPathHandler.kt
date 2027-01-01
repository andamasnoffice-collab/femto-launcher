package io.github.seijikohara.femto.data.map.offline

import android.webkit.WebResourceResponse
import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream

/**
 * Serves MapLibre's XYZ vector-tile requests from the currently active MBTiles reader.
 *
 * Register this handler at `/offline/`; MapLibre requests then use
 * `https://appassets.androidplatform.net/offline/{z}/{x}/{y}.pbf`.
 * The reader provider must return a thread-safe reader and may return null when no region is active.
 */
internal class OfflineMbTilesPathHandler(
    private val reader: () -> ShortbreadMbTilesReader?,
) : WebViewAssetLoader.PathHandler {
    override fun handle(path: String): WebResourceResponse? {
        if (path == "tilejson.json") {
            val activeReader = reader() ?: return null
            val tileJson =
                """
                {
                  "tilejson": "3.0.0",
                  "name": "Femto offline map",
                  "scheme": "xyz",
                  "tiles": ["https://appassets.androidplatform.net/offline/{z}/{x}/{y}.pbf"],
                  "minzoom": ${activeReader.minZoom},
                  "maxzoom": ${activeReader.maxZoom},
                  "attribution": "© OpenStreetMap contributors"
                }
                """.trimIndent()
            return WebResourceResponse(
                "application/json",
                "UTF-8",
                ByteArrayInputStream(tileJson.toByteArray(Charsets.UTF_8)),
            )
        }

        val parts = path.split('/')
        if (parts.size != 3) return null

        val zoom = parts[0].toIntOrNull() ?: return null
        val x = parts[1].toIntOrNull() ?: return null
        val yText = parts[2]
        if (!yText.endsWith(".pbf")) return null
        val y = yText.removeSuffix(".pbf").toIntOrNull() ?: return null
        if (zoom !in 0..22) return null

        val activeReader = reader() ?: return null
        val tile =
            try {
                activeReader.tileOrNull(zoom, x, y)
            } catch (_: IllegalStateException) {
                // A WebView being replaced can finish a request while its reader is being retired.
                null
            } ?: return null
        return WebResourceResponse(
            "application/x-protobuf",
            null,
            ByteArrayInputStream(tile),
        )
    }
}
