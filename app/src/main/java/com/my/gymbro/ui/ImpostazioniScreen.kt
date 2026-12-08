package com.my.gymbro.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.my.gymbro.GymBroApplication
import com.my.gymbro.data.Figura
import com.my.gymbro.data.Tema
import java.time.LocalDate

/** Impostazioni dell'app: aspetto, mappa dei muscoli, Gym Buddy, backup e informazioni. */
@Composable
fun ImpostazioniScreen(temaCorrente: Tema, onTema: (Tema) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.applicationContext as GymBroApplication
    val figura by app.impostazioni.figura.collectAsStateWithLifecycle()
    val backup: BackupViewModel = viewModel(factory = BackupViewModel.Factory)
    val buddy: GymBuddyViewModel = viewModel(factory = GymBuddyViewModel.Factory)
    val vistaBuddy by buddy.vista.collectAsStateWithLifecycle()
    var regoleBuddy by remember { mutableStateOf(false) }

    val salva = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri?.let(backup::esporta)
    }
    // Molti file manager non riconoscono il tipo dei .json/.zip: si accetta qualsiasi file e lo si controlla.
    val apri = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(backup::leggi)
    }
    // Versione e numero di build: dicono quale APK ha installato chi usa l'app.
    val versione = remember {
        runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            "${info.versionName} (build ${info.longVersionCode})"
        }.getOrDefault("?")
    }

    Column(
        modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RiquadroProfilo(titolo = "Aspetto") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Tema.entries.forEach { t -> ChipForge(t == temaCorrente, { onTema(t) }, t.label) }
            }
        }

        RiquadroProfilo(titolo = "Mappa dei muscoli") {
            TestoSecondario("La persona su cui vedi i muscoli coinvolti negli esercizi.")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Figura.entries.forEach { f -> ChipForge(f == figura, { app.impostazioni.impostaFigura(f) }, f.label) }
            }
        }

        RiquadroProfilo(titolo = "Gym Buddy") {
            TestoSecondario(
                "Obiettivo per i nuovi esercizi, kg di incremento per attrezzo, attrezzi disponibili e " +
                    "quando suggerire esercizi simili."
            )
            BottoneSecondario(
                "Regole di Gym Buddy",
                { regoleBuddy = true },
                Modifier.fillMaxWidth(),
                icona = Icons.Filled.Tune,
            )
        }

        RiquadroProfilo(titolo = "Dati") {
            TestoSecondario("Esporta schede, storico, Gym Buddy, profilo e foto in un file zip, o ripristinali da un backup.")
            BottoneSecondario(
                "Esporta dati",
                { salva.launch("gymbro-backup-${LocalDate.now()}.zip") },
                Modifier.fillMaxWidth(),
                icona = Icons.Filled.FileUpload,
            )
            BottoneSecondario(
                "Importa dati",
                { apri.launch(arrayOf("*/*")) },
                Modifier.fillMaxWidth(),
                icona = Icons.Filled.FileDownload,
            )
        }

        RiquadroProfilo(titolo = "Informazioni") {
            TestoSecondario("GymBro, versione $versione")
            TestoSecondario("Cifre del timer: \"Ink number collection\", designed by Freepik (freepik.com).")
            TestoSecondario("Font dei titoli: Rock Salt di Font Diner, licenza Apache 2.0.")
        }
    }

    if (regoleBuddy && vistaBuddy.pronta) {
        DialogoImpostazioniBuddy(
            iniziali = vistaBuddy.dati.impostazioni,
            onSalva = {
                buddy.salvaImpostazioni(it)
                regoleBuddy = false
            },
            onAnnulla = { regoleBuddy = false },
        )
    }
    DialogoBackup(backup)
}
