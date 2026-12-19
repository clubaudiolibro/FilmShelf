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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val MONTHS = listOf("G", "F", "M", "A", "M", "G", "L", "A", "S", "O", "N", "D")

/** Numbers about the seen films, for one year or for all of them. */
@Composable
fun StatsContent(vm: AppViewModel) {
    val all = remember(vm.seen) { vm.seen.filter { it.status == Status.SEEN } }
    val years = remember(all) { all.mapNotNull { it.addedAt.take(4).toIntOrNull() }.distinct().sortedDescending() }
    var year by rememberSaveable { mutableStateOf<Int?>(null) }
    val films = remember(all, year) {
        if (year == null) all else all.filter { it.addedAt.startsWith(year.toString()) }
    }
    val rated = films.filter { it.rating > 0 }
    val minutes = films.sumOf { it.runtime }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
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
            val byTag = films.flatMap { it.tags }.groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }
            Section("Per tag") {
                if (byTag.isEmpty()) Empty("Nessun tag ancora")
                byTag.forEach { (tag, n) -> BarRow(tag, n, byTag.first().value) }
            }
        }
        item {
            if (year != null) {
                val counts = (1..12).map { m -> films.count { it.addedAt.drop(5).take(2).toIntOrNull() == m } }
                Section("Per mese") { Columns(MONTHS, counts) }
            } else {
                val shown = years.sorted().takeLast(10)
                val counts = shown.map { y -> films.count { it.addedAt.startsWith(y.toString()) } }
                Section("Per anno") { Columns(shown.map { it.toString().takeLast(2) }, counts) }
            }
        }
        item {
            val counts = (1..10).map { v -> rated.count { (it.rating + 1) / 2 == v } }
            Section("Voti") { Columns((1..10).map { it.toString() }, counts) }
        }
        item {
            val byGenre = films.flatMap { it.genres }.groupingBy { it }.eachCount()
                .entries.sortedByDescending { it.value }.take(8)
            Section("Generi") {
                if (byGenre.isEmpty()) Empty("I generi arrivano da TMDB dopo l'aggiunta")
                byGenre.forEach { (g, n) -> BarRow(g, n, byGenre.first().value) }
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

@Composable
private fun BarRow(label: String, value: Int, max: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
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

/** Vertical bars with a label under each, scaled to the tallest. */
@Composable
private fun Columns(labels: List<String>, values: List<Int>) {
    val max = values.maxOrNull()?.takeIf { it > 0 } ?: 1
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier.fillMaxWidth().height(110.dp),
    ) {
        labels.zip(values).forEach { (label, v) ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                if (v > 0) Text(v.toString(), style = MaterialTheme.typography.labelSmall)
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
