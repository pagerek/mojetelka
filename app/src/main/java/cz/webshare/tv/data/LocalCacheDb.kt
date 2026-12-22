package cz.webshare.tv.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import cz.webshare.tv.model.CatalogItem
import cz.webshare.tv.model.MediaAvailability
import cz.webshare.tv.model.MediaType
import cz.webshare.tv.model.VideoQuality

/**
 * Lightweight native SQLite cache for Webshare availability summaries,
 * Webshare-to-TMDB mapping cache (Step 2/3), and search history (Step 3).
 * Zero external dependencies.
 */
class LocalCacheDb(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    companion object {
        private const val DB_NAME = "webshare_tv_cache.db"
        private const val DB_VERSION = 1

        const val POSITIVE_TTL_MS = 7L * 24L * 60L * 60L * 1000L // 7 days
        const val NEGATIVE_TTL_MS = 18L * 60L * 60L * 1000L // 18 hours
        const val LEGACY_TTL_MS = 6L * 60L * 60L * 1000L // 6 hours for boolean-only migrated entries
        const val TMDB_MAP_TTL_MS = 30L * 24L * 60L * 60L * 1000L // 30 days
        const val TMDB_MISS_TTL_MS = 7L * 24L * 60L * 60L * 1000L // 7 days for unmatchable Webshare titles

        private const val TABLE_AVAILABILITY = "media_availability"
        private const val TABLE_TMDB_MAP = "ws_tmdb_map"
        private const val TABLE_SEARCH_HISTORY = "search_history"
    }

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        runCatching { db.enableWriteAheadLogging() }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_AVAILABILITY (
                media_id TEXT PRIMARY KEY,
                available INTEGER NOT NULL,
                best_quality TEXT,
                has_cz_dub INTEGER NOT NULL DEFAULT 0,
                has_cz_sub INTEGER NOT NULL DEFAULT 0,
                has_en_orig INTEGER NOT NULL DEFAULT 0,
                has_hdr INTEGER NOT NULL DEFAULT 0,
                has_dv INTEGER NOT NULL DEFAULT 0,
                has_51 INTEGER NOT NULL DEFAULT 0,
                stream_count INTEGER NOT NULL DEFAULT 0,
                best_ident TEXT,
                best_size_bytes INTEGER NOT NULL DEFAULT 0,
                checked_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_media_availability_checked_at ON $TABLE_AVAILABILITY(checked_at)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_TMDB_MAP (
                norm_key TEXT PRIMARY KEY,
                tmdb_id INTEGER NOT NULL,
                media_type TEXT NOT NULL,
                title TEXT NOT NULL,
                original_title TEXT NOT NULL,
                year INTEGER,
                overview TEXT NOT NULL,
                poster_url TEXT,
                backdrop_url TEXT,
                rating REAL,
                genres_csv TEXT NOT NULL DEFAULT '',
                updated_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS idx_ws_tmdb_map_updated_at ON $TABLE_TMDB_MAP(updated_at)"
        )

        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_SEARCH_HISTORY (
                query TEXT PRIMARY KEY,
                last_used_at INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future schema migrations go here.
    }

    // -------------------------------------------------------------------------
    // Media Availability Cache
    // -------------------------------------------------------------------------

    fun getAllValidAvailability(now: Long = System.currentTimeMillis()): Map<String, MediaAvailability> {
        val result = HashMap<String, MediaAvailability>()
        runCatching {
            val positiveMinTs = now - POSITIVE_TTL_MS
            val legacyMinTs = now - LEGACY_TTL_MS
            val negativeMinTs = now - NEGATIVE_TTL_MS

            val sql = """
                SELECT media_id, available, best_quality, has_cz_dub, has_cz_sub, has_en_orig,
                       has_hdr, has_dv, has_51, stream_count, best_ident, best_size_bytes, checked_at
                FROM $TABLE_AVAILABILITY
                WHERE (available = 1 AND (best_quality IS NOT NULL OR stream_count > 0) AND checked_at >= ?)
                   OR (available = 1 AND best_quality IS NULL AND stream_count = 0 AND checked_at >= ?)
                   OR (available = 0 AND checked_at >= ?)
            """.trimIndent()

            readableDatabase.rawQuery(
                sql,
                arrayOf(positiveMinTs.toString(), legacyMinTs.toString(), negativeMinTs.toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val mediaId = cursor.getString(0)
                    val available = cursor.getInt(1) == 1
                    val bestQualityName = if (cursor.isNull(2)) null else cursor.getString(2)
                    val bestQuality = bestQualityName?.let { name ->
                        runCatching { VideoQuality.valueOf(name) }.getOrNull()
                    }
                    result[mediaId] = MediaAvailability(
                        mediaId = mediaId,
                        available = available,
                        bestQuality = bestQuality,
                        hasCzDub = cursor.getInt(3) == 1,
                        hasCzSub = cursor.getInt(4) == 1,
                        hasEnOrig = cursor.getInt(5) == 1,
                        hasHdr = cursor.getInt(6) == 1,
                        hasDolbyVision = cursor.getInt(7) == 1,
                        hasSurround51 = cursor.getInt(8) == 1,
                        streamCount = cursor.getInt(9),
                        bestIdent = if (cursor.isNull(10)) null else cursor.getString(10),
                        bestSizeBytes = cursor.getLong(11),
                        checkedAt = cursor.getLong(12)
                    )
                }
            }
        }
        return result
    }

    fun upsertAvailability(entry: MediaAvailability) {
        upsertAvailabilityBatch(listOf(entry))
    }

    fun upsertAvailabilityBatch(entries: Collection<MediaAvailability>) {
        if (entries.isEmpty()) return
        runCatching {
            val db = writableDatabase
            db.beginTransaction()
            try {
                for (entry in entries) {
                    val values = ContentValues().apply {
                        put("media_id", entry.mediaId)
                        put("available", if (entry.available) 1 else 0)
                        if (entry.bestQuality != null) {
                            put("best_quality", entry.bestQuality.name)
                        } else {
                            putNull("best_quality")
                        }
                        put("has_cz_dub", if (entry.hasCzDub) 1 else 0)
                        put("has_cz_sub", if (entry.hasCzSub) 1 else 0)
                        put("has_en_orig", if (entry.hasEnOrig) 1 else 0)
                        put("has_hdr", if (entry.hasHdr) 1 else 0)
                        put("has_dv", if (entry.hasDolbyVision) 1 else 0)
                        put("has_51", if (entry.hasSurround51) 1 else 0)
                        put("stream_count", entry.streamCount)
                        if (entry.bestIdent != null) {
                            put("best_ident", entry.bestIdent)
                        } else {
                            putNull("best_ident")
                        }
                        put("best_size_bytes", entry.bestSizeBytes)
                        put("checked_at", entry.checkedAt)
                    }
                    db.insertWithOnConflict(
                        TABLE_AVAILABILITY,
                        null,
                        values,
                        SQLiteDatabase.CONFLICT_REPLACE
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    fun pruneExpiredAvailability(now: Long = System.currentTimeMillis()) {
        runCatching {
            val positiveMinTs = now - POSITIVE_TTL_MS
            val legacyMinTs = now - LEGACY_TTL_MS
            val negativeMinTs = now - NEGATIVE_TTL_MS
            writableDatabase.delete(
                TABLE_AVAILABILITY,
                "(available = 1 AND (best_quality IS NOT NULL OR stream_count > 0) AND checked_at < ?) " +
                    "OR (available = 1 AND best_quality IS NULL AND stream_count = 0 AND checked_at < ?) " +
                    "OR (available = 0 AND checked_at < ?)",
                arrayOf(positiveMinTs.toString(), legacyMinTs.toString(), negativeMinTs.toString())
            )
        }
    }

    fun clearAvailability() {
        runCatching {
            writableDatabase.delete(TABLE_AVAILABILITY, null, null)
        }
    }

    fun migrateLegacyAvailability(
        legacy: Map<String, Boolean>,
        now: Long = System.currentTimeMillis()
    ) {
        if (legacy.isEmpty()) return
        val converted = legacy.map { (id, ok) ->
            MediaAvailability(
                mediaId = id,
                available = ok,
                bestQuality = null,
                streamCount = 0,
                checkedAt = now
            )
        }
        upsertAvailabilityBatch(converted)
    }

    // -------------------------------------------------------------------------
    // Webshare -> TMDB Mapping Cache (foundation for Step 2 & Step 3)
    // -------------------------------------------------------------------------

    fun getTmdbMapping(
        normKey: String,
        now: Long = System.currentTimeMillis()
    ): CatalogItem? {
        return runCatching {
            val minTs = now - TMDB_MAP_TTL_MS
            readableDatabase.rawQuery(
                """
                SELECT tmdb_id, media_type, title, original_title, year, overview,
                       poster_url, backdrop_url, rating, genres_csv
                FROM $TABLE_TMDB_MAP
                WHERE norm_key = ? AND tmdb_id > 0 AND updated_at >= ?
                LIMIT 1
                """.trimIndent(),
                arrayOf(normKey, minTs.toString())
            ).use { cursor ->
                if (!cursor.moveToFirst()) return@runCatching null
                val tmdbId = cursor.getInt(0)
                val type = runCatching { MediaType.valueOf(cursor.getString(1)) }
                    .getOrDefault(MediaType.MOVIE)
                val title = cursor.getString(2)
                val originalTitle = cursor.getString(3)
                val year = if (cursor.isNull(4)) null else cursor.getInt(4)
                val overview = cursor.getString(5)
                val posterUrl = if (cursor.isNull(6)) null else cursor.getString(6)
                val backdropUrl = if (cursor.isNull(7)) null else cursor.getString(7)
                val rating = if (cursor.isNull(8)) null else cursor.getDouble(8)
                val genresCsv = cursor.getString(9).orEmpty()
                val genres = genresCsv.split("|").filter { it.isNotBlank() }

                CatalogItem(
                    id = "tmdb_${type.name.lowercase()}_$tmdbId",
                    tmdbId = tmdbId,
                    type = type,
                    title = title,
                    originalTitle = originalTitle,
                    year = year,
                    overview = overview,
                    posterUrl = posterUrl,
                    backdropUrl = backdropUrl,
                    rating = rating,
                    genres = genres
                )
            }
        }.getOrNull()
    }

    fun upsertTmdbMapping(
        normKey: String,
        item: CatalogItem,
        now: Long = System.currentTimeMillis()
    ) {
        val tmdbId = item.tmdbId ?: return
        runCatching {
            val values = ContentValues().apply {
                put("norm_key", normKey)
                put("tmdb_id", tmdbId)
                put("media_type", item.type.name)
                put("title", item.title)
                put("original_title", item.originalTitle)
                if (item.year != null) put("year", item.year) else putNull("year")
                put("overview", item.overview)
                if (item.posterUrl != null) put("poster_url", item.posterUrl) else putNull("poster_url")
                if (item.backdropUrl != null) put("backdrop_url", item.backdropUrl) else putNull("backdrop_url")
                if (item.rating != null) put("rating", item.rating) else putNull("rating")
                put("genres_csv", item.genres.joinToString("|"))
                put("updated_at", now)
            }
            writableDatabase.insertWithOnConflict(
                TABLE_TMDB_MAP,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    fun isTmdbMissCached(
        normKey: String,
        now: Long = System.currentTimeMillis()
    ): Boolean {
        return runCatching {
            val minTs = now - TMDB_MISS_TTL_MS
            readableDatabase.rawQuery(
                "SELECT 1 FROM $TABLE_TMDB_MAP WHERE norm_key = ? AND tmdb_id = -1 AND updated_at >= ? LIMIT 1",
                arrayOf(normKey, minTs.toString())
            ).use { cursor ->
                cursor.moveToFirst()
            }
        }.getOrDefault(false)
    }

    fun upsertTmdbMiss(
        normKey: String,
        now: Long = System.currentTimeMillis()
    ) {
        runCatching {
            val values = ContentValues().apply {
                put("norm_key", normKey)
                put("tmdb_id", -1)
                put("media_type", "NONE")
                put("title", "")
                put("original_title", "")
                putNull("year")
                put("overview", "")
                putNull("poster_url")
                putNull("backdrop_url")
                putNull("rating")
                put("genres_csv", "")
                put("updated_at", now)
            }
            writableDatabase.insertWithOnConflict(
                TABLE_TMDB_MAP,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    // -------------------------------------------------------------------------
    // Search History (foundation for Step 3)
    // -------------------------------------------------------------------------

    fun getRecentSearches(limit: Int = 12): List<String> {
        val results = mutableListOf<String>()
        runCatching {
            readableDatabase.rawQuery(
                "SELECT query FROM $TABLE_SEARCH_HISTORY ORDER BY last_used_at DESC LIMIT ?",
                arrayOf(limit.toString())
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    results.add(cursor.getString(0))
                }
            }
        }
        return results
    }

    fun recordSearchQuery(query: String, now: Long = System.currentTimeMillis()) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        runCatching {
            val values = ContentValues().apply {
                put("query", trimmed)
                put("last_used_at", now)
            }
            writableDatabase.insertWithOnConflict(
                TABLE_SEARCH_HISTORY,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        }
    }

    fun clearSearchHistory() {
        runCatching {
            writableDatabase.delete(TABLE_SEARCH_HISTORY, null, null)
        }
    }
}
