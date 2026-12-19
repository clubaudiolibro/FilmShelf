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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

/** Search TMDB for a film to add, or a person to look up. */
@Composable
fun AddScreen(vm: AppViewModel, nav: NavController) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    var picked by remember { mutableStateOf<SuggestItem?>(null) }
    Scaffold(containerColor = Fs.Bg) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            ) {
                SquareButton(Icons.Default.Close, "Chiudi", { vm.onQueryChange(""); nav.popBackStack() })
                Text("Aggiungi film", fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, color = Fs.Ink)
            }
            BasicTextField(
                value = vm.query,
                onValueChange = vm::onQueryChange,
                singleLine = true,
                textStyle = TextStyle(fontFamily = Bricolage, fontSize = 16.sp, color = Fs.Ink),
                cursorBrush = SolidColor(Fs.Accent),
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Fs.Card)
                    .border(2.dp, Fs.Ink, RoundedCornerShape(14.dp))
                    .focusRequester(focus),
                decorationBox = { field ->
                    Box(Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                        if (vm.query.isEmpty()) {
                            Text("Titolo del film o nome", fontFamily = Bricolage, fontSize = 16.sp, color = Fs.Muted)
                        }
                        field()
                    }
                },
            )
            if (vm.searching) {
                LinearProgressIndicator(
                    color = Fs.Accent,
                    trackColor = Fs.Dash,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                )
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(vm.results, key = { it.kind + it.id }) { r ->
                    ResultRow(r, vm) {
                        if (r.isPerson) nav.navigate("person/${r.id}") else picked = r
                    }
                }
                if (!vm.searching && vm.searchFailed) {
                    item {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                            Text("TMDB non raggiungibile", color = Fs.Muted)
                            TextButton(onClick = { vm.retrySearch() }) { Text("Riprova") }
                        }
                    }
                } else if (!vm.searching && vm.query.isNotBlank() && vm.results.isEmpty()) {
                    item { Text("Nessun risultato", color = Fs.Muted, modifier = Modifier.padding(8.dp)) }
                }
            }
        }
    }
    picked?.let { r ->
        val item = vm.itemOf(r.id, "movie")
        if (item?.status == Status.SEEN) {
            // already seen: the film page has everything about it
            LaunchedEffect(r.id) { picked = null; nav.navigate("title/movie/${r.id}") }
        } else {
            SeenDialog(
                vm = vm,
                title = r.l,
                item = null,
                onSave = { rating, date, tags, note ->
                    vm.saveSeen(r.id, r.l, r.s, r.year, r.i?.imageUrl, rating, date, tags, note)
                    picked = null
                },
                onRemove = { picked = null },
                onDismiss = { picked = null },
                onWatchlist = if (item == null) {
                    { vm.toggleWatchlist(r.id, "movie", r.l, r.year, r.i?.imageUrl); picked = null }
                } else null,
            )
        }
    }
}

@Composable
private fun ResultRow(r: SuggestItem, vm: AppViewModel, onClick: () -> Unit) {
    val status = if (r.isPerson) null else vm.statusOf(r.id, "movie")
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (status != null) Fs.Card else Fs.Bg)
            .clickable(onClick = onClick)
            .padding(8.dp),
    ) {
        if (r.isPerson) {
            PersonImage(r.i?.imageUrl, Modifier.size(48.dp).clip(CircleShape))
        } else {
            Poster(r.i?.imageUrl, Modifier.width(36.dp).height(54.dp), width = 185, corner = 6.dp)
        }
        Column(Modifier.weight(1f)) {
            Text(
                r.l,
                fontFamily = Bricolage,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = Fs.Ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = if (r.isPerson) r.s ?: "Persona"
            else listOfNotNull(r.year.ifBlank { null }, r.s).joinToString(" · ")
            if (meta.isNotBlank()) Text(meta, fontFamily = Bricolage, fontSize = 12.sp, color = Fs.Muted, maxLines = 1)
        }
        when (status) {
            Status.SEEN -> Text(formatRating(vm.ratingOf(r.id, "movie")), fontWeight = FontWeight.ExtraBold, color = Fs.Accent)
            Status.WATCHLIST -> Text("Da vedere", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Fs.Muted)
        }
    }
}
