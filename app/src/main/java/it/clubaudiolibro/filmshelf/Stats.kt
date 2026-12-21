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

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

private val MONTHS = listOf("G", "F", "M", "A", "M", "G", "L", "A", "S", "O", "N", "D")
private val MONTH_NAMES = listOf(
    "Gennaio", "Febbraio", "Marzo", "Aprile", "Maggio", "Giugno",
    "Luglio", "Agosto", "Settembre", "Ottobre", "Novembre", "Dicembre",
)

/** Room the floating bar of HomeScreen takes at the bottom: 56dp tall, 16dp from the edge. */
private val NAV_BAR_SPACE = 72.dp

/** One bar the user tapped: which chart, which bar, and the films in it. */
private data class Pick(val chart: String, val key: String, val title: String, val films: List<SeenItem>)

/** Numbers about the seen films, for one year or for all of them. */
@Composable
fun StatsContent(vm: AppViewModel, nav: NavController) {
    val all = remember(vm.seen) { vm.seen.filter { it.status == Status.SEEN } }
    val years = remember(all) { all.mapNotNull { it.addedAt.take(4).toIntOrNull() }.distinct().sortedDescending() }
    var year by rememberSaveable { mutableStateOf<Int?>(null) }
    val films = remember(all, year) {
        if (year == null) all else all.filter { it.addedAt.startsWith(year.toString()) }
    }
    val rated = films.filter { it.rating > 0 }
    val minutes = films.sumOf { it.runtime }

    // the bar the user tapped; a new year, or new data, closes the panel
    var pick by remember(films) { mutableStateOf<Pick?>(null) }
    fun toggle(p: Pick) {
        pick = if (pick?.chart == p.chart && pick?.key == p.key) null else p
    }
    BackHandler(enabled = pick != null) { pick = null }

    val density = LocalDensity.current
    val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var panelHeight by remember { mutableIntStateOf(0) }
    val panelSpace = if (pick != null) with(density) { panelHeight.toDp() } + 8.dp else 0.dp

    // keeps showing the last pick while the panel slides away
    val lastPick = remember { arrayOfNulls<Pick>(1) }
    pick?.let { lastPick[0] = it }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val panelMax = maxHeight * 0.45f
        LazyColumn(
            contentPadding = PaddingValues(
                start = 16.dp, end = 16.dp, top = 16.dp,
                bottom = navInset + NAV_BAR_SPACE + 16.dp + panelSpace,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(selected = year == null, onClick = { year = null }, label = { Text("Sempre") })
                    }
                    items(years) { y ->
                        FilterChip(selected = year == y, onClick = { year = y }, label = { Text(y.toString()) })
                    }
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Kpi(films.size.toString(), "film visti", Modifier.weight(1f))
                    Kpi((minutes / 60).toString(), "ore", Modifier.weight(1f))
                    Kpi(
                        if (rated.isEmpty()) "—"
                        else "%.1f".format(rated.sumOf { it.rating } / 2.0 / rated.size),
                        "voto medio",
                        Modifier.weight(1f),
                    )
                }
            }
            item {
                val byTag = films.flatMap { it.tags }.distinct()
                    .map { tag -> tag to films.filter { tag in it.tags } }
                    .sortedByDescending { it.second.size }
                val sel = pick?.takeIf { it.chart == "tag" }?.key
                Section("Per tag") {
                    if (byTag.isEmpty()) Empty("Nessun tag ancora")
                    byTag.forEach { (tag, list) ->
                        BarRow(tag, list.size, byTag.first().second.size, sel) {
                            toggle(Pick("tag", tag, "Tag · $tag", list))
                        }
                    }
                }
            }
            item {
                if (year != null) {
                    val groups = (1..12).map { m -> films.filter { it.addedAt.drop(5).take(2).toIntOrNull() == m } }
                    val sel = pick?.takeIf { it.chart == "month" }?.key
                    Section("Per mese") {
                        Columns(MONTHS, groups, sel) { i ->
                            toggle(Pick("month", MONTHS[i] + i, "${MONTH_NAMES[i]} $year", groups[i]))
                        }
                    }
                } else {
                    val shown = years.sorted().takeLast(10)
                    val groups = shown.map { y -> films.filter { it.addedAt.startsWith(y.toString()) } }
                    val labels = shown.map { it.toString().takeLast(2) }
                    val sel = pick?.takeIf { it.chart == "year" }?.key
                    Section("Per anno") {
                        Columns(labels, groups, sel) { i ->
                            toggle(Pick("year", labels[i] + i, "Visti nel ${shown[i]}", groups[i]))
                        }
                    }
                }
            }
            item {
                val labels = (1..10).map { it.toString() }
                val groups = (1..10).map { v -> rated.filter { (it.rating + 1) / 2 == v } }
                val sel = pick?.takeIf { it.chart == "vote" }?.key
                Section("Voti") {
                    Columns(labels, groups, sel) { i ->
                        toggle(Pick("vote", labels[i] + i, "Voto ${labels[i]}", groups[i]))
                    }
                }
            }
            item {
                val byGenre = films.flatMap { it.genres }.distinct()
                    .map { g -> g to films.filter { g in it.genres } }
                    .sortedByDescending { it.second.size }.take(8)
                val sel = pick?.takeIf { it.chart == "genre" }?.key
                Section("Generi") {
                    if (byGenre.isEmpty()) Empty("I generi arrivano da TMDB dopo l'aggiunta")
                    byGenre.forEach { (g, list) ->
                        BarRow(g, list.size, byGenre.first().second.size, sel) {
                            toggle(Pick("genre", g, g, list))
                        }
                    }
                }
            }
        }

        // one panel for every chart: it opens above the bottom bar when a bar is tapped
        AnimatedVisibility(
            visible = pick != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(start = 12.dp, end = 12.dp, bottom = navInset + NAV_BAR_SPACE + 8.dp)
                .onSizeChanged { panelHeight = it.height },
        ) {
            lastPick[0]?.let { p ->
                PickPanel(
                    p,
                    maxHeight = panelMax,
                    onClose = { pick = null },
                    onOpen = { nav.navigate("title/movie/${it.id}") },
                )
            }
        }
    }
}

@Composable
private fun PickPanel(p: Pick, maxHeight: Dp, onClose: () -> Unit, onOpen: (SeenItem) -> Unit) {
    val list = remember(p) { p.films.sortedByDescending { it.addedAt } }
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Fs.Card),
        elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 4.dp, top = 6.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    p.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Fs.Ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    if (list.size == 1) "1 film" else "${list.size} film",
                    style = MaterialTheme.typography.labelMedium,
                    color = Fs.Muted,
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, contentDescription = "Chiudi", tint = Fs.Ink)
            }
        }
        HorizontalDivider(color = Fs.Dash, modifier = Modifier.padding(top = 6.dp))
        LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
            items(list) { item ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onOpen(item) }
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = Fs.Ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        listOfNotNull(
                            item.year.takeIf { it.isNotBlank() },
                            if (item.rating > 0) "★ ${formatRating(item.rating)}" else null,
                            "visto il ${displayDate(item.addedAt)}",
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = Fs.Muted,
                    )
                }
            }
        }
    }
}

@Composable
private fun Kpi(value: String, label: String, modifier: Modifier) {
    Card(modifier) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun Empty(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Full strength for the tapped bar, faded for the others while one is tapped. */
@Composable
private fun barAlpha(selected: String?, key: String): Float {
    val target = if (selected == null || selected == key) 1f else 0.3f
    return animateFloatAsState(target, label = "barAlpha").value
}

@Composable
private fun BarRow(label: String, value: Int, max: Int, selected: String?, onTap: () -> Unit) {
    val on = selected == label
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(interactionSource = null, indication = null, onClick = onTap)
            .alpha(barAlpha(selected, label))
            .padding(vertical = 2.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(110.dp),
        )
        Box(
            Modifier
                .weight(1f)
                .height(10.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(5.dp))
        ) {
            Box(
                Modifier
                    .fillMaxWidth(if (max > 0) value.toFloat() / max else 0f)
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(5.dp))
            )
        }
        Text(
            value.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(36.dp).padding(start = 8.dp),
        )
    }
}

/**
 * Vertical bars with a label under each, scaled to the tallest.
 * Tapping a bar that has films calls [onTap] with its index; [selected] is the key of the tapped one.
 */
@Composable
private fun Columns(labels: List<String>, groups: List<List<SeenItem>>, selected: String?, onTap: (Int) -> Unit) {
    val values = groups.map { it.size }
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.fillMaxWidth().height(110.dp),
    ) {
        labels.zip(values).forEachIndexed { i, (label, v) ->
            val key = label + i
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(enabled = v > 0, interactionSource = null, indication = null) { onTap(i) }
                    .alpha(barAlpha(selected, key)),
            ) {
                if (v > 0) {
                    Text(
                        v.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (selected == key) FontWeight.Bold else FontWeight.Normal,
                    )
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((70f * v / max).dp.coerceAtLeast(2.dp))
                        .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(4.dp))
                )
                Spacer(Modifier.height(4.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
