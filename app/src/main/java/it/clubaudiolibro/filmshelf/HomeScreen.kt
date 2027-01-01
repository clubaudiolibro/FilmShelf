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
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.navigation.NavController

@Composable
fun HomeScreen(vm: AppViewModel, nav: NavController) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var menuOpen by remember { mutableStateOf(false) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) vm.importCsv(uri)
    }
    Scaffold(
        containerColor = Fs.Bg,
        snackbarHost = { SnackbarHost(vm.snackbarHostState, Modifier.padding(bottom = 80.dp)) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
                ) {
                    Text(
                        when (tab) { 1 -> "Da vedere"; 2 -> "Statistiche"; else -> "FilmShelf" },
                        fontFamily = Bricolage,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 30.sp,
                        letterSpacing = (-0.8).sp,
                        color = Fs.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    SquareButton(
                        ImageVector.vectorResource(R.drawable.ic_calendar), "Calendario",
                        { nav.navigate("calendar") },
                    )
                    SquareButton(Icons.Default.Search, "Cerca", { nav.navigate("add") }, dark = true)
                    Box {
                        SquareButton(Icons.Default.MoreVert, stringResource(R.string.menu), { menuOpen = true })
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.share_csv)) },
                                onClick = { menuOpen = false; shareCsv(context, vm) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.import_csv)) },
                                onClick = { menuOpen = false; importLauncher.launch("*/*") }
                            )
                            DropdownMenuItem(
                                text = { Text("Backup su Google Drive") },
                                onClick = { menuOpen = false; nav.navigate("backup") }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.about)) },
                                onClick = { menuOpen = false; nav.navigate("about") }
                            )
                        }
                    }
                }
                vm.listProblem?.let { NoticeCard(it) }
                // read again each time this screen comes back, e.g. from the backup page
                val backupNotice = remember { DriveBackup(context).overdueNotice() }
                backupNotice?.let { NoticeCard(it) { nav.navigate("backup") } }
                when (tab) {
                    0 -> SeenTab(vm, nav)
                    1 -> WatchTab(vm, nav)
                    else -> StatsContent(vm, nav)
                }
            }
            TicketNavBar(
                selected = tab,
                onSelect = { tab = it },
                onAdd = { nav.navigate("add") },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
            )
        }
    }
}

/** Something the user should know, above the list; tappable when there is a page to fix it. */
@Composable
private fun NoticeCard(text: String, onClick: (() -> Unit)? = null) {
    Text(
        if (onClick != null) "$text Tocca per aprire il backup." else text,
        fontFamily = Bricolage,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        color = Fs.Accent,
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Fs.Card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    )
}

@Composable
private fun SeenTab(vm: AppViewModel, nav: NavController) {
    var sortMenuOpen by remember { mutableStateOf(false) }
    val list = remember(vm.seen, vm.sortMode, vm.sortAsc, vm.tagFilter) { vm.sortedItems(Status.SEEN) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp),
    ) {
        Text(
            "Visti · ${list.size}",
            fontFamily = Bricolage,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = Fs.Muted,
            modifier = Modifier.weight(1f),
        )
        Box {
            TextButton(onClick = { sortMenuOpen = true }) {
                Text(stringResource(sortLabel(vm.sortMode)), color = Fs.Ink, fontSize = 13.sp)
            }
            DropdownMenu(expanded = sortMenuOpen, onDismissRequest = { sortMenuOpen = false }) {
                listOf(SortMode.DATE, SortMode.RATING, SortMode.YEAR).forEach { mode ->
                    DropdownMenuItem(
                        text = { Text(stringResource(sortLabel(mode))) },
                        trailingIcon = if (mode == vm.sortMode) {
                            { Icon(Icons.Default.Check, contentDescription = null) }
                        } else null,
                        onClick = { vm.setSort(mode); sortMenuOpen = false }
                    )
                }
            }
        }
        IconButton(onClick = { vm.setSortDirection(!vm.sortAsc) }) {
            Icon(
                painterResource(R.drawable.ic_arrow_down),
                contentDescription = stringResource(if (vm.sortAsc) R.string.sort_asc else R.string.sort_desc),
                tint = Fs.Ink,
                modifier = Modifier.rotate(if (vm.sortAsc) 180f else 0f),
            )
        }
        IconButton(onClick = { vm.toggleGrid() }) {
            Icon(
                if (vm.gridView) Icons.AutoMirrored.Filled.List else Icons.Default.Menu,
                contentDescription = if (vm.gridView) "Vista a biglietti" else "Vista a griglia",
                tint = Fs.Ink,
            )
        }
    }
    val tags = vm.allTags
    if (tags.isNotEmpty()) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        ) {
            items(tags) { tag -> TagPill(tag, selected = tag in vm.tagFilter) { vm.toggleTagFilter(tag) } }
        }
    }
    when {
        list.isEmpty() -> EmptyNote(
            if (vm.tagFilter.isNotEmpty()) "Nessun film con questi tag"
            else "Tocca + per aggiungere il primo film che hai visto"
        )
        vm.gridView -> PosterGrid(vm, nav, list)
        else -> TicketList(list, vm) { SeenTicket(vm, nav, it) }
    }
}

@Composable
private fun WatchTab(vm: AppViewModel, nav: NavController) {
    val list = remember(vm.seen, vm.sortMode, vm.sortAsc) { vm.sortedItems(Status.WATCHLIST) }
    Text(
        if (list.size == 1) "1 film in programma" else "${list.size} film in programma",
        fontFamily = Bricolage,
        fontSize = 13.sp,
        color = Fs.Muted,
        modifier = Modifier.padding(start = 20.dp, bottom = 10.dp),
    )
    ReleasesCard { nav.navigate("releases") }
    if (list.isEmpty()) {
        EmptyNote("I film da vedere compariranno qui")
        return
    }
    TicketList(list, vm) { WatchTicket(vm, nav, it, "Aggiunto " + displayDate(it.addedAt)) }
}

/** The way into the films in Italian cinemas. */
@Composable
private fun ReleasesCard(onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, bottom = 8.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Fs.Ink)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "Scopri le uscite al cinema",
                fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Fs.Card,
            )
            Text(
                "Scorri le schede e scegli cosa vedere",
                fontFamily = Bricolage, fontSize = 12.sp, color = Fs.Dash,
            )
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Fs.Card)
    }
}

/** A seen film as a ticket, with its rating to tap. */
@Composable
fun SeenTicket(vm: AppViewModel, nav: NavController, item: SeenItem) {
    TicketCard(
        title = item.title,
        meta = listOf(item.year, runtimeText(item.runtime)).filter { it.isNotBlank() }.joinToString(" · "),
        date = displayDate(item.addedAt),
        tags = item.tags,
        posterUrl = item.posterUrl.ifBlank { null },
        onClick = { nav.navigate("title/movie/${item.id}") },
    ) {
        RateButton(vm, item.id, item.title, item.originalTitle, item.year, item.posterUrl)
    }
}

/** A film in Watch later as a ticket, with the "seen" check; [date] is the line under its details. */
@Composable
fun WatchTicket(vm: AppViewModel, nav: NavController, item: SeenItem, date: String) {
    TicketCard(
        title = item.title,
        meta = listOf(item.year, runtimeText(item.runtime)).filter { it.isNotBlank() }.joinToString(" · "),
        date = date,
        tags = emptyList(),
        recommendedBy = item.recommendedBy,
        posterUrl = item.posterUrl.ifBlank { null },
        onClick = { nav.navigate("title/movie/${item.id}") },
    ) {
        RateButton(vm, item.id, item.title, item.originalTitle, item.year, item.posterUrl) { _, open ->
            CheckRing(open)
        }
    }
}

@Composable
private fun TicketList(list: List<SeenItem>, vm: AppViewModel, row: @Composable (SeenItem) -> Unit) {
    val state = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = state,
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(list, key = { it.id }) { row(it) }
        }
        FastScroller(state) { i ->
            list.getOrNull(i)?.let { item ->
                when (vm.sortMode) {
                    SortMode.RATING -> if (item.rating > 0) formatRating(item.rating) else "—"
                    SortMode.YEAR -> item.year.ifBlank { "—" }
                    else -> displayDate(item.addedAt).drop(3)
                }
            }
        }
    }
}

@Composable
private fun EmptyNote(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = Fs.Muted, fontFamily = Bricolage, fontSize = 15.sp)
    }
}

/** Seen films as posters, three per row, each with its rating on top. */
@Composable
private fun PosterGrid(vm: AppViewModel, nav: NavController, list: List<SeenItem>) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 8.dp, bottom = 110.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        gridItems(list, key = { it.id }) { item ->
            Column(Modifier.clickable { nav.navigate("title/movie/${item.id}") }) {
                Box {
                    Poster(
                        item.posterUrl.ifBlank { null },
                        Modifier.fillMaxWidth().aspectRatio(2f / 3f),
                        width = 342,
                        corner = 10.dp,
                    )
                    if (item.rating > 0) {
                        Text(
                            formatRating(item.rating),
                            fontFamily = Bricolage,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 11.sp,
                            color = Fs.Ink,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(6.dp)
                                .background(Fs.Card, RoundedCornerShape(9.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                }
                Text(
                    item.title,
                    fontFamily = Bricolage,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 14.sp,
                    color = Fs.Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(item.year, fontFamily = Bricolage, fontSize = 11.sp, color = Fs.Muted)
            }
        }
    }
}

private fun sortLabel(mode: String): Int = when (mode) {
    SortMode.RATING -> R.string.sort_rating
    SortMode.YEAR -> R.string.sort_year
    else -> R.string.sort_date
}

private fun shareCsv(context: Context, vm: AppViewModel) {
    val file = vm.csvFileForShare()
    val uri = FileProvider.getUriForFile(context, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/csv"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, null))
}
