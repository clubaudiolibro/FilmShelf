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

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** Turns the weekly Google Drive copy on and off, and makes one on demand. */
@Composable
fun BackupScreen(nav: NavController) {
    val context = LocalContext.current
    val drive = remember { DriveBackup(context) }
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(drive.enabled) }
    var last by remember { mutableLongStateOf(drive.lastBackupMillis) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    fun finish(problem: String?) {
        busy = false
        enabled = drive.enabled
        last = drive.lastBackupMillis
        message = problem?.let { "Backup non riuscito. $it" } ?: "Backup fatto su Google Drive"
    }

    suspend fun connect(authorization: DriveAuthorization) {
        when (authorization) {
            is DriveAuthorization.Granted -> finish(drive.connect(authorization.token))
            is DriveAuthorization.Failed -> {
                busy = false
                message = "Collegamento a Google Drive non riuscito. ${authorization.reason}"
            }
            is DriveAuthorization.NeedsConsent -> {
                busy = false
                message = "Collegamento a Google Drive non riuscito"
            }
        }
    }

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        scope.launch { connect(drive.consentResult(result.data)) }
    }

    fun turnOn() {
        busy = true
        message = null
        scope.launch {
            when (val a = drive.authorize()) {
                is DriveAuthorization.NeedsConsent ->
                    consent.launch(IntentSenderRequest.Builder(a.intent.intentSender).build())
                else -> connect(a)
            }
        }
    }

    Scaffold(containerColor = Fs.Bg) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SquareButton(Icons.AutoMirrored.Filled.ArrowBack, "Indietro", { nav.popBackStack() })
                Text("Backup", fontFamily = Bricolage, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, color = Fs.Ink)
            }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Fs.Card).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Google Drive", fontFamily = Bricolage, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Fs.Ink)
                        Text(
                            "Una volta a settimana, con il Wi-Fi, nella cartella «FilmShelf backup». Restano gli ultimi 3.",
                            fontFamily = Bricolage, fontSize = 13.sp, color = Fs.Muted,
                        )
                    }
                    Switch(
                        checked = enabled,
                        enabled = !busy,
                        onCheckedChange = { on ->
                            if (on) turnOn() else { drive.disconnect(); enabled = false; message = null }
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = Fs.Ink, checkedThumbColor = Fs.Card),
                    )
                }
                Text(
                    if (last > 0) "Ultimo backup: " + displayDate(
                        Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate().toString()
                    ) else "Nessun backup ancora",
                    fontFamily = Bricolage, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Fs.Ink,
                )
                if (enabled) {
                    Button(
                        onClick = {
                            busy = true
                            message = null
                            scope.launch { finish(drive.backUpNow()) }
                        },
                        enabled = !busy,
                        colors = ButtonDefaults.buttonColors(containerColor = Fs.Accent, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text(if (busy) "Backup in corso…" else "Fai il backup ora", fontWeight = FontWeight.Bold) }
                }
                message?.let { Text(it, fontFamily = Bricolage, fontSize = 13.sp, color = Fs.Muted) }
            }
            Text(
                "Per ripristinare: scarica da Drive il file più recente, poi nel menu ⋮ scegli «Importa CSV».",
                fontFamily = Bricolage, fontSize = 13.sp, color = Fs.Muted,
            )
        }
    }
}
