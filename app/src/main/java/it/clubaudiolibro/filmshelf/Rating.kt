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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.graphics.Color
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
    content: @Composable (rating: Int, open: () -> Unit) -> Unit = { rating, open -> VoteCircle(rating, open) },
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
            onWatchlist = {
                vm.toggleWatchlist(id, "movie", title, year, posterUrl)
                editing = false
            }.takeIf { item == null },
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
    onWatchlist: (() -> Unit)? = null,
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Fs.Card,
        contentColor = Fs.Ink,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(title, fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 20.sp)
            Column {
                Label("DATA DI VISIONE")
                Surface(
                    onClick = { pickingDate = true },
                    shape = RoundedCornerShape(12.dp),
                    color = Fs.Bg,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                ) {
                    Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.padding(horizontal = 14.dp)) {
                        Text(displayDate(date.toString()), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }
            Column {
                Label("VOTO")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RingText("−", "Meno mezzo punto", { rating = (rating - 1).coerceAtLeast(1) }, 44.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(formatRating(rating), fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp)
                        Slider(
                            value = rating / 2f,
                            onValueChange = { rating = (it * 2).toInt().coerceIn(1, 20) },
                            valueRange = 0.5f..10f,
                            steps = 18,
                            colors = SliderDefaults.colors(
                                thumbColor = Fs.Accent,
                                activeTrackColor = Fs.Accent,
                                inactiveTrackColor = Fs.Bg,
                                activeTickColor = Fs.Accent,
                                inactiveTickColor = Fs.Dash,
                            ),
                        )
                    }
                    RingText("+", "Più mezzo punto", { rating = (rating + 1).coerceAtMost(20) }, 44.dp)
                }
            }
            Column {
                Label("TAG")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    vm.allTags.forEach { tag ->
                        TagPill(tag, selected = tag in tags) { tags = if (tag in tags) tags - tag else tags + tag }
                    }
                    TagPill("+ Nuovo", selected = false, dashed = true) { newTag = "" }
                }
                newTag?.let { value ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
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
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(
                    onClick = { onSave(rating, date, tags, note) },
                    colors = ButtonDefaults.buttonColors(containerColor = Fs.Accent, contentColor = Color.White),
                    modifier = Modifier.weight(1f).height(50.dp),
                ) { Text(if (item == null) "Aggiungi ai visti" else "Salva", fontWeight = FontWeight.Bold) }
                if (onWatchlist != null && item == null) {
                    OutlinedButton(onClick = onWatchlist, modifier = Modifier.height(50.dp)) {
                        Text("Da vedere", fontWeight = FontWeight.Bold)
                    }
                }
            }
            if (item != null) {
                TextButton(onClick = onRemove) { Text("Togli dai visti", color = Fs.Accent) }
            }
        }
    }
}

/**
 * "Consigliato da" for a film in Watch later: everyone the user has named,
 * to switch on or off, "+ Persona" to name someone new, and "Modifica" to
 * rename or delete a name on every film.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecommendedByEditor(vm: AppViewModel, id: String, picked: List<String>, modifier: Modifier = Modifier) {
    var newPerson by rememberSaveable { mutableStateOf<String?>(null) }
    var managing by rememberSaveable { mutableStateOf(false) }
    var editedPerson by rememberSaveable { mutableStateOf<String?>(null) }
    val people = vm.allPeople
    if (people.isEmpty()) managing = false

    editedPerson?.let { person -> PersonDialog(vm, person, onDismiss = { editedPerson = null }) }

    Column(modifier) {
        Label("CONSIGLIATO DA")
        if (managing) {
            Text(
                "Tocca un nome per modificarlo o eliminarlo",
                fontSize = 13.sp,
                color = Fs.Muted,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            people.forEach { person ->
                TagPill(person, selected = !managing && person in picked) {
                    if (managing) editedPerson = person
                    else vm.setRecommendedBy(id, if (person in picked) picked - person else picked + person)
                }
            }
            if (managing) {
                TagPill("Fine", selected = true) { managing = false }
            } else {
                TagPill("+ Persona", selected = false, dashed = true) { newPerson = "" }
                if (people.isNotEmpty()) {
                    TagPill("Modifica", selected = false, dashed = true) { newPerson = null; managing = true }
                }
            }
        }
        newPerson?.let { value ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                OutlinedTextField(
                    value = value,
                    onValueChange = { newPerson = it },
                    label = { Text("Chi te l'ha consigliato") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(6.dp))
                TextButton(onClick = {
                    vm.addPerson(value)?.let { name ->
                        if (name !in picked) vm.setRecommendedBy(id, picked + name)
                    }
                    newPerson = null
                }) { Text("Aggiungi") }
            }
        }
    }
}

/** Renames someone in "Consigliato da", or deletes them after asking once more. */
@Composable
private fun PersonDialog(vm: AppViewModel, person: String, onDismiss: () -> Unit) {
    var name by rememberSaveable(person) { mutableStateOf(person) }
    var deleting by rememberSaveable(person) { mutableStateOf(false) }
    val films = vm.filmsSuggestedBy(person)
    if (deleting) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Eliminare «$person»?") },
            text = {
                Text(
                    when (films) {
                        0 -> "Nessun film ha questo nome."
                        1 -> "Il nome sparisce anche dal film che lo riporta. Il film resta nel tuo elenco."
                        else -> "Il nome sparisce anche dai $films film che lo riportano. I film restano nel tuo elenco."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.deletePerson(person); onDismiss() }) { Text("Elimina", color = Fs.Accent) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Annulla") } },
        )
        return
    }
    val other = vm.otherPersonNamed(name, person)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Modifica nome") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Chi te l'ha consigliato") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (other != null) Text("«$other» c'è già: le due voci diventano una sola.")
                else if (films > 1) Text("Il nome cambia in tutti i $films film che lo riportano.")
            }
        },
        confirmButton = {
            TextButton(
                onClick = { vm.renamePerson(person, name); onDismiss() },
                enabled = name.isNotBlank(),
            ) { Text(if (other != null) "Unisci" else "Salva") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { deleting = true }) { Text("Elimina", color = Fs.Accent) }
                TextButton(onClick = onDismiss) { Text("Annulla") }
            }
        },
    )
}

/** A tag to switch on or off; the dashed one adds a new tag. */
@Composable
fun TagPill(text: String, selected: Boolean, dashed: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Fs.Ink else Color.Transparent,
        contentColor = if (selected) Fs.Card else if (dashed) Fs.Muted else Fs.Ink,
        border = BorderStroke(1.5.dp, if (dashed) Fs.Muted else Fs.Ink),
    ) {
        Text(
            text,
            fontFamily = Bricolage,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        fontFamily = Bricolage,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        color = Fs.Muted,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}
