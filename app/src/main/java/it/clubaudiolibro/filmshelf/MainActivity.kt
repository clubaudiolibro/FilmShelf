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

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    // set by a tap on the weekly notice, until the app has gone there
    private var openReleases by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val drive = DriveBackup(this)
        if (drive.enabled) {
            DriveBackup.schedule(this)
            lifecycleScope.launch { drive.backUpIfDue() }
        }
        if (ReleaseStore(this).notify == true) ReleaseNotice.schedule(this)
        // a rotated or restored screen is where the user left it already
        if (savedInstanceState == null) openReleases = intent.asksForReleases()
        setContent {
            MovieTrackerTheme {
                App(openReleases) { openReleases = false }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.asksForReleases()) openReleases = true
    }

    private fun Intent.asksForReleases() =
        getStringExtra(ReleaseNotice.EXTRA_OPEN) == ReleaseNotice.OPEN_RELEASES
}

@Composable
private fun App(openReleases: Boolean, onReleasesOpened: () -> Unit) {
    val vm: AppViewModel = viewModel()
    val nav = rememberNavController()
    NavHost(nav, startDestination = "home") {
        composable("home") { HomeScreen(vm, nav) }
        composable(
            "title/{type}/{id}",
            arguments = listOf(
                navArgument("type") { type = NavType.StringType },
                navArgument("id") { type = NavType.StringType },
            )
        ) { entry ->
            TitleScreen(
                vm, nav,
                type = entry.arguments?.getString("type") ?: "movie",
                id = entry.arguments?.getString("id") ?: "",
            )
        }
        composable(
            "person/{id}",
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            PersonScreen(vm, nav, id = entry.arguments?.getString("id") ?: "")
        }
        composable(
            "team/{id}",
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            TeamScreen(nav, id = entry.arguments?.getString("id") ?: "")
        }
        composable("about") { AboutScreen(nav) }
        composable("add") { AddScreen(vm, nav) }
        composable("calendar") { CalendarScreen(vm, nav) }
        composable("backup") { BackupScreen(nav) }
        composable("releases") { ReleasesScreen(vm, nav) }
    }
    LaunchedEffect(openReleases) {
        if (openReleases) {
            nav.navigate("releases") { launchSingleTop = true }
            onReleasesOpened()
        }
    }
}
