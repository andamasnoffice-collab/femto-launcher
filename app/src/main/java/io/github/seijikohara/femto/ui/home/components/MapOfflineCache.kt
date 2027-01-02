package io.github.seijikohara.femto.ui.home.components

import android.content.Context
import android.net.Uri
import android.webkit.WebResourceResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sinh

/**
 * Persistent disk cache and bounded regional downloader for VersaTiles Shortbread.
 * The cache lives in filesDir (not cacheDir), so Android's cache cleaner does not
 * silently remove a downloaded region.
 *
 * Online requests are revalidated with the server. Offline requests are cache-only
 * and return 504 on a miss, allowing MapLibre to draw neighbouring cached tiles.
 */
internal class MapOfflineCache private constructor(
    context: Context,
) {
    private val diskCache =
        Cache(
            directory = File(context.filesDir, CACHE_DIRECTORY),
            maxSize = MAX_CACHE_BYTES,
        )

    private val mutableOfflineMisses = MutableStateFlow(0)
    val offlineMisses: StateFlow<Int> = mutableOfflineMisses

    private val client =
        OkHttpClient
            .Builder()
            .cache(diskCache)
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .callTimeout(45, TimeUnit.SECONDS)
            .addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                // VersaTiles demo tiles expire after six hours and frontend assets
                // are no-cache. Keep successful responses on-device for offline use;
                // online requests below still revalidate before using them.
                response
                    .newBuilder()
                    .header("Cache-Control", "public, max-age=31536000")
                    .build()
            }.build()

    /** Intercept only the active VersaTiles host; unrelated custom style URLs stay untouched. */
    fun intercept(
        url: String,
        offlineOnly: Boolean,
        tileHost: String = VERSATILES_ORIGIN,
    ): WebResourceResponse? {
        if (!isTileHostUrl(url, tileHost)) return null
        val request =
            Request
                .Builder()
                .url(url)
                .cacheControl(
                    if (offlineOnly) {
                        CacheControl.FORCE_CACHE
                    } else {
                        CacheControl.Builder().noCache().build()
                    },
                ).build()
        return try {
            val response = client.newCall(request).execute()
            val body = response.body
            if (response.code == 504 && response.cacheResponse == null) {
                response.close()
                if (!offlineOnly) {
                    intercept(url, offlineOnly = true, tileHost = tileHost)
                } else {
                    mutableOfflineMisses.value += 1
                    WebResourceResponse(
                        "text/plain",
                        "UTF-8",
                        504,
                        "Offline cache miss",
                        corsHeaders("text/plain"),
                        null,
                    )
                }
            } else if (!response.isSuccessful || body == null) {
                val code = response.code
                val reason = response.message.ifBlank { "Map resource unavailable" }
                response.close()
                if (!offlineOnly && code >= 500) {
                    intercept(url, offlineOnly = true, tileHost = tileHost)
                } else {
                    WebResourceResponse("text/plain", "UTF-8", code, reason, corsHeaders("text/plain"), null)
                }
            } else {
                val mime = body.contentType()?.let { "${it.type}/${it.subtype}" } ?: "application/octet-stream"
                WebResourceResponse(
                    mime,
                    body.contentType()?.charset()?.name() ?: "UTF-8",
                    200,
                    "OK",
                    corsHeaders(mime),
                    body.byteStream(),
                )
            }
        } catch (_: IOException) {
            if (!offlineOnly) {
                intercept(url, offlineOnly = true, tileHost = tileHost)
            } else {
                mutableOfflineMisses.value += 1
                WebResourceResponse(
                    "text/plain",
                    "UTF-8",
                    504,
                    "Offline map resource unavailable",
                    corsHeaders("text/plain"),
                    null,
                )
            }
        }
    }

    /**
     * Download vector tiles intersecting a circular region. The hosted OSM
     * Shortbread source is published through zoom 14; higher zooms are rejected.
     */
    suspend fun downloadRegion(
        latitude: Double,
        longitude: Double,
        radiusKm: Double,
        minZoom: Int,
        maxZoom: Int,
        styleUrls: List<String> = emptyList(),
        tileHost: String = VERSATILES_ORIGIN,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> },
    ): DownloadResult =
        withContext(Dispatchers.IO) {
            require(latitude in -85.0..85.0) { "Latitude must be between -85 and 85 degrees." }
            require(longitude in -180.0..180.0) { "Longitude must be between -180 and 180 degrees." }
            require(radiusKm in 0.5..100.0) { "Radius must be between 0.5 and 100 km." }
            require(minZoom in MIN_DOWNLOAD_ZOOM..MAX_DOWNLOAD_ZOOM) { "Minimum zoom must be between 0 and 14." }
            require(maxZoom in minZoom..MAX_DOWNLOAD_ZOOM) { "Maximum zoom must be between minimum zoom and 14." }

            val tileSources =
                styleUrls
                    .map { rewriteOrigin(it, tileHost) }
                    .filter { isTileHostUrl(it, tileHost) }
                    .distinct()
                    .flatMap { styleUrl ->
                        coroutineContext.ensureActive()
                        cacheStyleResources(styleUrl, tileHost)
                    }.distinctBy { it.template }
            val sources = tileSources.ifEmpty {
                listOf(TileSource("${tileHost.trimEnd('/')}/tiles/osm-vector/{z}/{x}/{y}", MAX_DOWNLOAD_ZOOM))
            }
            val tileUrls =
                sources
                    .flatMap { source ->
                        (minZoom..minOf(maxZoom, source.maxZoom)).flatMap { zoom ->
                            tilesInCircle(latitude, longitude, radiusKm, zoom).map { tile ->
                                source.template
                                    .replace("{z}", tile.z.toString())
                                    .replace("{x}", tile.x.toString())
                                    .replace("{y}", tile.y.toString())
                            }
                        }
                    }.distinct()
            require(tileUrls.size <= MAX_REGION_TILES) {
                "This area needs ${tileUrls.size} tiles across the selected map sources. " +
                    "Reduce the radius or zoom range (limit: $MAX_REGION_TILES tiles)."
            }

            var completed = 0
            var downloaded = 0
            var failed = 0
            tileUrls.forEach { url ->
                coroutineContext.ensureActive()
                try {
                    val request = Request
                        .Builder()
                        .url(url)
                        .cacheControl(CacheControl.FORCE_NETWORK)
                        .build()
                    client.newCall(request).execute().use { response ->
                        val body = response.body
                        if (response.isSuccessful && body != null) {
                            // Consume the full body so OkHttp commits the tile to disk cache.
                            body.bytes()
                            downloaded++
                        } else {
                            failed++
                        }
                    }
                } catch (_: IOException) {
                    failed++
                }
                completed++
                withContext(Dispatchers.Main.immediate) { onProgress(completed, tileUrls.size) }
            }
            DownloadResult(total = tileUrls.size, downloaded = downloaded, failed = failed)
        }

    private fun corsHeaders(contentType: String): Map<String, String> =
        mapOf(
            "Access-Control-Allow-Origin" to "*",
            "Access-Control-Allow-Methods" to "GET, HEAD, OPTIONS",
            "Access-Control-Allow-Headers" to "*",
            "Access-Control-Expose-Headers" to "Content-Length, Content-Type, Cache-Control, ETag",
            "Content-Type" to contentType,
        )

    private fun cacheStyleResources(
        styleUrl: String,
        tileHost: String,
    ): List<TileSource> {
        val styleText = fetchText(styleUrl) ?: return emptyList()
        val style = runCatching { JSONObject(styleText) }.getOrNull() ?: return emptyList()

        style
            .optString("sprite")
            .let { rewriteOrigin(it, tileHost) }
            .takeIf { isTileHostUrl(it, tileHost) }
            ?.let { sprite ->
                listOf(".json", ".png", "@2x.json", "@2x.png").forEach { suffix -> cacheResource(sprite + suffix) }
            }

        val tileSources = mutableListOf<TileSource>()
        val sources = style.optJSONObject("sources")
        if (sources != null) {
            val names = sources.keys()
            while (names.hasNext()) {
                val source = sources.optJSONObject(names.next()) ?: continue
                val sourceUrl = rewriteOrigin(source.optString("url"), tileHost)
                val tileJson = if (isTileHostUrl(sourceUrl, tileHost)) fetchText(sourceUrl) else null
                val tileJsonObject = tileJson?.let { runCatching { JSONObject(it) }.getOrNull() }
                val tileArray = tileJsonObject?.optJSONArray("tiles") ?: source.optJSONArray("tiles")
                val maxZoom =
                    tileJsonObject?.optInt("maxzoom", MAX_DOWNLOAD_ZOOM)
                        ?: source.optInt("maxzoom", MAX_DOWNLOAD_ZOOM)
                if (tileArray != null) {
                    for (index in 0 until tileArray.length()) {
                        val rawTemplate = rewriteOrigin(tileArray.optString(index), tileHost)
                        val template = resolveTileTemplate(rawTemplate, sourceUrl, tileHost)
                        if (
                            isTileHostUrl(template, tileHost) &&
                            template.contains("{z}") &&
                            template.contains("{x}") &&
                            template.contains("{y}")
                        ) {
                            tileSources += TileSource(template, maxZoom.coerceIn(MIN_DOWNLOAD_ZOOM, MAX_DOWNLOAD_ZOOM))
                        }
                    }
                }
            }
        }

        val glyphTemplate = rewriteOrigin(style.optString("glyphs"), tileHost)
        if (isTileHostUrl(glyphTemplate, tileHost)) {
            val fonts = linkedSetOf<String>()
            val layers = style.optJSONArray("layers")
            if (layers != null) {
                for (index in 0 until layers.length()) {
                    val layout = layers.optJSONObject(index)?.optJSONObject("layout") ?: continue
                    when (val font = layout.opt("text-font")) {
                        is String -> {
                            fonts += font
                        }

                        is org.json.JSONArray -> {
                            val stack = buildList {
                                for (fontIndex in 0 until font.length()) {
                                    font.optString(fontIndex).takeIf { it.isNotBlank() }?.let { add(it) }
                                }
                            }
                            if (stack.isNotEmpty()) fonts += stack.joinToString(",")
                        }
                    }
                }
            }
            fonts.forEach { font ->
                val encodedFont = Uri.encode(font)
                listOf("0-255", "256-511").forEach { range ->
                    cacheResource(glyphTemplate.replace("{fontstack}", encodedFont).replace("{range}", range))
                }
            }
        }
        return tileSources
    }

    private fun resolveTileTemplate(
        template: String,
        sourceUrl: String,
        tileHost: String,
    ): String =
        when {
            template.startsWith("https://") -> template
            template.startsWith("/") -> tileHost.trimEnd('/') + template
            sourceUrl.isNotBlank() -> sourceUrl.substringBeforeLast("/") + "/" + template
            else -> template
        }

    private data class TileSource(
        val template: String,
        val maxZoom: Int,
    )

    private fun fetchText(url: String): String? =
        runCatching {
            val request =
                Request
                    .Builder()
                    .url(url)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.string() else null
            }
        }.getOrNull()

    private fun cacheResource(url: String) {
        runCatching {
            val request =
                Request
                    .Builder()
                    .url(url)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .build()
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) response.body?.bytes()
            }
        }
    }

    fun cacheSizeBytes(): Long = diskCache.size()

    fun resetOfflineMisses() {
        mutableOfflineMisses.value = 0
    }

    fun clear() {
        diskCache.evictAll()
    }

    fun close() {
        client.dispatcher.cancelAll()
        diskCache.close()
    }

    internal data class DownloadResult(
        val total: Int,
        val downloaded: Int,
        val failed: Int,
    )

    internal data class TileCoordinate(
        val z: Int,
        val x: Int,
        val y: Int,
    )

    companion object {
        @Volatile private var sharedInstance: MapOfflineCache? = null

        fun get(context: Context): MapOfflineCache =
            sharedInstance ?: synchronized(this) {
                sharedInstance ?: MapOfflineCache(context.applicationContext).also { sharedInstance = it }
            }

        const val VERSATILES_ORIGIN = "https://tiles.versatiles.org"
        const val MIN_DOWNLOAD_ZOOM = 0
        const val MAX_DOWNLOAD_ZOOM = 14
        const val MAX_REGION_TILES = 5000

        internal fun isTileHostUrl(
            url: String,
            tileHost: String,
        ): Boolean =
            runCatching {
                val requested = URI(url)
                val configured = URI(tileHost)
                requested.scheme == "https" &&
                    requested.host == configured.host &&
                    requested.port == configured.port
            }.getOrDefault(false)

        internal fun rewriteOrigin(
            url: String,
            tileHost: String,
        ): String =
            if (url.startsWith("$VERSATILES_ORIGIN/")) {
                tileHost.trimEnd('/') + url.removePrefix(VERSATILES_ORIGIN)
            } else {
                url
            }

        private const val CACHE_DIRECTORY = "versatiles-offline-cache"
        private const val MAX_CACHE_BYTES = 512L * 1024L * 1024L
        private const val EARTH_RADIUS_KM = 6371.0088

        internal fun tilesInCircle(
            latitude: Double,
            longitude: Double,
            radiusKm: Double,
            zoom: Int,
        ): List<TileCoordinate> {
            require(zoom in MIN_DOWNLOAD_ZOOM..MAX_DOWNLOAD_ZOOM)
            val latDelta = Math.toDegrees(radiusKm / EARTH_RADIUS_KM)
            val lonDelta = latDelta / cos(Math.toRadians(latitude)).coerceAtLeast(0.01)
            val west = (longitude - lonDelta).coerceIn(-180.0, 180.0)
            val east = (longitude + lonDelta).coerceIn(-180.0, 180.0)
            val south = (latitude - latDelta).coerceIn(-85.0, 85.0)
            val north = (latitude + latDelta).coerceIn(-85.0, 85.0)
            val minX = lonToTileX(west, zoom)
            val maxX = lonToTileX(east, zoom)
            val minY = latToTileY(north, zoom)
            val maxY = latToTileY(south, zoom)
            return buildList {
                for (x in minX..maxX) {
                    for (y in minY..maxY) {
                        val bounds = tileBounds(x, y, zoom)
                        val nearestLatitude = latitude.coerceIn(bounds.south, bounds.north)
                        val nearestLongitude = longitude.coerceIn(bounds.west, bounds.east)
                        if (distanceKm(latitude, longitude, nearestLatitude, nearestLongitude) <= radiusKm) {
                            add(TileCoordinate(zoom, x, y))
                        }
                    }
                }
            }
        }

        private fun lonToTileX(
            longitude: Double,
            zoom: Int,
        ): Int {
            val n = 2.0.pow(zoom)
            return floor((longitude + 180.0) / 360.0 * n).toInt().coerceIn(0, n.toInt() - 1)
        }

        private fun latToTileY(
            latitude: Double,
            zoom: Int,
        ): Int {
            val latRad = Math.toRadians(latitude.coerceIn(-85.05112878, 85.05112878))
            val n = 2.0.pow(zoom)
            return floor((1.0 - ln(sinh(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n)
                .toInt()
                .coerceIn(0, n.toInt() - 1)
        }

        private data class TileBounds(
            val west: Double,
            val south: Double,
            val east: Double,
            val north: Double,
        )

        private fun tileBounds(
            x: Int,
            y: Int,
            zoom: Int,
        ): TileBounds {
            val n = 2.0.pow(zoom)
            val west = x / n * 360.0 - 180.0
            val east = (x + 1) / n * 360.0 - 180.0
            val north = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * y / n))))
            val south = Math.toDegrees(atan(sinh(PI * (1.0 - 2.0 * (y + 1) / n))))
            return TileBounds(west, south, east, north)
        }

        private fun distanceKm(
            lat1: Double,
            lon1: Double,
            lat2: Double,
            lon2: Double,
        ): Double {
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a =
                sinHalf(dLat) * sinHalf(dLat) +
                    cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
                    sinHalf(dLon) * sinHalf(dLon)
            return 2.0 * EARTH_RADIUS_KM * kotlin.math.asin(kotlin.math.sqrt(a.coerceIn(0.0, 1.0)))
        }

        private fun sinHalf(value: Double) = kotlin.math.sin(value / 2.0)
    }
}
