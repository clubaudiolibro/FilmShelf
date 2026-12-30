/*
 * FilmShelf: personal film diary, based on Seenema by Sitavi (GPL-3.0-or-later).
 * Copyright (C) 2026 Sitavi
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package it.clubaudiolibro.filmshelf

import android.content.Context
import java.io.File
import java.io.IOException

object Status {
    const val SEEN = "seen"
    const val WATCHLIST = "watchlist"
}

data class SeenItem(
    val id: String, // TMDB film id, e.g. "603"
    val mediaType: String, // always "movie" in FilmShelf
    val title: String,
    val year: String,
    val posterUrl: String,
    val status: String, // Status.SEEN or Status.WATCHLIST
    val rating: Int, // in half points: 1..20 is 0.5..10, 0 if unrated / watchlist
    val note: String,
    val addedAt: String, // ISO-8601 local date-time: when seen, or when put in Watch later
    val originalTitle: String = "",
    val tags: List<String> = emptyList(),
    val runtime: Int = 0, // minutes, 0 if not known yet
    val genres: List<String> = emptyList(),
    // who suggested the film: shown and edited only while it is in Watch later
    val recommendedBy: List<String> = emptyList(),
    val releaseDate: String = "", // yyyy-MM-dd in Italian cinemas, else anywhere; kept for Watch later films
)

/**
 * The same films with [old] called [new] wherever it was among who suggested
 * them, seen films included; a null [new] takes the name off. A film that had
 * both names keeps one.
 */
fun List<SeenItem>.replacePerson(old: String, new: String?): List<SeenItem> = map { item ->
    if (old !in item.recommendedBy) item
    else item.copy(recommendedBy = item.recommendedBy.mapNotNull { if (it == old) new else it }.distinct())
}

/** A rating in half points as people read it: 17 -> "8.5", 16 -> "8". */
fun formatRating(half: Int): String =
    if (half % 2 == 0) (half / 2).toString() else "${half / 2}.5"

/** "2026-12-14..." -> "14-12-2026", the way FilmShelf shows dates. */
fun displayDate(iso: String): String {
    val d = iso.take(10).split('-')
    return if (d.size == 3) "${d[2]}-${d[1]}-${d[0]}" else iso
}

/**
 * Persists the list as a CSV in Android/media/it.clubaudiolibro.filmshelf/
 * (user-visible through any file manager, like WhatsApp's media folder).
 */
class SeenStore(private val context: Context) {

    @Suppress("DEPRECATION")
    val file: File by lazy {
        val dir = context.externalMediaDirs.firstOrNull()?.takeIf { it.exists() || it.mkdirs() }
            ?: context.filesDir
        File(dir, "filmshelf.csv")
    }

    /**
     * The same list again, in the app's own storage, where file managers and
     * cleaning apps can't reach it: it brings the films back if [file] vanishes.
     */
    private val copy: File get() = File(context.filesDir, "filmshelf-copia.csv")

    /**
     * The saved list. When the file is gone, empty or makes no sense, the films
     * come back from [copy]; without a copy either, it is an empty list. A file
     * that isn't a film list at all is moved aside first. Throws when the list is
     * there but can't be read, so that nobody mistakes it for an empty one and
     * saves over it.
     */
    fun load(): Loaded = synchronized(LOCK) {
        // the shared storage is not there right now: the real list may well be, on it
        if (file.parentFile == context.filesDir && !file.exists() && copy.exists()) {
            throw IOException("shared storage not available")
        }
        val bytes = if (file.exists()) file.readBytes() else ByteArray(0)
        val text = String(bytes)
        val items = parseItems(text)
        if (items.isNotEmpty()) {
            // a copy that can't be written must not keep the list from opening
            runCatching { if (!copy.exists() || !copy.readBytes().contentEquals(bytes)) write(copy, bytes) }
            return Loaded(items, null)
        }
        // every layout has a poster column: without it this is not a film list
        val damaged = text.isNotBlank() && "poster_" !in text.substringBefore('\n')
        val aside = if (damaged) File(file.parentFile, "filmshelf-illeggibile-${System.currentTimeMillis()}.csv") else null
        if (aside != null && !file.renameTo(aside)) throw IOException("damaged list could not be set aside")
        val copied = if (copy.exists()) copy.readBytes() else ByteArray(0)
        val restored = parseItems(String(copied))
        if (restored.isNotEmpty()) runCatching { write(file, copied) } // else the next save writes it
        Loaded(restored, aside?.name, restored = restored.isNotEmpty())
    }

    /**
     * What [load] found; [setAside] is the new name of a file that made no sense,
     * [restored] says that the films come from the app's own copy.
     */
    class Loaded(val items: List<SeenItem>, val setAside: String?, val restored: Boolean = false)

    /** The list to send to Drive, from the copy when the file is gone; null when no film is in either. */
    fun bytesForBackup(): ByteArray? = synchronized(LOCK) {
        listOf(file, copy).firstNotNullOfOrNull { f ->
            if (f.exists()) f.readBytes().takeIf { parseItems(String(it)).isNotEmpty() } else null
        }
    }

    /** Parses the FilmShelf layout and Seenema's older ones; rows it can't understand are skipped. */
    fun parseItems(input: String): List<SeenItem> {
        val text = input.removePrefix("\uFEFF")
        val firstLine = text.substringBefore('\n')
        if ("tmdb_id" in firstLine && "titolo_it" in firstLine) return parseWebExport(text)
        val rows = parseCsv(text)
        val header = rows.firstOrNull().orEmpty().map { it.trim().lowercase() }
        if ("original_title" in header) {
            val col = header.withIndex().associate { (i, name) -> name to i }
            fun List<String>.at(name: String) = col[name]?.let { getOrNull(it) }.orEmpty()
            return rows.drop(1).mapNotNull { row ->
                val id = row.at("id")
                if (id.isBlank()) return@mapNotNull null
                SeenItem(
                    id = id,
                    mediaType = row.at("type").ifBlank { "movie" },
                    title = row.at("title"),
                    year = row.at("year"),
                    posterUrl = row.at("poster_url"),
                    status = if (row.at("status") == Status.WATCHLIST) Status.WATCHLIST else Status.SEEN,
                    rating = parseRating(row.at("rating")),
                    note = row.at("note"),
                    addedAt = row.at("date").ifBlank { row.at("added_at") },
                    originalTitle = row.at("original_title"),
                    tags = splitList(row.at("tags")),
                    runtime = row.at("runtime").toIntOrNull() ?: 0,
                    genres = splitList(row.at("genres")),
                    recommendedBy = splitList(row.at("recommended_by")),
                    releaseDate = row.at("release_date"),
                )
            }
        }
        // Seenema: id,type,title,year,poster_url,status,rating(1-5 stars),note,added_at,...
        return rows.drop(1).mapNotNull { row ->
            if (row.size < 9 || row[0].isBlank()) return@mapNotNull null
            SeenItem(
                row[0], row[1], row[2], row[3], row[4],
                if (row[5] == Status.WATCHLIST) Status.WATCHLIST else Status.SEEN,
                (row[6].toIntOrNull() ?: 0) * 4, // five stars become ten out of ten
                row[7], row[8],
            )
        }
    }

    /**
     * The export of FilmShelf web (the toolkit version): semicolons, Italian
     * column names, "7,5" ratings and "Cinema | Casa" lists.
     */
    private fun parseWebExport(text: String): List<SeenItem> {
        val rows = parseCsv(text, ';')
        val header = rows.firstOrNull().orEmpty().map { it.trim().lowercase() }
        val col = header.withIndex().associate { (i, name) -> name to i }
        fun List<String>.at(name: String) = col[name]?.let { getOrNull(it) }?.trim().orEmpty()
        return rows.drop(1).mapNotNull { row ->
            val id = row.at("tmdb_id")
            if (id.isBlank()) return@mapNotNull null
            val watchlist = row.at("stato") == "watchlist"
            val seenOn = row.at("data_visione").take(10)
            val created = row.at("creato_il").take(19)
            SeenItem(
                id = id,
                mediaType = "movie",
                title = row.at("titolo_it").ifBlank { row.at("titolo_originale") },
                year = row.at("anno"),
                posterUrl = row.at("poster_path").takeIf { it.startsWith("/") }
                    ?.let { "https://image.tmdb.org/t/p/original$it" }.orEmpty(),
                status = if (watchlist) Status.WATCHLIST else Status.SEEN,
                rating = if (watchlist) 0 else parseRating(row.at("voto")),
                note = row.at("note"),
                addedAt = when {
                    !watchlist && seenOn.length == 10 -> "${seenOn}T12:00:00"
                    created.length >= 10 -> created
                    else -> java.time.LocalDateTime.now().withNano(0).toString()
                },
                originalTitle = row.at("titolo_originale"),
                tags = splitList(row.at("luoghi")),
                runtime = row.at("durata_min").toIntOrNull() ?: 0,
                genres = splitList(row.at("generi")),
            )
        }
    }

    /** "8.5" or "8,5" -> 17 half points; anything else is unrated. */
    private fun parseRating(value: String): Int {
        val v = value.trim().replace(',', '.').toDoubleOrNull() ?: return 0
        return (v * 2).toInt().coerceIn(0, 20)
    }

    private fun splitList(value: String): List<String> =
        value.split('|').map { it.trim() }.filter { it.isNotEmpty() }

    /** Saves the whole list, and its copy. False when the list could not be saved. */
    fun save(items: List<SeenItem>): Boolean = synchronized(LOCK) {
        try {
            val sb = StringBuilder(
                "id,type,title,original_title,year,poster_url,status,rating,note,date,tags,runtime,genres,recommended_by,release_date\r\n"
            )
            for (item in items) {
                sb.append(
                    listOf(
                        item.id, item.mediaType, item.title, item.originalTitle, item.year,
                        item.posterUrl, item.status,
                        if (item.rating > 0) formatRating(item.rating) else "",
                        item.note, item.addedAt, item.tags.joinToString("|"),
                        if (item.runtime > 0) item.runtime.toString() else "",
                        item.genres.joinToString("|"),
                        item.recommendedBy.joinToString("|"),
                        item.releaseDate,
                    ).joinToString(",") { esc(it) }
                ).append("\r\n")
            }
            val bytes = sb.toString().toByteArray()
            write(file, bytes)
            runCatching { write(copy, bytes) } // the list itself is safe: the next save tries again
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Writes beside [target], then swaps the two: if the phone dies halfway, the
     * previous content is still there, complete.
     */
    private fun write(target: File, bytes: ByteArray) {
        val fresh = File(target.parentFile, "${target.name}.tmp")
        try {
            fresh.outputStream().use {
                it.write(bytes)
                it.fd.sync() // on the disk for real before it takes the old one's place
            }
            if (!fresh.renameTo(target)) throw IOException("rename failed")
        } catch (e: Exception) {
            fresh.delete()
            throw e
        }
    }

    private companion object {
        // shared by every SeenStore, as they all write the same file
        val LOCK = Any()
    }

    private fun esc(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' })
            "\"" + value.replace("\"", "\"\"") + "\""
        else value

    private fun parseCsv(text: String, separator: Char = ','): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var row = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                when {
                    c == '"' && i + 1 < text.length && text[i + 1] == '"' -> { field.append('"'); i++ }
                    c == '"' -> inQuotes = false
                    else -> field.append(c)
                }
            } else when (c) {
                '"' -> inQuotes = true
                separator -> { row.add(field.toString()); field.setLength(0) }
                '\r' -> {}
                '\n' -> { row.add(field.toString()); field.setLength(0); rows.add(row); row = mutableListOf() }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || row.isNotEmpty()) { row.add(field.toString()); rows.add(row) }
        return rows
    }
}
