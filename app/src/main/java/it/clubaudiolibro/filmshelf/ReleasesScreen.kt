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
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

private enum class Panel { DECK, DISCARDED, CINEMAS }

/** How far a card must go, as part of its width, to count as a choice. */
private const val SWIPE = 0.28f

/** Films in Italian cinemas one card at a time: right to Watch later, left to turn down. */
@Composable
fun ReleasesScreen(vm: AppViewModel, nav: NavController, releases: ReleasesViewModel = viewModel()) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    var soon by rememberSaveable { mutableStateOf(false) }
    var panel by rememberSaveable { mutableStateOf(Panel.DECK) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        releases.setNotifications(granted)
    }

    fun turnNotificationsOn(firstTime: Boolean) {
        when {
            ReleaseNotice.allowed(context) -> releases.setNotifications(true)
            Build.VERSION.SDK_INT >= 33 && firstTime -> askPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            firstTime -> releases.setNotifications(false)
            // Android asks only once or twice: from then on the switch is in the phone's settings
            else -> {
                releases.setNotifications(true)
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                )
            }
        }
    }

    LaunchedEffect(Unit) { if (releases.notify == null) turnNotificationsOn(firstTime = true) }

    val all = if (soon) releases.comingSoon else releases.inCinemas
    val deck = remember(all, vm.seen, releases.discarded) {
        val skip = vm.seen.map { it.id }.toSet() + releases.discarded.map { it.id }
        all?.filter { it.id !in skip }
    }

    fun choose(film: Release, wanted: Boolean) {
        if (wanted) vm.addRelease(film) else releases.discard(film)
        releases.choices += Choice(film, wanted, soon)
    }

    fun undo() {
        val last = releases.choices.lastOrNull() ?: return
        if (last.wanted) vm.undoRelease(last.film.id) else releases.restore(last.film.id)
        releases.choices = releases.choices.dropLast(1)
        soon = last.soon
    }

    if (settingsOpen) {
        ReleaseSettings(
            notify = releases.notify == true,
            onNotify = { on -> if (on) turnNotificationsOn(firstTime = false) else releases.setNotifications(false) },
            discarded = releases.discarded.size,
            onDiscarded = { settingsOpen = false; panel = Panel.DISCARDED },
            cinema = releases.cinema?.name,
            onCinema = { settingsOpen = false; panel = Panel.CINEMAS },
            onDismiss = { settingsOpen = false },
        )
    }

    BackHandler(panel != Panel.DECK) { panel = Panel.DECK }

    Scaffold(
        containerColor = Fs.Bg,
        snackbarHost = { SnackbarHost(vm.snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(top = 16.dp, bottom = 12.dp),
            ) {
                SquareButton(
                    Icons.AutoMirrored.Filled.ArrowBack, "Indietro",
                    { if (panel == Panel.DECK) nav.popBackStack() else panel = Panel.DECK },
                )
                Text(
                    when (panel) {
                        Panel.DECK -> "Al cinema"
                        Panel.DISCARDED -> "Scartati"
                        Panel.CINEMAS -> "Il mio The Space"
                    },
                    fontFamily = Bricolage,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp,
                    color = Fs.Ink,
                    modifier = Modifier.weight(1f),
                )
                if (panel == Panel.DECK) {
                    SquareButton(Icons.Default.Settings, "Opzioni", { settingsOpen = true })
                }
            }
            when (panel) {
                Panel.DISCARDED -> DiscardedList(
                    releases.discarded,
                    onOpen = { nav.navigate("title/movie/${it.id}") },
                    onWant = { vm.addRelease(it); releases.restore(it.id) },
                )
                Panel.CINEMAS -> CinemaList(releases.cinema) { releases.choose(it); panel = Panel.DECK }
                Panel.DECK -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TagPill("In sala", selected = !soon) { soon = false }
                        TagPill("In arrivo", selected = soon) { soon = true }
                    }
                    CinemaLink(releases.cinema) {
                        val cinema = releases.cinema
                        if (cinema == null) panel = Panel.CINEMAS else runCatching { uriHandler.openUri(cinema.url) }
                    }
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        when {
                            !vm.listLoaded && vm.listProblem != null -> Note(vm.listProblem.orEmpty())
                            releases.failed && all == null -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Note("Non riesco a caricare i film. Controlla la connessione.")
                                TextButton(onClick = { releases.load() }) { Text("Riprova", color = Fs.Accent) }
                            }
                            deck == null || !vm.listLoaded -> CircularProgressIndicator(color = Fs.Ink)
                            deck.isEmpty() -> Note(
                                if (soon) "Hai scelto per tutti i film in arrivo. Ne compariranno altri man mano che escono le date."
                                else "Hai scelto per tutti i film in sala. Torna dopo le prossime uscite."
                            )
                            else -> Deck(
                                deck,
                                onChoose = ::choose,
                                onOpen = { nav.navigate("title/movie/${it.id}") },
                                canUndo = releases.choices.isNotEmpty(),
                                onUndo = ::undo,
                            )
                        }
                    }
                    if (deck != null && deck.isEmpty() && releases.choices.isNotEmpty()) {
                        TextButton(onClick = ::undo, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                            Text("Annulla l'ultima scelta", color = Fs.Ink)
                        }
                    }
                }
            }
        }
    }
}

/** The programme of the user's own cinema, which only its website knows. */
@Composable
private fun CinemaLink(cinema: Cinema?, onClick: () -> Unit) {
    Text(
        if (cinema == null) "Scegli il tuo The Space" else "Programmazione di ${cinema.name} ↗",
        fontFamily = Bricolage,
        fontWeight = FontWeight.Bold,
        fontSize = 13.sp,
        color = Fs.Accent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
    )
}

@Composable
private fun Note(text: String) {
    Text(
        text, textAlign = TextAlign.Center, color = Fs.Muted, fontFamily = Bricolage, fontSize = 15.sp,
        modifier = Modifier.padding(24.dp),
    )
}

@Composable
private fun Deck(
    films: List<Release>,
    onChoose: (Release, Boolean) -> Unit,
    onOpen: (Release) -> Unit,
    canUndo: Boolean,
    onUndo: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    // the buttons send the card off the same way as a finger
    val leaveRequest = remember { MutableSharedFlow<Boolean>(extraBufferCapacity = 1) }
    val currentOnChoose by rememberUpdatedState(onChoose)
    Column(Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val width = constraints.maxWidth.toFloat()
            // the next card waits underneath, and is the same one that then comes on top
            films.take(2).reversed().forEach { film ->
                key(film.id) {
                    val onTop = film.id == films.first().id
                    val x = remember { Animatable(0f) }
                    var leaving by remember { mutableStateOf(false) }

                    suspend fun leave(wanted: Boolean) {
                        if (leaving) return
                        leaving = true
                        x.animateTo(if (wanted) width * 1.5f else -width * 1.5f, tween(220))
                        currentOnChoose(film, wanted)
                    }
                    if (onTop) LaunchedEffect(Unit) { leaveRequest.collect { leave(it) } }

                    val swipe = if (!onTop) Modifier.clearAndSetSemantics {} else Modifier
                        .pointerInput(width) {
                            detectHorizontalDragGestures(
                                onDragEnd = {
                                    scope.launch {
                                        if (abs(x.value) > width * SWIPE) leave(x.value > 0)
                                        else if (!leaving) x.animateTo(0f)
                                    }
                                },
                                onDragCancel = { scope.launch { if (!leaving) x.animateTo(0f) } },
                            ) { change, amount ->
                                change.consume()
                                scope.launch { if (!leaving) x.snapTo(x.value + amount) }
                            }
                        }
                        .clickable(onClickLabel = "Apri la scheda") { onOpen(film) }
                    FilmCard(
                        film,
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                translationX = x.value
                                rotationZ = x.value / width * 12f
                            }
                            .clip(RoundedCornerShape(20.dp))
                            .then(swipe),
                    ) {
                        Stamp("DA VEDERE", Fs.Ink, Modifier.align(Alignment.TopStart)) { x.value / (width * SWIPE) }
                        Stamp("SCARTA", Fs.Accent, Modifier.align(Alignment.TopEnd)) { -x.value / (width * SWIPE) }
                    }
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
        ) {
            RoundButton(rememberVectorPainter(Icons.Default.Close), "Scarta", 64.dp, Fs.Card, Fs.Accent) {
                leaveRequest.tryEmit(false)
            }
            RoundButton(
                rememberVectorPainter(Icons.Default.Refresh), "Annulla l'ultima scelta", 48.dp, Fs.Card, Fs.Muted,
                enabled = canUndo, onClick = onUndo,
            )
            RoundButton(painterResource(R.drawable.ic_watch_later), "Aggiungi a Da vedere", 64.dp, Fs.Ink, Fs.Card) {
                leaveRequest.tryEmit(true)
            }
        }
    }
}

@Composable
private fun RoundButton(
    icon: Painter, description: String, size: Dp, color: Color, tint: Color,
    enabled: Boolean = true, onClick: () -> Unit,
) {
    Surface(onClick = onClick, enabled = enabled, shape = CircleShape, color = color, modifier = Modifier.size(size)) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon, contentDescription = description,
                tint = if (enabled) tint else tint.copy(alpha = 0.35f),
                modifier = Modifier.size(size * 0.45f),
            )
        }
    }
}

/** What letting go now would do, clearer the further the card goes. */
@Composable
private fun Stamp(text: String, color: Color, modifier: Modifier, progress: () -> Float) {
    Text(
        text,
        fontFamily = Bricolage,
        fontWeight = FontWeight.ExtraBold,
        fontSize = 20.sp,
        color = color,
        modifier = modifier
            .padding(16.dp)
            .graphicsLayer { alpha = progress().coerceIn(0f, 1f) }
            .clearAndSetSemantics {}
            .background(Fs.Card, RoundedCornerShape(10.dp))
            .border(3.dp, color, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** The poster with the essentials on it; details come from the film's own page when it arrives. */
@Composable
private fun FilmCard(film: Release, modifier: Modifier, stamps: @Composable BoxScope.() -> Unit) {
    val details by produceState(Tmdb.recentTitle(film.id), film.id) {
        if (value == null) value = try {
            Tmdb.title(film.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }
    val meta = listOfNotNull(
        details?.yearText,
        runtimeText(details?.runtime?.seconds?.div(60) ?: 0),
        details?.genres?.genres?.take(2)?.joinToString(", ") { it.text },
    ).filter { it.isNotBlank() }.joinToString(" · ")
    val director = details?.principalCredits?.firstOrNull { it.category?.id == "director" }
        ?.credits?.mapNotNull { it.name?.nameText?.text }?.joinToString(", ").orEmpty()
    val plot = film.overview.ifBlank { details?.plot?.plotText?.plainText.orEmpty() }
    Box(modifier.background(Fs.Ink)) {
        Poster(film.posterUrl.ifBlank { null }, Modifier.fillMaxSize(), width = 780, corner = 0.dp)
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Fs.Ink.copy(alpha = 0.85f), 1f to Fs.Ink))
                .padding(start = 18.dp, end = 18.dp, top = 64.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                releaseText(film.date, LocalDate.now()),
                fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color(0xFFFFC964),
            )
            Text(
                film.title,
                fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 27.sp,
                color = Fs.Card, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (meta.isNotBlank()) Text(
                meta, fontFamily = Bricolage, fontSize = 13.sp, color = Fs.Dash, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (director.isNotBlank()) Text(
                "Regia di $director",
                fontFamily = Bricolage, fontSize = 13.sp, color = Fs.Dash, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            if (plot.isNotBlank()) Text(
                plot,
                fontFamily = Bricolage, fontSize = 13.sp, lineHeight = 18.sp, color = Fs.Card,
                maxLines = 4, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp),
            )
        }
        stamps()
    }
}

/** When a film comes out; a date out of the section's range is a first run of long ago, so it is left out. */
internal fun releaseText(iso: String, today: LocalDate): String {
    val day = runCatching { LocalDate.parse(iso) }.getOrNull()
    return when {
        day == null || day < today.minusMonths(3) -> "Al cinema"
        day > today -> "Esce il " + displayDate(iso)
        else -> "Al cinema dal " + displayDate(iso)
    }
}

/** Films turned down: one tap puts them in Watch later after all. */
@Composable
private fun DiscardedList(films: List<Release>, onOpen: (Release) -> Unit, onWant: (Release) -> Unit) {
    if (films.isEmpty()) {
        Centered { Note("I film che scarti finiscono qui, così puoi ripensarci") }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(films, key = { it.id }) { film ->
            TicketCard(
                title = film.title,
                meta = "",
                date = releaseText(film.date, LocalDate.now()),
                tags = emptyList(),
                posterUrl = film.posterUrl.ifBlank { null },
                onClick = { onOpen(film) },
            ) {
                RoundButton(painterResource(R.drawable.ic_watch_later), "Aggiungi a Da vedere", 46.dp, Fs.Ink, Fs.Card) {
                    onWant(film)
                }
            }
        }
    }
}

@Composable
private fun CinemaList(chosen: Cinema?, onChoose: (Cinema) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    Column(Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Cerca città o cinema", color = Fs.Muted) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
        )
        LazyColumn(
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).imePadding(),
        ) {
            items(THE_SPACE_CINEMAS.filter { it.name.contains(query.trim(), ignoreCase = true) }, key = { it.slug }) {
                val on = it.slug == chosen?.slug
                Text(
                    it.name,
                    fontFamily = Bricolage,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    fontSize = 16.sp,
                    color = if (on) Fs.Card else Fs.Ink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) Fs.Ink else Fs.Card)
                        .clickable { onChoose(it) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        }
    }
}

@Composable
private fun ReleaseSettings(
    notify: Boolean,
    onNotify: (Boolean) -> Unit,
    discarded: Int,
    onDiscarded: () -> Unit,
    cinema: String?,
    onCinema: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Chiudi", color = Fs.Ink) } },
        title = { Text("Opzioni", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Avviso settimanale", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Fs.Ink)
                        Text("Il giovedì sera, solo se ci sono film nuovi", fontSize = 13.sp, color = Fs.Muted)
                    }
                    Switch(
                        checked = notify,
                        onCheckedChange = onNotify,
                        colors = SwitchDefaults.colors(checkedTrackColor = Fs.Ink, checkedThumbColor = Fs.Card),
                    )
                }
                OptionRow("Film scartati", discarded.toString(), onDiscarded)
                OptionRow("Il mio The Space", cinema ?: "Da scegliere", onCinema)
            }
        },
    )
}

@Composable
private fun OptionRow(title: String, value: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 8.dp)) {
        Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Fs.Ink)
        Text(value, fontSize = 13.sp, color = Fs.Muted)
    }
}
