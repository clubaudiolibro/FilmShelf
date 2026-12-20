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

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val TicketShape = RoundedCornerShape(14.dp)

/**
 * A film as a cinema ticket: the poster on the stub, a perforated line,
 * then title, details, date and tags, and on the right whatever the list
 * puts there (the rating, or the "seen" check).
 */
@Composable
fun TicketCard(
    title: String,
    meta: String,
    date: String,
    tags: List<String>,
    posterUrl: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    recommendedBy: List<String> = emptyList(),
    trailing: @Composable () -> Unit = {},
) {
    Box(modifier.fillMaxWidth()) {
        Row(
            Modifier
                .fillMaxWidth()
                // as tall as its text needs, never less than a poster: the
                // poster and the perforation then stretch to the full height
                .height(IntrinsicSize.Min)
                .heightIn(min = 111.dp)
                .clip(TicketShape)
                .background(Fs.Card)
                .clickable(onClick = onClick)
        ) {
            Poster(
                posterUrl,
                Modifier
                    .width(74.dp)
                    .fillMaxHeight(),
                width = 185,
                corner = 0.dp,
            )
            DashedLine(Modifier.fillMaxHeight().width(2.dp).padding(vertical = 12.dp))
            Column(
                Modifier
                    .weight(1f)
                    .align(Alignment.CenterVertically)
                    .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    title,
                    fontFamily = Bricolage,
                    fontWeight = FontWeight.Bold,
                    fontSize = 17.sp,
                    lineHeight = 20.sp,
                    color = Fs.Ink,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (meta.isNotBlank()) Text(meta, fontFamily = Bricolage, fontSize = 12.sp, color = Fs.Muted, maxLines = 1)
                if (date.isNotBlank()) Text(date, fontFamily = Bricolage, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = Fs.Ink)
                if (tags.isNotEmpty()) {
                    Text(
                        tags.joinToString(" · ") { it.uppercase() },
                        fontFamily = Bricolage,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 0.6.sp,
                        color = Fs.Accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (recommendedBy.isNotEmpty()) {
                    // a megaphone, then who suggested the film
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_megaphone),
                            contentDescription = "Consigliato da",
                            tint = Fs.Accent,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            recommendedBy.joinToString(", ") { it.uppercase() },
                            fontFamily = Bricolage,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            letterSpacing = 0.6.sp,
                            color = Fs.Accent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 5.dp),
                        )
                    }
                }
            }
            Box(Modifier.padding(end = 14.dp).align(Alignment.CenterVertically)) { trailing() }
        }
        // the two half-moons cut where the stub tears off
        Notch(Modifier.align(Alignment.TopStart).offset(x = 67.dp, y = (-8).dp))
        Notch(Modifier.align(Alignment.BottomStart).offset(x = 67.dp, y = 8.dp))
    }
}

@Composable
private fun Notch(modifier: Modifier) {
    Box(modifier.size(16.dp).clip(CircleShape).background(Fs.Bg))
}

@Composable
fun DashedLine(modifier: Modifier) {
    Canvas(modifier) {
        drawLine(
            color = Fs.Dash,
            start = Offset(size.width / 2, 0f),
            end = Offset(size.width / 2, size.height),
            strokeWidth = size.width,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
        )
    }
}

/** The rating in a dark circle, or an empty ring with "+" before there is one. */
@Composable
fun VoteCircle(rating: Int, onClick: () -> Unit, size: Dp = 46.dp) {
    if (rating > 0) {
        Surface(onClick = onClick, shape = CircleShape, color = Fs.Ink, modifier = Modifier.size(size)) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    formatRating(rating),
                    fontFamily = Bricolage,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = if (rating % 2 == 1) 14.sp else 16.sp,
                    color = Fs.Card,
                )
            }
        }
    } else {
        RingButton(Icons.Default.Add, "Vota", onClick, size)
    }
}

/** A round outlined button, as the "seen" check on a Watch later ticket. */
@Composable
fun RingButton(icon: ImageVector, description: String, onClick: () -> Unit, size: Dp = 46.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .border(2.dp, Fs.Ink, CircleShape)
            .clickable(onClick = onClick)
    ) {
        Icon(icon, contentDescription = description, tint = Fs.Ink, modifier = Modifier.size(20.dp))
    }
}

@Composable
fun CheckRing(onClick: () -> Unit) = RingButton(Icons.Default.Check, "Segna come visto", onClick)

/** The square-ish light button used for back, search and menu. */
@Composable
fun SquareButton(icon: ImageVector, description: String, onClick: () -> Unit, dark: Boolean = false) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (dark) Fs.Ink else Fs.Card,
        contentColor = if (dark) Fs.Bg else Fs.Ink,
        modifier = Modifier.size(44.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = description, modifier = Modifier.size(20.dp))
        }
    }
}

/** The floating pill at the bottom: three sections and the add button. */
@Composable
fun TicketNavBar(selected: Int, onSelect: (Int) -> Unit, onAdd: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(30.dp))
            .background(Fs.Ink)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf("Visti", "Da vedere", "Statistiche").forEachIndexed { i, label ->
            val on = i == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(if (on) Fs.Bg else Fs.Ink)
                    .clickable { onSelect(i) }
            ) {
                Text(
                    label,
                    fontFamily = Bricolage,
                    fontSize = 13.sp,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    color = if (on) Fs.Ink else Fs.Bg,
                )
            }
        }
        Surface(onClick = onAdd, shape = CircleShape, color = Fs.Accent, modifier = Modifier.size(44.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Add, contentDescription = "Aggiungi film", tint = Fs.Ink)
            }
        }
    }
}

/** "2h 4m" from minutes. */
fun runtimeText(minutes: Int): String =
    if (minutes <= 0) "" else if (minutes < 60) "${minutes}m" else "${minutes / 60}h ${minutes % 60}m"

/** A round outlined button holding one character, as the − and + of the rating. */
@Composable
fun RingText(text: String, description: String, onClick: () -> Unit, size: Dp = 44.dp) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .border(2.dp, Fs.Ink, CircleShape)
            .clickable(onClickLabel = description, onClick = onClick)
    ) {
        Text(text, fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Fs.Ink)
    }
}
