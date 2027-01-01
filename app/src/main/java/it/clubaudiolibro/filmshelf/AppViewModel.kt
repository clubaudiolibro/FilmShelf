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

import android.app.Application
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

object SortMode {
    const val DATE = "date"
    const val RATING = "rating"
    const val YEAR = "year"
}

/** The tags FilmShelf starts with; the user adds more with "+". */
val DEFAULT_TAGS = listOf("Cinema", "The Space Pass", "Casa")

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = SeenStore(app)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    // Removals remembered while the app is open, so re-rating an accidentally
    // removed title restores its original date and note instead of "today".
    private val removed = mutableMapOf<String, SeenItem>()

    // One shared host so every screen can show the undo banner in its Scaffold.
    val snackbarHostState = SnackbarHostState()

    var seen by mutableStateOf(listOf<SeenItem>())
        private set
    var query by mutableStateOf("")
        private set
    var results by mutableStateOf(listOf<SuggestItem>())
        private set
    var searching by mutableStateOf(false)
        private set
    var searchFailed by mutableStateOf(false)
        private set
    var sortMode by mutableStateOf(SortMode.DATE)
        private set
    var sortAsc by mutableStateOf(false)
        private set
    var showImdbScore by mutableStateOf(true)
        private set
    /** Seen films shown as a poster grid rather than a list. */
    var gridView by mutableStateOf(false)
        private set
    /** Tags picked in the Seen tab; a film shows when it has any of them. */
    var tagFilter by mutableStateOf(setOf<String>())
        private set
    /** What went wrong reading or saving the list, for the banner on the home screen. */
    var listProblem by mutableStateOf<String?>(null)
        private set
    private var customTags by mutableStateOf(listOf<String>())
    private var customPeople by mutableStateOf(listOf<String>())

    // until the saved list has been read, nothing may be written over it
    var listLoaded by mutableStateOf(false)
        private set

    // outlives this screen's scope, so closing the app can't drop a pending save
    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val saveMutex = Mutex()

    init {
        Tmdb.useCache(app.cacheDir)
        sortMode = prefs.getString("sort", SortMode.DATE) ?: SortMode.DATE
        sortAsc = prefs.getBoolean("sortAsc", false)
        showImdbScore = prefs.getBoolean("imdbScore", true)
        gridView = prefs.getBoolean("grid", false)
        customTags = prefs.getString("tags", null)?.split('|')?.filter { it.isNotBlank() }
            ?: DEFAULT_TAGS
        customPeople = prefs.getString("people", null)?.split('|')?.filter { it.isNotBlank() }.orEmpty()
        viewModelScope.launch(Dispatchers.IO) {
            val stored = try {
                store.load()
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    listProblem = "Non riesco a leggere il tuo elenco. Il file è intatto: chiudi e riapri l'app. " +
                        "Fino ad allora le modifiche non vengono salvate."
                }
                return@launch
            }
            // FilmShelf keeps films only: rows left from series or episodes are dropped
            val loaded = stored.items.filter { it.mediaType == "movie" }.sortedByDescending { it.addedAt }
            withContext(Dispatchers.Main) {
                // a film added in the instant before the list arrived stays
                val early = seen
                seen = early + loaded.filter { l -> early.none { it.id == l.id } }
                listLoaded = true
                if (early.isNotEmpty()) persist()
                val aside = stored.setAside
                if (stored.restored) {
                    listProblem = (if (aside != null) "Il file dell'elenco era rovinato: l'ho messo da parte ($aside). "
                    else "Il file dell'elenco era sparito o vuoto. ") +
                        "Ho ripristinato ${loaded.size} film dalla copia di sicurezza: controlla che ci siano gli ultimi."
                } else if (aside != null) {
                    listProblem = "Il file dell'elenco è rovinato. L'ho messo da parte ($aside): " +
                        "puoi recuperare i film da un backup con «Importa CSV» nel menu ⋮."
                }
            }
            fillDetails()
            withContext(Dispatchers.Main) { updateReleaseDates() }
        }
    }

    /**
     * Films added from a list or a search carry only title, year and poster;
     * runtime, genres and original title arrive from TMDB in the background.
     */
    private suspend fun fillDetails() {
        val missing = seen.filter { it.runtime == 0 && it.genres.isEmpty() }.map { it.id }
        for (id in missing) {
            val d = runCatching { Tmdb.title(id) }.getOrNull() ?: continue
            withContext(Dispatchers.Main) {
                seen = seen.map {
                    if (it.id != id) it else it.copy(
                        runtime = d.runtime?.seconds?.div(60) ?: 0,
                        genres = d.genres?.genres.orEmpty().map { g -> g.text },
                        originalTitle = it.originalTitle.ifBlank { d.originalTitle.orEmpty() },
                        posterUrl = it.posterUrl.ifBlank { d.primaryImage?.url.orEmpty() },
                        year = it.year.ifBlank { d.yearText },
                    )
                }
            }
        }
        if (missing.isNotEmpty()) withContext(Dispatchers.Main) { persist() }
    }

    private fun fillDetailsSoon() {
        viewModelScope.launch(Dispatchers.IO) { fillDetails() }
    }

    private var releaseJob: Job? = null

    /**
     * Asks TMDB when the films in Watch later come out. Dates get moved, and an
     * Italian one may be announced after the film is out elsewhere, so only
     * films out for over a year are left alone.
     */
    fun updateReleaseDates() {
        if (!listLoaded || releaseJob?.isActive == true) return
        releaseJob = viewModelScope.launch {
            val settled = LocalDate.now().minusYears(1).toString()
            val ids = seen
                .filter { it.status == Status.WATCHLIST && (it.releaseDate.isBlank() || it.releaseDate >= settled) }
                .map { it.id }
            var changed = false
            for (id in ids) {
                val date = try {
                    Tmdb.releaseDate(id)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    continue // no internet: the date known so far stays
                }.orEmpty()
                if (seen.any { it.id == id && it.releaseDate != date }) {
                    seen = seen.map { if (it.id == id) it.copy(releaseDate = date) else it }
                    changed = true
                }
            }
            if (changed) persist()
        }
    }

    fun toggleGrid() {
        gridView = !gridView
        prefs.edit().putBoolean("grid", gridView).apply()
    }

    /** Every tag on offer: the user's own list, plus any found on a film. */
    val allTags: List<String>
        get() = (customTags + seen.flatMap { it.tags }).distinct()

    fun addTag(name: String) {
        val tag = name.trim()
        if (tag.isBlank() || allTags.any { it.equals(tag, ignoreCase = true) }) return
        customTags = customTags + tag
        prefs.edit().putString("tags", customTags.joinToString("|")).apply()
    }

    /** Everyone who can suggest a film: the user's own list, plus any found on a film to watch. */
    val allPeople: List<String>
        get() = (customPeople + seen.filter { it.status == Status.WATCHLIST }.flatMap { it.recommendedBy })
            .distinct()

    /** Adds someone to the list and returns the name as stored (an existing one wins over case). */
    fun addPerson(name: String): String? {
        val person = personName(name)
        if (person.isBlank()) return null
        allPeople.firstOrNull { it.equals(person, ignoreCase = true) }?.let { return it }
        savePeople(customPeople + person)
        return person
    }

    /** A typed name as it can be stored: "|" separates names in the list file. */
    private fun personName(typed: String): String = typed.trim().replace('|', '/')

    private fun savePeople(people: List<String>) {
        customPeople = people
        prefs.edit().putString("people", people.joinToString("|")).apply()
    }

    /** How many films, to watch or seen, carry this person's name. */
    fun filmsSuggestedBy(person: String): Int = seen.count { person in it.recommendedBy }

    /** Someone else already on the list under this name, whatever the case: renaming would join the two. */
    fun otherPersonNamed(name: String, person: String): String? =
        allPeople.firstOrNull { it != person && it.equals(personName(name), ignoreCase = true) }

    /** Renames someone on the list and on every film they suggested. */
    fun renamePerson(person: String, name: String) {
        val typed = personName(name)
        if (typed.isBlank()) return
        val renamed = otherPersonNamed(typed, person) ?: typed
        if (renamed != person) replacePerson(person, renamed)
    }

    /** Takes someone off the list and off every film they suggested; the films stay. */
    fun deletePerson(person: String) = replacePerson(person, null)

    private fun replacePerson(old: String, new: String?) {
        if (!listLoaded) return
        // a pending undo would bring the old name back
        snackbarHostState.currentSnackbarData?.dismiss()
        savePeople(customPeople.mapNotNull { if (it == old) new else it }.distinct())
        seen = seen.replacePerson(old, new)
        persist()
    }

    /** Sets who suggested a film in Watch later. */
    fun setRecommendedBy(id: String, people: List<String>) {
        seen = seen.map {
            if (it.id == id && it.mediaType == "movie" && it.status == Status.WATCHLIST) it.copy(recommendedBy = people)
            else it
        }
        persist()
    }

    fun toggleTagFilter(tag: String) {
        tagFilter = if (tag in tagFilter) tagFilter - tag else tagFilter + tag
    }

    fun clearTagFilter() {
        tagFilter = emptySet()
    }

    fun setSort(mode: String) {
        sortMode = mode
        persistSort()
    }

    fun setSortDirection(asc: Boolean) {
        sortAsc = asc
        persistSort()
    }

    fun toggleImdbScore() {
        showImdbScore = !showImdbScore
        prefs.edit().putBoolean("imdbScore", showImdbScore).apply()
    }

    private fun persistSort() {
        prefs.edit().putString("sort", sortMode).putBoolean("sortAsc", sortAsc).apply()
    }

    /** What one tab lists; Seen also honours the tag filter. */
    fun items(status: String): List<SeenItem> = seen.filter {
        it.status == status &&
            (status != Status.SEEN || tagFilter.isEmpty() || it.tags.any { t -> t in tagFilter })
    }

    fun sortedItems(status: String): List<SeenItem> {
        val list = items(status)
        // the date the card shows is the date it sorts by
        val dateOf = { item: SeenItem -> item.addedAt }
        val sorted = when (sortMode) {
            SortMode.RATING -> list.sortedWith(
                compareByDescending<SeenItem> { it.rating }.thenByDescending(dateOf)
            )
            SortMode.YEAR -> list.sortedWith(
                compareByDescending<SeenItem> { it.year }.thenByDescending(dateOf)
            )
            else -> list.sortedByDescending(dateOf)
        }
        return if (sortAsc) sorted.reversed() else sorted
    }

    private var searchJob: Job? = null

    fun onQueryChange(newQuery: String) {
        query = newQuery
        searchJob?.cancel()
        if (newQuery.isBlank()) {
            results = emptyList()
            searching = false
            searchFailed = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(350)
            runSearch(newQuery)
        }
    }

    fun retrySearch() {
        if (query.isBlank()) return
        searchJob?.cancel()
        searchJob = viewModelScope.launch { runSearch(query) }
    }

    private suspend fun runSearch(q: String) {
        searching = true
        try {
            results = try {
                Tmdb.search(q)
            } catch (e: CancellationException) {
                throw e // typing cancelled this search; not a network failure
            } catch (e: Exception) {
                delay(500)
                Tmdb.search(q) // one silent retry for transient hiccups
            }
            searchFailed = false
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            searchFailed = true
            results = emptyList()
        }
        searching = false
    }

    private fun key(id: String, type: String) = "$type-$id"

    fun itemOf(id: String, type: String): SeenItem? =
        seen.firstOrNull { it.id == id && it.mediaType == type }

    fun ratingOf(id: String, type: String): Int = itemOf(id, type)?.rating ?: 0

    fun statusOf(id: String, type: String): String? = itemOf(id, type)?.status

    /**
     * Puts a film among the seen ones, or updates it there: rating in half
     * points, the day it was seen, its tags and a note.
     */
    fun saveSeen(
        id: String, title: String, originalTitle: String?, year: String, posterUrl: String?,
        rating: Int, date: LocalDate, tags: List<String>, note: String,
    ) {
        val existing = itemOf(id, "movie")
        val before = seen
        snackbarHostState.currentSnackbarData?.dismiss()
        val updated = (existing ?: SeenItem(id, "movie", title, year, posterUrl.orEmpty(), Status.SEEN, 0, "", ""))
            .copy(
                status = Status.SEEN,
                rating = rating.coerceIn(1, 20),
                addedAt = "${date}T12:00:00",
                tags = tags,
                note = note.trim(),
                originalTitle = existing?.originalTitle?.ifBlank { null } ?: originalTitle.orEmpty(),
                posterUrl = posterUrl?.ifBlank { null } ?: existing?.posterUrl.orEmpty(),
            )
        removed.remove(key(id, "movie"))
        seen = if (existing == null) listOf(updated) + seen
        else seen.map { if (it.id == id && it.mediaType == "movie") updated else it }
        if (existing?.status == Status.WATCHLIST) showUndo(R.string.undo_moved_seen, before)
        persist()
        if (updated.runtime == 0) fillDetailsSoon()
    }

    /** Takes a film out of the seen ones, with an undo banner. */
    fun removeSeen(id: String) {
        val existing = itemOf(id, "movie") ?: return
        val before = seen
        removed[key(id, "movie")] = existing
        seen = seen - existing
        showUndo(R.string.undo_removed_seen, before)
        persist()
    }

    fun toggleWatchlist(
        id: String, type: String, title: String, year: String, posterUrl: String?,
    ) {
        val existing = itemOf(id, type)
        val before = seen
        snackbarHostState.currentSnackbarData?.dismiss()
        seen = when {
            existing == null -> listOf(
                SeenItem(id, type, title, year, posterUrl.orEmpty(), Status.WATCHLIST, 0, "", now())
            ) + seen
            existing.status == Status.WATCHLIST -> seen - existing
            // already seen: clear the rating and move it back to Watch later,
            // remembering when it was watched in case it is rated again
            else -> {
                removed[key(id, type)] = existing
                seen.map {
                    if (it.id == id && it.mediaType == type) it.copy(status = Status.WATCHLIST, rating = 0) else it
                }
            }
        }
        when {
            existing == null -> {} // plain add
            existing.status == Status.WATCHLIST -> showUndo(R.string.undo_removed_watchlist, before)
            else -> showUndo(R.string.undo_moved_watchlist, before)
        }
        persist()
        if (existing == null) fillDetailsSoon()
    }

    /** Puts a film from the cinema releases in Watch later; one already on the list stays as it is. */
    fun addRelease(film: Release) {
        if (!listLoaded || itemOf(film.id, "movie") != null) return
        // the release date is the Italian one, maybe a year later or a re-run: the year comes from the film's page
        val year = Tmdb.recentTitle(film.id)?.yearText.orEmpty()
        seen = listOf(
            SeenItem(
                film.id, "movie", film.title, year, film.posterUrl, Status.WATCHLIST, 0, "", now(),
                originalTitle = film.originalTitle, releaseDate = film.date,
            )
        ) + seen
        persist()
        fillDetailsSoon()
    }

    /** Takes back [addRelease], unless the film has been marked as seen meanwhile. */
    fun undoRelease(id: String) {
        val item = itemOf(id, "movie")?.takeIf { it.status == Status.WATCHLIST } ?: return
        seen = seen - item
        persist()
    }

    /** Banner saying what just happened, with a cancel action restoring the previous state. */
    private fun showUndo(messageRes: Int, before: List<SeenItem>) {
        val app = getApplication<Application>()
        snackbarHostState.currentSnackbarData?.dismiss()
        viewModelScope.launch {
            val result = snackbarHostState.showSnackbar(
                message = app.getString(messageRes),
                actionLabel = app.getString(R.string.undo),
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) {
                seen = before
                persist()
            }
        }
    }

    /** Stored poster links self-heal with the current one whenever a title page loads. */
    fun refreshPoster(id: String, type: String, posterUrl: String?) {
        if (posterUrl.isNullOrBlank()) return
        val existing = itemOf(id, type) ?: return
        if (existing.posterUrl != posterUrl) {
            seen = seen.map {
                if (it.id == id && it.mediaType == type) it.copy(posterUrl = posterUrl) else it
            }
            persist()
        }
    }

    fun importCsv(uri: Uri) {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val imported = try {
                val text = app.contentResolver.openInputStream(uri)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                store.parseItems(text).filter { it.mediaType == "movie" }
            } catch (e: Exception) {
                null
            }
            withContext(Dispatchers.Main) {
                if (imported == null) {
                    Toast.makeText(app, app.getString(R.string.import_failed), Toast.LENGTH_SHORT).show()
                } else {
                    val current = seen
                    val fresh = imported.filter { i ->
                        current.none { it.id == i.id && it.mediaType == i.mediaType }
                    }
                    seen = (current + fresh).sortedByDescending { it.addedAt }
                    persist()
                    fillDetailsSoon()
                    Toast.makeText(
                        app,
                        app.resources.getQuantityString(
                            R.plurals.imported_toast, fresh.size, fresh.size
                        ),
                        Toast.LENGTH_SHORT,
                    ).show()
                }
            }
        }
    }

    private fun now(): String = LocalDateTime.now().withNano(0).toString()

    private fun persist() {
        if (!listLoaded) return
        saveScope.launch {
            // one save at a time, each with the newest list: an older one never lands last
            saveMutex.withLock {
                val saved = store.save(seen)
                withContext(Dispatchers.Main) {
                    if (!saved) listProblem = SAVE_FAILED
                    else if (listProblem == SAVE_FAILED) listProblem = null
                }
            }
        }
    }

    fun csvFileForShare(): File {
        // before the list is read, an empty one would be written over the copy too
        if (listLoaded && !store.file.exists()) store.save(seen)
        return store.file
    }

    private companion object {
        const val SAVE_FAILED = "Non sono riuscito a salvare le ultime modifiche. " +
            "Controlla che ci sia spazio libero sul telefono: riprovo alla prossima modifica."
    }
}
