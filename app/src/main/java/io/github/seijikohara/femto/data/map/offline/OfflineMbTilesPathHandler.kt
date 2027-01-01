package io.github.seijikohara.femto.data.map.offline

import androidx.webkit.WebViewAssetLoader
import java.io.ByteArrayInputStream
import java.io.InputStream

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
    override fun handle(path: String): InputStream? {
        val parts = path.split('/')
        if (parts.size != 3) return null

        val zoom = parts[0].toIntOrNull() ?: return null
        val x = parts[1].toIntOrNull() ?: return null
        val yText = parts[2]
        if (!yText.endsWith(".pbf")) return null
        val y = yText.removeSuffix(".pbf").toIntOrNull() ?: return null
        if (zoom !in 0..22) return null

        val tile = reader()?.tileOrNull(zoom, x, y) ?: return null
        return ByteArrayInputStream(tile)
    }
}
