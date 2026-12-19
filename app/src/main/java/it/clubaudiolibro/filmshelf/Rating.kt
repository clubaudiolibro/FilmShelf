/*
 * FilmShelf: personal film diary, based on Seenema by Sitavi (GPL-3.0-or-later).
 * Copyright (C) 2026 Sitavi, clubaudiolibro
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A film's rating as a small pill, or "Vota" when it has none. */
@Composable
fun RatingChip(rating: Int, onClick: () -> Unit) {
    if (rating > 0) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
        ) {
            Text(
                formatRating(rating),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    } else {
        OutlinedButton(onClick = onClick) { Text("Vota") }
    }
}

/**
 * The rating pill together with the sheet it opens: everything needed to
 * mark a film seen, or change how it was seen, from any list.
 */
@Composable
fun RateButton(
    vm: AppViewModel,
    id: String,
    title: String,
    originalTitle: String?,
    year: String,
    posterUrl: String?,
    content: @Composable (rating: Int, open: () -> Unit) -> Unit = { rating, open -> RatingChip(rating, open) },
) {
    var editing by remember { mutableStateOf(false) }
    val item = vm.itemOf(id, "movie")
    val rating = if (item?.status == Status.SEEN) item.rating else 0
    content(rating) { editing = true }
    if (editing) {
        SeenDialog(
            vm = vm,
            title = title,
            item = item?.takeIf { it.status == Status.SEEN },
            onSave = { r, date, tags, note ->
                vm.saveSeen(id, title, originalTitle, year, posterUrl, r, date, tags, note)
                editing = false
            },
            onRemove = { vm.removeSeen(id); editing = false },
            onDismiss = { editing = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SeenDialog(
    vm: AppViewModel,
    title: String,
    item: SeenItem?,
    onSave: (rating: Int, date: LocalDate, tags: List<String>, note: String) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    var rating by rememberSaveable { mutableIntStateOf(item?.rating?.takeIf { it > 0 } ?: 14) }
    var date by rememberSaveable {
        mutableStateOf(
            item?.addedAt?.take(10)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
        )
    }
    var tags by rememberSaveable { mutableStateOf(item?.tags ?: emptyList()) }
    var note by rememberSaveable { mutableStateOf(item?.note.orEmpty()) }
    var pickingDate by remember { mutableStateOf(false) }
    var newTag by rememberSaveable { mutableStateOf<String?>(null) }

    if (pickingDate) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let {
                        date = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                    }
                    pickingDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDate = false }) { Text("Annulla") } },
        ) { DatePicker(state) }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Label("VOTO")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedIconButton(onClick = { rating = (rating - 1).coerceAtLeast(1) }) { Text("−") }
                    Text(
                        formatRating(rating),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    FilledIconButton(onClick = { rating = (rating + 1).coerceAtMost(20) }) { Text("+") }
                }
                Slider(
                    value = rating / 2f,
                    onValueChange = { rating = (it * 2).toInt().coerceIn(1, 20) },
                    valueRange = 0.5f..10f,
                    steps = 18,
                )
                Spacer(Modifier.height(8.dp))
                Label("DATA DI VISIONE")
                OutlinedButton(onClick = { pickingDate = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(displayDate(date.toString()))
                }
                Spacer(Modifier.height(12.dp))
                Label("TAG")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    vm.allTags.forEach { tag ->
                        FilterChip(
                            selected = tag in tags,
                            onClick = { tags = if (tag in tags) tags - tag else tags + tag },
                            label = { Text(tag) },
                        )
                    }
                    AssistChip(
                        onClick = { newTag = "" },
                        label = { Text("Nuovo") },
                        leadingIcon = { Icon(Icons.Default.Add, contentDescription = null) },
                    )
                }
                newTag?.let { value ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = value,
                            onValueChange = { newTag = it },
                            label = { Text("Nome del tag") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(6.dp))
                        TextButton(onClick = {
                            val name = value.trim()
                            if (name.isNotEmpty()) {
                                vm.addTag(name)
                                val existing = vm.allTags.firstOrNull { it.equals(name, ignoreCase = true) } ?: name
                                if (existing !in tags) tags = tags + existing
                            }
                            newTag = null
                        }) { Text("Aggiungi") }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Note") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (item != null) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(onClick = onRemove) { Text("Togli dai visti") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(rating, date, tags, note) }) {
                Text(if (item == null) "Aggiungi ai visti" else "Salva")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annulla") } },
    )
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 4.dp),
    )
}
