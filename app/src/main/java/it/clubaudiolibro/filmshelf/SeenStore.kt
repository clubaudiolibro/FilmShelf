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
    val rating: Int, // 1..5 stars, 0 if unrated / watchlist
    val note: String,
    val addedAt: String, // ISO-8601 local date-time, sorts lexicographically
    // empty for films and series; for an episode, the series it belongs to
    // plus its place in the run, e.g. "tt0903747:S1E1"
    val partOf: String = "",
) {
    /** The series an episode belongs to; empty on a film or a series row. */
    val seriesId: String get() = partOf.substringBefore(':', "")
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

    fun load(): List<SeenItem> {
        if (!file.exists()) return emptyList()
        return try {
            parseItems(file.readText())
        } catch (e: Exception) {
            emptyList()
        }
    }

    /** Parses current and older CSV layouts; rows it can't understand are skipped. */
    fun parseItems(text: String): List<SeenItem> =
        parseCsv(text).drop(1).mapNotNull { row ->
            when {
                // id,type,title,year,poster_url,status,rating,note,added_at,part_of,tracked
                row.size >= 9 && row[0].isNotBlank() -> SeenItem(
                    row[0], row[1], row[2], row[3], row[4],
                    if (row[5] == Status.WATCHLIST) Status.WATCHLIST else Status.SEEN,
                    row[6].toIntOrNull() ?: 0, row[7], row[8],
                    partOf = row.getOrElse(9) { "" },
                )
                // id,type,title,year,poster_url,rating,added_at
                row.size == 7 && row[0].isNotBlank() -> SeenItem(
                    row[0], row[1], row[2], row[3], row[4],
                    Status.SEEN, row[5].toIntOrNull() ?: 0, "", row[6],
                )
                // id,type,title,year,poster_url,added_at
                row.size == 6 && row[0].isNotBlank() -> SeenItem(
                    row[0], row[1], row[2], row[3], row[4], Status.SEEN, 0, "", row[5],
                )
                else -> null
            }
        }

    @Synchronized
    fun save(items: List<SeenItem>) {
        try {
            val sb = StringBuilder("id,type,title,year,poster_url,status,rating,note,added_at,part_of,tracked\r\n")
            for (item in items) {
                sb.append(
                    listOf(
                        item.id, item.mediaType, item.title, item.year, item.posterUrl,
                        item.status,
                        // empty (not "0") when unrated, so exported data can't be
                        // read as a zero-out-of-five rating
                        if (item.rating > 0) item.rating.toString() else "",
                        item.note, item.addedAt, item.partOf, "",
                    ).joinToString(",") { esc(it) }
                ).append("\r\n")
            }
            file.writeText(sb.toString())
        } catch (_: Exception) {
        }
    }

    private fun esc(value: String): String =
        if (value.any { it == ',' || it == '"' || it == '\n' || it == '\r' })
            "\"" + value.replace("\"", "\"\"") + "\""
        else value

    private fun parseCsv(text: String): List<List<String>> {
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
                ',' -> { row.add(field.toString()); field.setLength(0) }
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
