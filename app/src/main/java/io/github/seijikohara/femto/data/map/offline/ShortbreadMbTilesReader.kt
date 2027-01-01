package io.github.seijikohara.femto.data.map.offline

import android.database.sqlite.SQLiteDatabase
import android.util.LruCache
import java.io.Closeable
import java.io.File

/**
 * Read-only adapter for a downloaded Shortbread MBTiles file.
 *
 * MBTiles stores rows in TMS order while MapLibre requests XYZ rows. Shortbread's compressed vector payloads are
 * converted to the OpenMapTiles layer schema already consumed by Femto's bundled MapLibre styles.
 */
internal class ShortbreadMbTilesReader(
    file: File,
    cacheBytes: Int = DEFAULT_CACHE_BYTES,
) : Closeable {
    private val database = openValidatedDatabase(file, cacheBytes)

    /** Zoom limits declared by the MBTiles metadata table, with the Geofabrik Shortbread defaults as fallback. */
    val minZoom: Int = database.metadataZoomOrNull("minzoom")?.coerceIn(0, 22) ?: 0
    val maxZoom: Int = database.metadataZoomOrNull("maxzoom")?.coerceIn(minZoom, 22) ?: maxOf(minZoom, 14)
    private val cache = object : LruCache<String, ByteArray>(cacheBytes) {
        override fun sizeOf(
            key: String,
            value: ByteArray,
        ): Int = value.size.coerceAtLeast(1)
    }

    /** Returns a converted vector tile, or null when the requested tile is not stored or cannot be decoded. */
    @Synchronized
    fun tileOrNull(
        zoom: Int,
        x: Int,
        xyzY: Int,
    ): ByteArray? {
        if (zoom !in 0..22) return null
        val side = 1 shl zoom
        if (x !in 0 until side || xyzY !in 0 until side) return null
        val key = "$zoom/$x/$xyzY"
        cache.get(key)?.let { return it }

        val tmsY = side - 1 - xyzY
        val raw = database
            .rawQuery(
                "SELECT tile_data FROM tiles WHERE zoom_level = ? AND tile_column = ? AND tile_row = ? LIMIT 1",
                arrayOf(zoom.toString(), x.toString(), tmsY.toString()),
            ).use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getBlob(0) else null
            } ?: return null

        val converted = ShortbreadConverter.convertOrNull(zoom, raw)?.takeIf { it.isNotEmpty() } ?: return null
        cache.put(key, converted)
        return converted
    }

    @Synchronized
    override fun close() {
        cache.evictAll()
        if (database.isOpen) database.close()
    }

    private companion object {
        const val DEFAULT_CACHE_BYTES = 8 * 1024 * 1024

        fun openValidatedDatabase(
            file: File,
            cacheBytes: Int,
        ): SQLiteDatabase {
            require(cacheBytes > 0) { "Tile cache size must be positive" }
            require(file.isFile) { "MBTiles file does not exist" }
            val database = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            return try {
                val hasTiles =
                    database
                        .rawQuery(
                            "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = 'tiles'",
                            null,
                        ).use { it.moveToFirst() }
                require(hasTiles) { "MBTiles file has no tiles table" }
                database
            } catch (failure: Throwable) {
                database.close()
                throw failure
            }
        }
    }
}

/** Read a standard MBTiles zoom metadata value without making metadata mandatory. */
private fun SQLiteDatabase.metadataZoomOrNull(name: String): Int? =
    runCatching {
        rawQuery(
            "SELECT value FROM metadata WHERE name = ? LIMIT 1",
            arrayOf(name),
        ).use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0).toIntOrNull() else null
        }
    }.getOrNull()
