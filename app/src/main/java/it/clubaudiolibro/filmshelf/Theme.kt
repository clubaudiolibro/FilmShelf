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

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

/** The "Biglietto" look in its Menta palette: one fixed light theme. */
object Fs {
    val Bg = Color(0xFFDCEAE2) // mint ground
    val Card = Color(0xFFF7FBF8) // ticket paper
    val Ink = Color(0xFF123C32) // forest green text
    val Muted = Color(0xFF476A60)
    val Dash = Color(0xFFC2D7CB) // perforation and quiet fills
    val Accent = Color(0xFFE0364F) // cherry
    val AtHome = Color(0xFF2F6FB5) // calendar dot of a film seen at home
    val Release = Color(0xFFE39A00) // calendar dot of a film about to come out
}

val Bricolage = FontFamily(
    Font(R.font.bricolage_400, FontWeight.Normal),
    Font(R.font.bricolage_500, FontWeight.Medium),
    Font(R.font.bricolage_700, FontWeight.Bold),
    Font(R.font.bricolage_800, FontWeight.ExtraBold),
)

private val scheme = lightColorScheme(
    primary = Fs.Ink,
    onPrimary = Fs.Card,
    primaryContainer = Fs.Dash,
    onPrimaryContainer = Fs.Ink,
    secondary = Fs.Accent,
    onSecondary = Color.White,
    secondaryContainer = Fs.Ink,
    onSecondaryContainer = Fs.Card,
    tertiary = Fs.Accent,
    background = Fs.Bg,
    onBackground = Fs.Ink,
    surface = Fs.Bg,
    onSurface = Fs.Ink,
    surfaceVariant = Fs.Dash,
    onSurfaceVariant = Fs.Muted,
    surfaceContainerLowest = Fs.Card,
    surfaceContainerLow = Fs.Card,
    surfaceContainer = Fs.Card,
    surfaceContainerHigh = Fs.Card,
    surfaceContainerHighest = Fs.Card,
    outline = Fs.Muted,
    outlineVariant = Fs.Dash,
    error = Fs.Accent,
)

private fun Typography.withFont(): Typography {
    fun TextStyle.f() = copy(fontFamily = Bricolage)
    return copy(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
    )
}

@Composable
fun MovieTrackerTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = Typography().withFont(), content = content)
}
