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

import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.util.Locale

// The screens read these shapes, which first came from IMDb's answers; FilmShelf
// fills them from TMDB instead, so only this file knows where the data comes from.

// ---------- Search ----------

@Serializable
data class SuggestImage(@SerialName("imageUrl") val imageUrl: String? = null)

@Serializable
data class SuggestItem(
    val id: String = "",
    val l: String = "", // display title / name
    val kind: String = "movie", // "movie" or "person"
    val s: String? = null, // a person's department, or a film's original title
    val y: Int? = null,
    val i: SuggestImage? = null,
) {
    val isPerson: Boolean get() = kind == "person"
    val mediaType: String get() = "movie"
    val year: String get() = y?.toString() ?: ""
}

// ---------- Details ----------

@Serializable data class GqlText(val text: String = "")
@Serializable data class GqlPlainText(val plainText: String? = null)
@Serializable data class GqlImage(val url: String? = null)
@Serializable data class GqlYear(val year: Int? = null)
@Serializable data class GqlPlot(val plotText: GqlPlainText? = null)
@Serializable data class GqlRatings(val aggregateRating: Double? = null)
@Serializable data class GqlRuntime(val seconds: Int? = null)
@Serializable data class GqlGenre(val text: String = "")
@Serializable data class GqlGenres(val genres: List<GqlGenre> = emptyList())
@Serializable data class GqlTitleType(val id: String = "")
@Serializable data class GqlCharacter(val name: String = "")

@Serializable
data class GqlName(
    val id: String = "",
    val nameText: GqlText? = null,
    val primaryImage: GqlImage? = null,
)

@Serializable data class GqlCategory(val id: String = "", val text: String = "")

@Serializable
data class GqlCastNode(
    val name: GqlName? = null,
    val characters: List<GqlCharacter>? = null,
    val jobs: List<GqlText>? = null,
    val category: GqlCategory? = null,
) {
    /** Character(s) for cast, specific job(s) for crew, empty when there is neither. */
    val roleText: String
        get() = characters?.mapNotNull { it.name.ifBlank { null } }?.joinToString(", ")
            ?.ifBlank { null }
            ?: jobs?.mapNotNull { it.text.ifBlank { null } }?.joinToString(", ")
            ?: ""
}

@Serializable
data class GqlPrincipalCredit(
    val category: GqlCategory? = null,
    val credits: List<GqlCastNode> = emptyList(),
)

@Serializable data class GqlCastEdge(val node: GqlCastNode? = null)
@Serializable data class GqlCastCredits(val edges: List<GqlCastEdge> = emptyList())

@Serializable
data class GqlTitle(
    val id: String = "",
    val titleText: GqlText? = null,
    val originalTitle: String? = null,
    val titleType: GqlTitleType? = null,
    val releaseYear: GqlYear? = null,
    val releaseDate: String? = null, // yyyy-MM-dd
    val plot: GqlPlot? = null,
    val ratingsSummary: GqlRatings? = null,
    val runtime: GqlRuntime? = null,
    val genres: GqlGenres? = null,
    val primaryImage: GqlImage? = null,
    val credits: GqlCastCredits? = null,
    val principalCredits: List<GqlPrincipalCredit> = emptyList(),
    val youtubeKey: String? = null,
) {
    val displayTitle: String get() = titleText?.text ?: ""
    val yearText: String get() = releaseYear?.year?.toString() ?: ""

    /** The original title, only when it differs from the one shown. */
    val otherTitle: String?
        get() = originalTitle?.takeIf { it.isNotBlank() && !it.equals(displayTitle, ignoreCase = true) }
}

@Serializable data class GqlProfession(val category: GqlText? = null)
@Serializable data class GqlBio(val text: GqlPlainText? = null)
@Serializable data class GqlFilmNode(val title: GqlTitle? = null)
@Serializable data class GqlFilmEdge(val node: GqlFilmNode? = null)
@Serializable data class GqlFilmCredits(val edges: List<GqlFilmEdge> = emptyList())

@Serializable
data class GqlPerson(
    val id: String = "",
    val nameText: GqlText? = null,
    val primaryImage: GqlImage? = null,
    val primaryProfessions: List<GqlProfession> = emptyList(),
    val bio: GqlBio? = null,
    val birthYear: Int? = null,
    val credits: GqlFilmCredits? = null,
)

// ---------- TMDB answers ----------

@Serializable
private data class TSearchResult(
    val id: Long = 0,
    @SerialName("media_type") val mediaType: String = "",
    val title: String? = null,
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
    val name: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    @SerialName("known_for_department") val department: String? = null,
    val popularity: Double = 0.0,
    val overview: String? = null,
)

@Serializable
private data class TSearch(
    val results: List<TSearchResult> = emptyList(),
    @SerialName("total_pages") val totalPages: Int = 1,
)
@Serializable private data class TGenre(val name: String = "")

@Serializable
private data class TCast(
    val id: Long = 0,
    val name: String = "",
    val character: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    val order: Int = 0,
)

@Serializable
private data class TCrew(
    val id: Long = 0,
    val name: String = "",
    val job: String = "",
    val department: String = "",
    @SerialName("profile_path") val profilePath: String? = null,
)

@Serializable
private data class TCredits(
    val cast: List<TCast> = emptyList(),
    val crew: List<TCrew> = emptyList(),
)

@Serializable
private data class TVideo(
    val key: String = "",
    val site: String = "",
    val type: String = "",
    val official: Boolean = false,
    @SerialName("iso_639_1") val language: String? = null,
)

@Serializable private data class TVideos(val results: List<TVideo> = emptyList())

@Serializable
private data class TMovie(
    val id: Long = 0,
    val title: String = "",
    @SerialName("original_title") val originalTitle: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    val overview: String? = null,
    @SerialName("vote_average") val voteAverage: Double? = null,
    val runtime: Int? = null,
    val genres: List<TGenre> = emptyList(),
    @SerialName("poster_path") val posterPath: String? = null,
    val credits: TCredits? = null,
    val videos: TVideos? = null,
    @SerialName("release_dates") val releases: TReleases? = null,
)

@Serializable private data class TReleases(val results: List<TCountryReleases> = emptyList())

@Serializable
private data class TCountryReleases(
    @SerialName("iso_3166_1") val country: String = "",
    @SerialName("release_dates") val dates: List<TRelease> = emptyList(),
)

@Serializable
private data class TRelease(
    @SerialName("release_date") val date: String = "",
    val type: Int = 0, // 1 premiere, 2 limited, 3 theatrical, then digital, physical and TV
)

@Serializable
private data class TMovieCredit(
    val id: Long = 0,
    val title: String = "",
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("poster_path") val posterPath: String? = null,
)

@Serializable
private data class TMovieCredits(
    val cast: List<TMovieCredit> = emptyList(),
    val crew: List<TMovieCredit> = emptyList(),
)

@Serializable
private data class TPerson(
    val id: Long = 0,
    val name: String = "",
    val biography: String? = null,
    val birthday: String? = null,
    @SerialName("known_for_department") val department: String? = null,
    @SerialName("profile_path") val profilePath: String? = null,
    @SerialName("movie_credits") val movieCredits: TMovieCredits? = null,
)

// ---------- Client ----------

object Tmdb {
    /** Title kinds worth listing in a filmography: FilmShelf tracks films only. */
    val listableTypes = setOf("movie")

    private const val API = "https://api.themoviedb.org/3"
    private const val IMAGES = "https://image.tmdb.org/t/p/original"

    @Volatile
    private var client = OkHttpClient()

    // films opened lately, ready at once when coming back to them
    private val titles = LruCache<String, GqlTitle>(60)

    /**
     * Keeps the pages of films and people on the phone: for a day they open
     * without asking TMDB again, and later still stand in when there is no internet.
     */
    @Synchronized
    fun useCache(dir: File) {
        if (client.cache != null) return
        client = OkHttpClient.Builder()
            .cache(Cache(File(dir, "tmdb"), 30L * 1024 * 1024))
            .addNetworkInterceptor { chain ->
                val response = chain.proceed(chain.request())
                val search = chain.request().url.encodedPath.contains("/search/")
                response.newBuilder()
                    .removeHeader("Pragma")
                    .removeHeader("Vary")
                    .header("Cache-Control", if (response.isSuccessful && !search) "max-age=86400" else "no-store")
                    .build()
            }
            .build()
    }
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    private val language: String
        get() = Locale.getDefault().toLanguageTag()

    private suspend fun get(path: String, params: Map<String, String> = emptyMap()): String =
        withContext(Dispatchers.IO) {
            val key = BuildConfig.TMDB_API_KEY
            if (key.isBlank()) throw IOException("TMDB key missing")
            // a short v3 key travels in the address, a long v4 token in a header
            val bearer = key.length > 40
            val url = "$API$path".toHttpUrl().newBuilder().apply {
                params.forEach { (k, v) -> addQueryParameter(k, v) }
                if (!bearer) addQueryParameter("api_key", key)
            }.build()
            val request = Request.Builder().url(url)
                .header("Accept", "application/json")
                .apply { if (bearer) header("Authorization", "Bearer $key") }
                .build()
            try {
                read(request)
            } catch (e: IOException) {
                // no connection: the copy on the phone will do, however old
                val saved = request.newBuilder().cacheControl(CacheControl.FORCE_CACHE).build()
                try { read(saved) } catch (_: IOException) { throw e }
            }
        }

    private fun read(request: Request): String =
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            resp.body?.string() ?: throw IOException("empty body")
        }

    private fun image(path: String?): String? = path?.takeIf { it.isNotBlank() }?.let { IMAGES + it }

    private fun year(date: String?): Int? = date?.take(4)?.toIntOrNull()

    /** Search films and people; titles come back in the device language. */
    suspend fun search(query: String): List<SuggestItem> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val text = get(
            "/search/multi",
            mapOf("query" to q, "language" to language, "include_adult" to "false"),
        )
        return json.decodeFromString<TSearch>(text).results.mapNotNull { r ->
            when (r.mediaType) {
                "movie" -> SuggestItem(
                    id = r.id.toString(),
                    l = r.title.orEmpty(),
                    kind = "movie",
                    s = r.originalTitle?.takeIf { !it.equals(r.title, ignoreCase = true) },
                    y = year(r.releaseDate),
                    i = image(r.posterPath)?.let { SuggestImage(it) },
                )
                "person" -> SuggestItem(
                    id = r.id.toString(),
                    l = r.name.orEmpty(),
                    kind = "person",
                    s = r.department?.let { departmentLabel(it) },
                    i = image(r.profilePath)?.let { SuggestImage(it) },
                )
                else -> null // series and anything else stay out
            }
        }.filter { it.l.isNotBlank() }
    }

    private fun titleKey(id: String) = "$language/$id"

    /** The film if it was opened lately, without waiting. */
    fun recentTitle(id: String): GqlTitle? = titles.get(titleKey(id))

    suspend fun title(id: String): GqlTitle = fetchTitle(id).also { titles.put(titleKey(id), it) }

    private suspend fun fetchTitle(id: String): GqlTitle = coroutineScope {
        val local = async {
            json.decodeFromString<TMovie>(
                get(
                    "/movie/$id",
                    mapOf(
                        "language" to language,
                        "append_to_response" to "credits,videos",
                        "include_video_language" to "${Locale.getDefault().language},en,null",
                    ),
                )
            )
        }
        val m = local.await()
        // a plot not translated yet comes back empty: the English one stands in
        val overview = m.overview?.takeIf { it.isNotBlank() }
            ?: runCatching {
                json.decodeFromString<TMovie>(get("/movie/$id", mapOf("language" to "en-US"))).overview
            }.getOrNull()
        val credits = m.credits ?: TCredits()
        val directors = credits.crew.filter { it.job == "Director" }.distinctBy { it.id }
        val writers = credits.crew
            .filter { it.department == "Writing" && it.job in setOf("Screenplay", "Writer", "Story", "Novel") }
            .distinctBy { it.id }.take(3)
        GqlTitle(
            id = m.id.toString(),
            titleText = GqlText(m.title),
            originalTitle = m.originalTitle,
            titleType = GqlTitleType("movie"),
            releaseYear = GqlYear(year(m.releaseDate)),
            releaseDate = m.releaseDate?.takeIf { it.isNotBlank() },
            plot = GqlPlot(GqlPlainText(overview)),
            ratingsSummary = GqlRatings(m.voteAverage),
            runtime = GqlRuntime(m.runtime?.let { it * 60 }),
            genres = GqlGenres(m.genres.map { GqlGenre(it.name) }),
            primaryImage = GqlImage(image(m.posterPath)),
            credits = GqlCastCredits(
                credits.cast.sortedBy { it.order }.take(25).map { c ->
                    GqlCastEdge(GqlCastNode(name = c.toName(), characters = listOf(GqlCharacter(c.character.orEmpty()))))
                }
            ),
            principalCredits = listOfNotNull(
                directors.takeIf { it.isNotEmpty() }?.let { list ->
                    GqlPrincipalCredit(GqlCategory("director", "Regia"), list.map { GqlCastNode(name = it.toName()) })
                },
                writers.takeIf { it.isNotEmpty() }?.let { list ->
                    GqlPrincipalCredit(GqlCategory("writer", "Sceneggiatura"), list.map { GqlCastNode(name = it.toName()) })
                },
            ),
            youtubeKey = pickTrailer(m.videos?.results.orEmpty()),
        )
    }

    /**
     * The day a film first comes to Italian cinemas (yyyy-MM-dd) or, when TMDB
     * doesn't know it, its general release date. Null when it has neither.
     */
    suspend fun releaseDate(id: String): String? {
        val m = json.decodeFromString<TMovie>(
            get("/movie/$id", mapOf("language" to language, "append_to_response" to "release_dates"))
        )
        val inItaly = m.releases?.results.orEmpty()
            .filter { it.country == "IT" }
            .flatMap { it.dates }
            .filter { (it.type == 2 || it.type == 3) && it.date.length >= 10 }
            .minOfOrNull { it.date.take(10) }
        return inItaly ?: m.releaseDate?.takeIf { it.isNotBlank() }
    }

    /** Films coming to Italian cinemas between two days, the most popular first: a hundred at most. */
    suspend fun releases(from: LocalDate, to: LocalDate): List<Release> {
        val found = mutableListOf<TSearchResult>()
        var page = 1
        do {
            val answer = json.decodeFromString<TSearch>(
                get(
                    "/discover/movie",
                    mapOf(
                        "language" to language,
                        "region" to "IT",
                        "with_release_type" to "3|2", // in cinemas, everywhere or in a few
                        "release_date.gte" to from.toString(),
                        "release_date.lte" to to.toString(),
                        "sort_by" to "popularity.desc",
                        "include_adult" to "false",
                        "page" to page.toString(),
                    ),
                )
            )
            found += answer.results
        } while (page++ < minOf(answer.totalPages, 5))
        return found.distinctBy { it.id }.filter { !it.title.isNullOrBlank() }.map { r ->
            Release(
                id = r.id.toString(),
                title = r.title.orEmpty(),
                originalTitle = r.originalTitle.orEmpty(),
                posterUrl = image(r.posterPath).orEmpty(),
                overview = r.overview.orEmpty(),
                date = r.releaseDate.orEmpty(),
            )
        }
    }

    /** The trailer to open: in the device language first, then any official one. */
    private fun pickTrailer(videos: List<TVideo>): String? {
        val youtube = videos.filter { it.site == "YouTube" && it.key.isNotBlank() }
        val lang = Locale.getDefault().language
        return (youtube.firstOrNull { it.type == "Trailer" && it.language == lang }
            ?: youtube.firstOrNull { it.type == "Trailer" && it.official }
            ?: youtube.firstOrNull { it.type == "Trailer" }
            ?: youtube.firstOrNull { it.type == "Teaser" })?.key
    }

    /** A person with every film they are credited in, any role. */
    suspend fun person(id: String): GqlPerson {
        val p = json.decodeFromString<TPerson>(
            get("/person/$id", mapOf("language" to language, "append_to_response" to "movie_credits"))
        )
        val bio = p.biography?.takeIf { it.isNotBlank() }
            ?: runCatching {
                json.decodeFromString<TPerson>(get("/person/$id", mapOf("language" to "en-US"))).biography
            }.getOrNull()
        val films = (p.movieCredits?.cast.orEmpty() + p.movieCredits?.crew.orEmpty())
            .distinctBy { it.id }
            .map { f ->
                GqlFilmEdge(
                    GqlFilmNode(
                        GqlTitle(
                            id = f.id.toString(),
                            titleText = GqlText(f.title),
                            titleType = GqlTitleType("movie"),
                            releaseYear = GqlYear(year(f.releaseDate)),
                            primaryImage = GqlImage(image(f.posterPath)),
                        )
                    )
                )
            }
        return GqlPerson(
            id = p.id.toString(),
            nameText = GqlText(p.name),
            primaryImage = GqlImage(image(p.profilePath)),
            primaryProfessions = listOfNotNull(p.department?.let { GqlProfession(GqlText(departmentLabel(it))) }),
            bio = GqlBio(GqlPlainText(bio)),
            birthYear = year(p.birthday),
            credits = GqlFilmCredits(films),
        )
    }

    /** Everyone credited on the film, cast first, then the crew by department. */
    suspend fun team(id: String): List<GqlCastNode> {
        val c = json.decodeFromString<TCredits>(get("/movie/$id/credits", mapOf("language" to language)))
        val cast = c.cast.sortedBy { it.order }.map {
            GqlCastNode(
                name = it.toName(),
                characters = listOf(GqlCharacter(it.character.orEmpty())),
                category = GqlCategory("actor", "Cast"),
            )
        }
        val crew = c.crew.groupBy { it.id to crewCategory(it) }.map { (key, rows) ->
            val first = rows.first()
            GqlCastNode(
                name = first.toName(),
                jobs = rows.map { GqlText(it.job) },
                category = GqlCategory(key.second, categoryLabel(key.second)),
            )
        }
        return cast + crew
    }

    private fun TCast.toName() = GqlName(id.toString(), GqlText(name), GqlImage(image(profilePath)))
    private fun TCrew.toName() = GqlName(id.toString(), GqlText(name), GqlImage(image(profilePath)))

    private fun crewCategory(c: TCrew): String = when (c.department) {
        "Directing" -> if (c.job == "Director") "director" else "assistant_director"
        "Writing" -> "writer"
        "Production" -> if (c.job.contains("Casting")) "casting_director" else "producer"
        "Sound" -> if (c.job.contains("Composer") || c.job == "Music") "composer" else "sound_department"
        "Camera" -> if (c.job == "Director of Photography") "cinematographer" else "camera_department"
        "Editing" -> "editor"
        "Art" -> if (c.job == "Production Design") "production_designer" else "art_department"
        "Costume & Make-Up" -> "costume_designer"
        "Visual Effects" -> "visual_effects"
        "Lighting" -> "camera_department"
        else -> "additional_crew"
    }

    private fun categoryLabel(id: String): String = when (id) {
        "director" -> "Regia"
        "assistant_director" -> "Aiuto regia"
        "writer" -> "Sceneggiatura"
        "casting_director" -> "Casting"
        "producer" -> "Produzione"
        "composer" -> "Musiche"
        "sound_department" -> "Suono"
        "cinematographer" -> "Fotografia"
        "camera_department" -> "Camera e luci"
        "editor" -> "Montaggio"
        "production_designer" -> "Scenografia"
        "art_department" -> "Reparto artistico"
        "costume_designer" -> "Costumi e trucco"
        "visual_effects" -> "Effetti visivi"
        else -> "Troupe"
    }

    private fun departmentLabel(department: String): String = when (department) {
        "Acting" -> "Attore"
        "Directing" -> "Regia"
        "Writing" -> "Sceneggiatura"
        "Production" -> "Produzione"
        "Sound" -> "Musica e suono"
        "Camera" -> "Fotografia"
        "Editing" -> "Montaggio"
        else -> department
    }

    /** TMDB serves every image in a few fixed widths; lists ask for a small one. */
    fun thumb(url: String?, width: Int = 280): String? {
        if (url == null || !url.startsWith(IMAGES)) return url
        val size = when {
            width <= 185 -> "w185"
            width <= 342 -> "w342"
            width <= 500 -> "w500"
            width <= 780 -> "w780"
            else -> "original"
        }
        return url.replace("/t/p/original/", "/t/p/$size/")
    }
}
