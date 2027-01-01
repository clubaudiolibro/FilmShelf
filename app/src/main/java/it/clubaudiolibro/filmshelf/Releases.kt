/*
 * FilmShelf: personal film diary, based on Seenema by Sitavi (GPL-3.0-or-later).
 * Copyright (C) 2026 clubaudiolibro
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

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

/** A film in Italian cinemas, or on its way there. */
@Serializable
data class Release(
    val id: String,
    val title: String,
    val originalTitle: String = "",
    val posterUrl: String = "",
    val overview: String = "",
    val date: String = "", // yyyy-MM-dd, in Italian cinemas
)

/** One cinema of The Space, as the address of its page names it. */
class Cinema(val slug: String, val name: String) {
    val url: String get() = "https://www.thespacecinema.it/cinema/$slug/al-cinema"
}

/** Every cinema on thespacecinema.it, as of January 2027. */
val THE_SPACE_CINEMAS = listOf(
    Cinema("beinasco", "Beinasco (Torino)"),
    Cinema("belpasso", "Belpasso (Catania)"),
    Cinema("bologna", "Bologna"),
    Cinema("casamassima", "Casamassima (Bari)"),
    Cinema("catanzaro", "Catanzaro"),
    Cinema("cerro-maggiore", "Cerro Maggiore (Milano)"),
    Cinema("corciano", "Corciano (Perugia)"),
    Cinema("firenze", "Firenze"),
    Cinema("genova", "Genova"),
    Cinema("grosseto", "Grosseto"),
    Cinema("guidonia", "Guidonia (Roma)"),
    Cinema("lamezia", "Lamezia Terme (Catanzaro)"),
    Cinema("limena", "Limena (Padova)"),
    Cinema("livorno", "Livorno"),
    Cinema("montebello", "Montebello della Battaglia (Pavia)"),
    Cinema("montesilvano", "Montesilvano (Pescara)"),
    Cinema("napoli", "Napoli"),
    Cinema("nola", "Nola (Napoli)"),
    Cinema("parma-campus", "Parma Campus"),
    Cinema("parma-centro", "Parma Centro"),
    Cinema("pradamano", "Pradamano (Udine)"),
    Cinema("quartucciu", "Quartucciu (Cagliari)"),
    Cinema("roma-moderno", "Roma Moderno"),
    Cinema("roma-parco-de'medici", "Roma Parco de' Medici"),
    Cinema("rozzano", "Rozzano (Milano)"),
    Cinema("salerno", "Salerno"),
    Cinema("sestu", "Sestu (Cagliari)"),
    Cinema("silea", "Silea (Treviso)"),
    Cinema("surbo", "Surbo (Lecce)"),
    Cinema("terni", "Terni"),
    Cinema("trieste", "Trieste"),
    Cinema("verona", "Verona"),
    Cinema("vicenza", "Vicenza"),
    Cinema("vimercate", "Vimercate (Monza e Brianza)"),
)

/** What the user chose in the releases section, kept on the phone. */
class ReleaseStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("releases", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    var cinema: Cinema?
        get() = prefs.getString("cinema", null)?.let { slug -> THE_SPACE_CINEMAS.firstOrNull { it.slug == slug } }
        set(value) = prefs.edit().putString("cinema", value?.slug).apply()

    /** Films turned down, latest first: they never come back by themselves. */
    var discarded: List<Release>
        get() = prefs.getString("discarded", null)
            ?.let { runCatching { json.decodeFromString<List<Release>>(it) }.getOrNull() }.orEmpty()
        set(value) = prefs.edit().putString("discarded", json.encodeToString(value)).apply()

    /** Films already shown or announced, so that the weekly notice is about new ones only. */
    val known: Set<String> get() = prefs.getStringSet("known", null).orEmpty()

    fun addKnown(ids: Collection<String>) =
        prefs.edit().putStringSet("known", known + ids).apply()

    /** Null until the user has been asked. */
    var notify: Boolean?
        get() = if (prefs.contains("notify")) prefs.getBoolean("notify", false) else null
        set(value) = prefs.edit().putBoolean("notify", value == true).apply()

    /** The last day the weekly look was taken. */
    var lastLook: LocalDate?
        get() = prefs.getString("lastLook", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        set(value) = prefs.edit().putString("lastLook", value?.toString()).apply()
}

/** Films out for at most this long count as still in cinemas. */
private const val WEEKS_IN_CINEMAS = 6L
private const val MONTHS_AHEAD = 6L

suspend fun filmsInCinemas(today: LocalDate): List<Release> =
    Tmdb.releases(today.minusWeeks(WEEKS_IN_CINEMAS), today)

/** The soonest first. */
suspend fun filmsComingSoon(today: LocalDate): List<Release> =
    Tmdb.releases(today.plusDays(1), today.plusMonths(MONTHS_AHEAD)).sortedBy { it.date }

/** What a swipe did, to take it back; [soon] is the list it happened in. */
class Choice(val film: Release, val wanted: Boolean, val soon: Boolean)

class ReleasesViewModel(app: Application) : AndroidViewModel(app) {
    private val store = ReleaseStore(app)

    /** Null while loading. */
    var inCinemas by mutableStateOf<List<Release>?>(null)
        private set
    var comingSoon by mutableStateOf<List<Release>?>(null)
        private set
    var failed by mutableStateOf(false)
        private set
    var discarded by mutableStateOf(store.discarded)
        private set
    var cinema by mutableStateOf(store.cinema)
        private set
    var notify by mutableStateOf(store.notify)
        private set

    /** Swipes made since the section was opened, latest last. */
    var choices by mutableStateOf(listOf<Choice>())

    init {
        load()
    }

    fun load() {
        failed = false
        viewModelScope.launch {
            try {
                val today = LocalDate.now()
                val current = filmsInCinemas(today)
                val coming = filmsComingSoon(today)
                // a film can be in both lists, with a preview before its release
                val currentIds = current.map { it.id }.toSet()
                inCinemas = current
                comingSoon = coming.filter { it.id !in currentIds }
                store.addKnown((current + coming).map { it.id })
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failed = true
            }
        }
    }

    fun discard(film: Release) {
        discarded = listOf(film) + discarded.filter { it.id != film.id }
        store.discarded = discarded
    }

    fun restore(id: String) {
        discarded = discarded.filter { it.id != id }
        store.discarded = discarded
    }

    fun choose(cinema: Cinema) {
        this.cinema = cinema
        store.cinema = cinema
    }

    fun setNotifications(on: Boolean) {
        notify = on
        store.notify = on
        if (on) {
            // this week's films are on screen already: the first notice comes next Thursday
            store.lastLook = LocalDate.now()
            ReleaseNotice.schedule(getApplication())
        } else {
            ReleaseNotice.cancel(getApplication())
        }
    }
}

/** Once a week, on Thursday when films come out in Italy, one notice about all the new ones. */
object ReleaseNotice {
    const val EXTRA_OPEN = "open"
    const val OPEN_RELEASES = "releases"
    private const val CHANNEL = "releases"
    private const val WORK = "releaseNotice"
    private const val HOUR = 18

    /** Whether a Thursday has come since [last]: a phone that was off on the day catches up later. */
    fun isDue(today: LocalDate, last: LocalDate?): Boolean =
        last == null || last < today.with(TemporalAdjusters.previousOrSame(DayOfWeek.THURSDAY))

    /** "Dune, Coward e altri 3" */
    fun summary(titles: List<String>): String = when {
        titles.size <= 1 -> titles.joinToString()
        titles.size <= 3 -> titles.dropLast(1).joinToString(", ") + " e " + titles.last()
        else -> titles.take(3).joinToString(", ") +
            if (titles.size == 4) " e un altro" else " e altri ${titles.size - 3}"
    }

    fun allowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Looks every evening whether the weekly notice is due. */
    fun schedule(context: Context) {
        val now = LocalDateTime.now()
        val evening = now.toLocalDate().atTime(HOUR, 0).let { if (it > now) it else it.plusDays(1) }
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReleaseNoticeWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(Duration.between(now, evening).toMinutes(), TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build(),
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK)
    }

    suspend fun lookIfDue(context: Context, today: LocalDate = LocalDate.now()) {
        val store = ReleaseStore(context)
        if (store.notify != true || !allowed(context) || !isDue(today, store.lastLook)) return
        val films = (filmsInCinemas(today) + filmsComingSoon(today)).distinctBy { it.id }
        // only reads: setting a damaged list right is for the open app, which can tell the user
        val mine = withContext(Dispatchers.IO) {
            val list = SeenStore(context)
            list.bytesForBackup()?.let { bytes -> list.parseItems(String(bytes)).map { it.id } }.orEmpty().toSet()
        }
        val skip = mine + store.known + store.discarded.map { it.id }
        val fresh = films.filter { it.id !in skip }
        if (fresh.isNotEmpty()) show(context, fresh)
        store.addKnown(films.map { it.id })
        store.lastLook = today
    }

    private fun show(context: Context, films: List<Release>) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Nuove uscite al cinema", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_OPEN, OPEN_RELEASES)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = summary(films.map { it.title })
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_logo)
            .setContentTitle(if (films.size == 1) "Un nuovo film al cinema" else "${films.size} nuovi film al cinema")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        manager.notify(1, notification)
    }
}

class ReleaseNoticeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        try {
            ReleaseNotice.lookIfDue(applicationContext)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // no answer from TMDB: tomorrow's look makes up for it
        }
        return Result.success()
    }
}
