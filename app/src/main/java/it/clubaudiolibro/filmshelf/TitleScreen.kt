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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import androidx.navigation.NavController
import coil.compose.AsyncImage
import kotlinx.coroutines.CancellationException
import java.net.URLEncoder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TitleScreen(vm: AppViewModel, nav: NavController, type: String, id: String) {
    // a film opened lately shows at once, with no spinner
    var detail by remember { mutableStateOf(Tmdb.recentTitle(id)) }
    var error by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(type, id, reload) {
        error = false
        try {
            detail = Tmdb.title(id).also { vm.refreshPoster(id, type, it.primaryImage?.url) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = true
        }
    }
    Scaffold(
        containerColor = Fs.Bg,
        snackbarHost = { SnackbarHost(vm.snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(containerColor = Fs.Bg),
                title = {},
                navigationIcon = {
                    IconButton(onClick = { nav.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                }
            )
        }
    ) { padding ->
        // with no internet, a film in the list still opens with what the list knows
        val saved = if (error && detail == null) vm.itemOf(id, type) else null
        val d = detail ?: saved?.toTitle()
        when {
            error && d == null -> Centered(Modifier.padding(padding)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.load_error))
                    TextButton(onClick = { reload++ }) { Text(stringResource(R.string.retry)) }
                }
            }
            d == null -> Centered(Modifier.padding(padding)) { CircularProgressIndicator() }
            else -> TitleContent(
                vm, nav, type, d, Modifier.padding(padding),
                onRetry = if (saved != null) { { reload++ } } else null,
            )
        }
    }
}

/** The little a saved film knows about itself, in the shape this screen reads. */
private fun SeenItem.toTitle() = GqlTitle(
    id = id,
    titleText = GqlText(title),
    originalTitle = originalTitle,
    titleType = GqlTitleType("movie"),
    releaseYear = GqlYear(year.toIntOrNull()),
    runtime = GqlRuntime(runtime * 60),
    genres = GqlGenres(genres.map { GqlGenre(it) }),
    primaryImage = GqlImage(posterUrl.ifBlank { null }),
)

@Composable
private fun TitleContent(
    vm: AppViewModel,
    nav: NavController,
    type: String,
    d: GqlTitle,
    modifier: Modifier,
    onRetry: (() -> Unit)? = null, // set when only the saved data could be shown
) {
    val context = LocalContext.current
    LazyColumn(modifier.fillMaxSize()) {
        if (onRetry != null) {
            item {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                ) {
                    Text(
                        "TMDB non raggiungibile: ecco i dati salvati",
                        style = MaterialTheme.typography.bodySmall,
                        color = Fs.Muted,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.retry)) }
                }
            }
        }
        item {
            var showPoster by remember { mutableStateOf(false) }
            if (showPoster) {
                Dialog(
                    onDismissRequest = { showPoster = false },
                    properties = DialogProperties(usePlatformDefaultWidth = false)
                ) {
                    AsyncImage(
                        model = Tmdb.thumb(d.primaryImage?.url, 1280),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                            .clickable(interactionSource = null, indication = null) { showPoster = false }
                    )
                }
            }
            Row(Modifier.padding(16.dp)) {
                Poster(
                    d.primaryImage?.url,
                    Modifier
                        .width(110.dp)
                        .height(165.dp)
                        .clickable(interactionSource = null, indication = null) { showPoster = true },
                    width = 500
                )
                Column(Modifier.padding(start = 16.dp)) {
                    Text(d.displayTitle, fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 28.sp, color = Fs.Ink)
                    d.otherTitle?.let {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    val info = listOfNotNull(
                        d.yearText.ifBlank { null },
                        d.runtime?.seconds?.takeIf { it > 0 }?.let { "${it / 60} min" },
                    ).joinToString("  •  ")
                    val score = d.ratingsSummary?.aggregateRating?.takeIf { it > 0 }?.let {
                        if (vm.showImdbScore) "TMDB " + "%.1f".format(it) + "/10"
                        else stringResource(R.string.imdb_hidden)
                    }
                    if (info.isNotBlank() || score != null) {
                        Text(
                            buildAnnotatedString {
                                append(info)
                                if (score != null) {
                                    if (info.isNotBlank()) append("  •  ")
                                    // the score alone answers the tap, so the rest
                                    // of the line stays plain text
                                    withLink(
                                        // styled like the rest of the line: it toggles
                                        // the score, it does not open a page
                                        LinkAnnotation.Clickable(
                                            "score",
                                            TextLinkStyles(SpanStyle(textDecoration = TextDecoration.None)),
                                        ) { vm.toggleImdbScore() }
                                    ) { append(score) }
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val genres = d.genres?.genres.orEmpty()
                    if (genres.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            genres.joinToString { it.text },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    // Directors for movies, Creator for series, Writers, ... (cast has its own row)
                    d.principalCredits.filter { it.category?.id != "cast" }.forEach { group ->
                        val names = group.credits.mapNotNull { it.name?.nameText?.text }
                        if (names.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                (group.category?.text ?: "") + ": " + names.joinToString(", "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                val overview = d.plot?.plotText?.plainText
                if (!overview.isNullOrBlank()) {
                    Text(overview, style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(12.dp))
                }
                RateButton(
                    vm, d.id, d.displayTitle, d.originalTitle, d.yearText, d.primaryImage?.url,
                ) { rating, open ->
                    if (rating > 0) {
                        val item = vm.itemOf(d.id, type)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Fs.Card)
                                .clickable(onClick = open)
                        ) {
                            Column(
                                Modifier.weight(1f).padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("IL TUO BIGLIETTO", fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.8.sp, color = Fs.Muted)
                                Text(displayDate(item?.addedAt.orEmpty()), fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Fs.Ink)
                                item?.tags?.takeIf { it.isNotEmpty() }?.let { tags ->
                                    Text(tags.joinToString(" · ") { it.uppercase() }, fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 0.6.sp, color = Fs.Accent)
                                }
                                item?.note?.takeIf { it.isNotBlank() }?.let {
                                    Text(it, fontFamily = Bricolage, fontSize = 13.sp, lineHeight = 18.sp, color = Fs.Ink)
                                }
                            }
                            DashedLine(Modifier.width(2.dp).height(110.dp).padding(vertical = 12.dp).align(Alignment.CenterVertically))
                            Column(
                                Modifier.width(88.dp).align(Alignment.CenterVertically),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(formatRating(rating), fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 38.sp, color = Fs.Ink)
                                Text("su 10", fontFamily = Bricolage, fontSize = 12.sp, color = Fs.Muted)
                            }
                        }
                    } else {
                        androidx.compose.material3.Button(
                            onClick = open,
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Fs.Accent, contentColor = androidx.compose.ui.graphics.Color.White),
                            modifier = Modifier.fillMaxWidth().height(50.dp),
                        ) { Text("Aggiungi ai visti", fontWeight = FontWeight.Bold) }
                    }
                }
                val inWatchlist = vm.statusOf(d.id, type) == Status.WATCHLIST
                TextButton(
                    onClick = {
                        vm.toggleWatchlist(
                            d.id, type, d.displayTitle, d.yearText, d.primaryImage?.url,
                        )
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Icon(
                        painterResource(
                            if (inWatchlist) R.drawable.ic_watch_later_filled else R.drawable.ic_watch_later
                        ),
                        contentDescription = null
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(if (inWatchlist) R.string.watchlist_remove else R.string.watchlist_add))
                }
                if (inWatchlist) {
                    RecommendedByEditor(
                        vm, d.id, vm.itemOf(d.id, type)?.recommendedBy.orEmpty(),
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                run {
                    OutlinedButton(
                        onClick = {
                            val q = URLEncoder.encode("${d.displayTitle} ${d.yearText} trailer", "UTF-8")
                            val link = d.youtubeKey?.let { "https://www.youtube.com/watch?v=$it" }
                                ?: "https://www.youtube.com/results?search_query=$q"
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link)))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.trailer))
                    }
                }
            }
        }
        val cast = d.credits?.edges.orEmpty().mapNotNull { it.node }.filter { it.name != null }
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 16.dp)
            ) {
                Text(
                    stringResource(if (cast.isNotEmpty()) R.string.cast else R.string.team),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = { nav.navigate("team/${d.id}") }) {
                    Text(stringResource(R.string.full_team))
                }
            }
        }
        if (cast.isNotEmpty()) {
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)) {
                    itemsIndexed(cast) { _, node ->
                        CastCard(node) { nav.navigate("person/${node.name!!.id}") }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
private fun TrailerPlayer(url: String, thumbUrl: String?, modifier: Modifier) {
    var playing by remember { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        if (!playing) {
            AsyncImage(
                model = Tmdb.thumb(thumbUrl, 780),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            )
            FilledIconButton(onClick = { playing = true }, modifier = Modifier.size(64.dp)) {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.play_trailer),
                    modifier = Modifier.size(36.dp)
                )
            }
        } else {
            val context = LocalContext.current
            val player = remember {
                ExoPlayer.Builder(context).build().apply {
                    setMediaItem(MediaItem.fromUri(url))
                    playWhenReady = true
                    prepare()
                }
            }
            DisposableEffect(Unit) {
                onDispose { player.release() }
            }
            AndroidView(
                factory = { ctx ->
                    val view = android.view.LayoutInflater.from(ctx)
                        .inflate(R.layout.trailer_player, null) as PlayerView
                    view.player = player
                    view
                },
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

@Composable
private fun CastCard(node: GqlCastNode, onClick: () -> Unit) {
    val name = node.name ?: return
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(92.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        PersonImage(
            name.primaryImage?.url,
            Modifier
                .size(76.dp)
                .clip(CircleShape)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            name.nameText?.text ?: "",
            style = MaterialTheme.typography.labelMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        val character = node.characters?.firstOrNull()?.name
        if (!character.isNullOrBlank()) {
            Text(
                character,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}
