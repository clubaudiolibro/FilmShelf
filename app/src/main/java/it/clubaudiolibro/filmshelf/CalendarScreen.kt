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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Why a film is on the calendar, in the order its dots are drawn. */
private enum class Mark(val label: String, val color: Color) {
    CINEMA("Cinema", Fs.Accent),
    HOME("Casa", Fs.AtHome),
    OTHER("Altro", Fs.Muted), // seen, but tagged neither way
    RELEASE("In uscita", Fs.Release),
}

private class Entry(val mark: Mark, val item: SeenItem)

/** Every film on its day: seen ones, and those in Watch later coming out from [today] on. */
private fun calendarEntries(items: List<SeenItem>, today: LocalDate): Map<LocalDate, List<Entry>> =
    items.mapNotNull { item ->
        val released = item.status == Status.WATCHLIST
        val iso = if (released) item.releaseDate else item.addedAt.take(10)
        val day = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return@mapNotNull null
        fun tagged(tag: String) = item.tags.any { it.equals(tag, ignoreCase = true) }
        val mark = when {
            released -> if (day < today) return@mapNotNull null else Mark.RELEASE
            tagged("Cinema") -> Mark.CINEMA
            tagged("Casa") -> Mark.HOME
            else -> Mark.OTHER
        }
        day to Entry(mark, item)
    }.groupBy({ it.first }, { it.second }).mapValues { (_, list) -> list.sortedBy { it.mark } }

private fun Month.italian(): String = getDisplayName(TextStyle.FULL_STANDALONE, Locale.ITALIAN)

private fun String.capitalized(): String = replaceFirstChar { it.uppercase() }

private fun filmCount(n: Int): String = if (n == 1) "1 film" else "$n film"

/** A month at a time, with a dot for each film; the films of the picked day are listed below. */
@Composable
fun CalendarScreen(vm: AppViewModel, nav: NavController) {
    val today = LocalDate.now()
    var monthText by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var dayText by rememberSaveable { mutableStateOf<String?>(today.toString()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val month = YearMonth.parse(monthText)
    val day = dayText?.let { LocalDate.parse(it) }
    val entries = remember(vm.seen, today) { calendarEntries(vm.seen, today) }
    val films = day?.let { entries[it] }.orEmpty()

    LaunchedEffect(Unit) { vm.updateReleaseDates() }

    fun show(target: YearMonth) {
        monthText = target.toString()
        // the picked day stays only with its month; on the current one, start from today
        if (day == null || YearMonth.from(day) != target) {
            dayText = today.takeIf { YearMonth.from(it) == target }?.toString()
        }
    }

    Scaffold(
        containerColor = Fs.Bg,
        snackbarHost = { SnackbarHost(vm.snackbarHostState) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp),
            ) {
                SquareButton(Icons.AutoMirrored.Filled.ArrowBack, "Indietro", { nav.popBackStack() })
                Text(
                    "Calendario",
                    fontFamily = Bricolage,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp,
                    color = Fs.Ink,
                    modifier = Modifier.weight(1f),
                )
                TagPill("Oggi", selected = false) {
                    picking = false
                    monthText = YearMonth.from(today).toString()
                    dayText = today.toString()
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item(key = "month") {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Fs.Card)
                            .padding(10.dp)
                    ) {
                        MonthHeader(
                            month, picking,
                            onMove = { show(month.plusMonths(if (picking) it * 12L else it.toLong())) },
                            onPick = { picking = !picking },
                        )
                        if (picking) {
                            val years = remember(entries, month, today) {
                                val all = entries.keys.map { it.year } + month.year + today.year
                                (all.min()..all.max()).toList()
                            }
                            MonthPicker(month, years) { target, done ->
                                show(target)
                                if (done) picking = false
                            }
                        } else {
                            MonthGrid(
                                month, today, day, entries,
                                onDay = { dayText = it.toString() },
                                onMove = { show(month.plusMonths(it.toLong())) },
                            )
                            Legend(entries.any { (d, list) ->
                                YearMonth.from(d) == month && list.any { it.mark == Mark.OTHER }
                            })
                        }
                    }
                }
                item(key = "day") {
                    Text(
                        if (day == null) "Tocca un giorno per vedere i suoi film"
                        else {
                            val name = day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ITALIAN).capitalized()
                            val count = if (films.isEmpty()) "nessun film" else filmCount(films.size)
                            "$name ${day.dayOfMonth} ${day.month.italian()} · $count"
                        },
                        fontFamily = Bricolage,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = Fs.Muted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(films, key = { it.item.id }) { entry ->
                    if (entry.mark == Mark.RELEASE) {
                        WatchTicket(vm, nav, entry.item, "Esce il " + displayDate(entry.item.releaseDate))
                    } else {
                        SeenTicket(vm, nav, entry.item)
                    }
                }
            }
        }
    }
}

/** The month between two arrows; tapping its name opens the choice of month and year. */
@Composable
private fun MonthHeader(month: YearMonth, picking: Boolean, onMove: (Int) -> Unit, onPick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onMove(-1) }) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = if (picking) "Anno precedente" else "Mese precedente",
                tint = Fs.Ink,
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClickLabel = "Scegli mese e anno", onClick = onPick)
                .padding(vertical = 10.dp),
        ) {
            Text(
                "${month.month.italian().capitalized()} ${month.year}",
                fontFamily = Bricolage,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                color = Fs.Ink,
            )
            Icon(
                Icons.Default.ArrowDropDown,
                contentDescription = null,
                tint = Fs.Ink,
                modifier = Modifier.rotate(if (picking) 180f else 0f),
            )
        }
        IconButton(onClick = { onMove(1) }) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = if (picking) "Anno successivo" else "Mese successivo",
                tint = Fs.Ink,
            )
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate?,
    entries: Map<LocalDate, List<Entry>>,
    onDay: (LocalDate) -> Unit,
    onMove: (Int) -> Unit,
) {
    val move by rememberUpdatedState(onMove)
    val first = month.atDay(1)
    val start = first.minusDays(first.dayOfWeek.value - 1L) // weeks begin on Monday
    val weeks = (first.dayOfWeek.value - 1 + month.lengthOfMonth() + 6) / 7
    Column(
        Modifier.pointerInput(Unit) {
            var dragged = 0f
            detectHorizontalDragGestures(
                onDragStart = { dragged = 0f },
                onDragEnd = {
                    if (dragged > 48.dp.toPx()) move(-1) else if (dragged < -48.dp.toPx()) move(1)
                },
            ) { change, amount ->
                change.consume()
                dragged += amount
            }
        }
    ) {
        Row(Modifier.padding(vertical = 6.dp).clearAndSetSemantics {}) {
            "LMMGVSD".forEach {
                Text(
                    it.toString(),
                    fontFamily = Bricolage,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    color = Fs.Muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        repeat(weeks) { week ->
            Row {
                repeat(7) { i ->
                    val date = start.plusDays(week * 7L + i)
                    val inMonth = YearMonth.from(date) == month
                    DayCell(
                        date,
                        inMonth = inMonth,
                        isToday = date == today,
                        isSelected = date == selected,
                        films = if (inMonth) entries[date].orEmpty() else emptyList(),
                        onClick = { onDay(date) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    films: List<Entry>,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val spoken = "${date.dayOfMonth} ${date.month.italian()}" +
        (if (isToday) ", oggi" else "") +
        if (films.isEmpty()) "" else ", " + filmCount(films.size)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(if (inMonth) Modifier.clickable(onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                if (inMonth) {
                    contentDescription = spoken
                    this.selected = isSelected
                    onClick { onClick(); true }
                }
            }
            .padding(top = 3.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(32.dp)
                .then(
                    when {
                        !inMonth -> Modifier
                        isSelected -> Modifier.background(Fs.Ink, CircleShape)
                        isToday -> Modifier.border(2.dp, Fs.Ink, CircleShape)
                        else -> Modifier
                    }
                ),
        ) {
            Text(
                date.dayOfMonth.toString(),
                fontFamily = Bricolage,
                fontWeight = if (inMonth && (isSelected || isToday)) FontWeight.Bold else FontWeight.Medium,
                fontSize = 15.sp,
                color = when {
                    !inMonth -> Fs.Muted.copy(alpha = 0.45f)
                    isSelected -> Fs.Card
                    else -> Fs.Ink
                },
            )
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.height(14.dp),
        ) {
            films.take(MAX_DOTS).forEach { Dot(it.mark.color) }
            if (films.size > MAX_DOTS) {
                Text(
                    "+",
                    fontFamily = Bricolage,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    lineHeight = 12.sp,
                    color = Fs.Ink,
                )
            }
        }
    }
}

private const val MAX_DOTS = 3

@Composable
private fun Dot(color: Color) {
    Box(Modifier.size(8.dp).background(color, CircleShape))
}

@Composable
private fun Legend(withOther: Boolean) {
    HorizontalDivider(color = Fs.Dash, modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(18.dp, Alignment.CenterHorizontally),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Mark.entries.filter { it != Mark.OTHER || withOther }.forEach {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Dot(it.color)
                Text(it.label, fontFamily = Bricolage, fontSize = 12.sp, color = Fs.Muted)
            }
        }
    }
}

/** Years in a row and the twelve months below; picking a month goes to it and closes this. */
@Composable
private fun MonthPicker(month: YearMonth, years: List<Int>, onPick: (YearMonth, done: Boolean) -> Unit) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = years.indexOf(month.year).coerceAtLeast(0))
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
    ) {
        items(years) { year ->
            TagPill(year.toString(), selected = year == month.year) { onPick(month.withYear(year), false) }
        }
    }
    Month.entries.chunked(3).forEach { row ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
        ) {
            row.forEach { m ->
                val on = m == month.month
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) Fs.Ink else Fs.Bg)
                        .clickable { onPick(month.withMonth(m.value), true) },
                ) {
                    Text(
                        m.italian().capitalized(),
                        fontFamily = Bricolage,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 13.sp,
                        color = if (on) Fs.Card else Fs.Ink,
                    )
                }
            }
        }
    }
}
