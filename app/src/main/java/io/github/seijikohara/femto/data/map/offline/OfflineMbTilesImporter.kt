package io.github.seijikohara.femto.data.map.offline

import android.content.ContentResolver
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Imports a user-selected vector MBTiles document into app-private storage.
 *
 * The source URI is only read through ContentResolver; no storage permission or persisted URI grant is needed
 * after the copy. The temporary copy is validated before it is atomically renamed into the region directory.
 */
internal class OfflineMbTilesImporter(
    private val resolver: ContentResolver,
    private val regionsDirectory: File,
) {
    fun import(
        uri: Uri,
        displayName: String?,
    ): ImportedMbTiles {
        require(uri.scheme == "content" || uri.scheme == "file") { "Unsupported map document" }
        if (!regionsDirectory.exists() && !regionsDirectory.mkdirs()) {
            throw IOException("Could not create offline map directory")
        }
        val temporary = File.createTempFile("mbtiles-import-", ".part", regionsDirectory)
        try {
            val input = resolver.openInputStream(uri) ?: throw IOException("Could not open selected map file")
            input.use { source -> temporary.outputStream().buffered().use { output -> source.copyTo(output) } }
            if (temporary.length() == 0L) throw IOException("Selected map file is empty")

            val metadata = readAndValidate(temporary)
            val digest = MessageDigest.getInstance("SHA-256")
            temporary.inputStream().buffered().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            val id = "import-" + digest.digest().take(8).joinToString("") { "%02x".format(it) }
            val target = File(regionsDirectory, regionFileKey(id) + ".mbtiles")
            if (target.exists()) throw IOException("This map package is already imported")
            if (!temporary.renameTo(target)) throw IOException("Could not store imported map package")

            return ImportedMbTiles(
                id = id,
                name = displayName
                    ?.substringBeforeLast('.', displayName)
                    ?.take(80)
                    ?.takeIf(String::isNotBlank) ?: "Imported offline map",
                file = target,
                sizeBytes = target.length(),
                polygon = listOf(
                    listOf(
                        metadata.bounds[0],
                        metadata.bounds[1],
                        metadata.bounds[2],
                        metadata.bounds[1],
                        metadata.bounds[2],
                        metadata.bounds[3],
                        metadata.bounds[0],
                        metadata.bounds[3],
                        metadata.bounds[0],
                        metadata.bounds[1],
                    ),
                ),
                minZoom = metadata.minZoom,
                maxZoom = metadata.maxZoom,
            )
        } finally {
            temporary.delete()
        }
    }

    private fun readAndValidate(file: File): Metadata {
        val database = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        return database.use {
            val tables = it
                .rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table'",
                    null,
                ).use { cursor ->
                    buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
                }
            if ("tiles" !in tables || "metadata" !in tables) {
                throw IOException("File is not a supported MBTiles database")
            }
            val tileCount = it.rawQuery("SELECT COUNT(*) FROM tiles", null).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            }
            if (tileCount <= 0L) throw IOException("MBTiles package contains no map tiles")

            val values = it.rawQuery("SELECT name, value FROM metadata", null).use { cursor ->
                buildMap {
                    while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1))
                }
            }
            val format = values["format"]?.lowercase()
            if (format != "pbf" && format != "mvt") {
                throw IOException("Only vector MBTiles packages (PBF/MVT) are supported")
            }
            val bounds = values["bounds"]?.split(',')?.mapNotNull(String::toDoubleOrNull)
            if (bounds == null || bounds.size != 4 ||
                bounds.any { !it.isFinite() } ||
                bounds[0] < -180.0 || bounds[2] > 180.0 ||
                bounds[1] < -85.051129 || bounds[3] > 85.051129 ||
                bounds[0] >= bounds[2] || bounds[1] >= bounds[3]
            ) {
                throw IOException("MBTiles package has missing or invalid geographic bounds")
            }
            val minZoom = values["minzoom"]?.toIntOrNull()?.coerceIn(0, 22) ?: 0
            val maxZoom = values["maxzoom"]?.toIntOrNull()?.coerceIn(minZoom, 22) ?: 14.coerceAtLeast(minZoom)
            Metadata(bounds, minZoom, maxZoom)
        }
    }

    private data class Metadata(
        val bounds: List<Double>,
        val minZoom: Int,
        val maxZoom: Int,
    )
}

internal data class ImportedMbTiles(
    val id: String,
    val name: String,
    val file: File,
    val sizeBytes: Long,
    /** One closed longitude/latitude ring derived from the MBTiles bounds metadata. */
    val polygon: List<List<Double>>,
    val minZoom: Int,
    val maxZoom: Int,
)
