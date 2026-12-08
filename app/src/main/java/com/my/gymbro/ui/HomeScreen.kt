package com.my.gymbro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.my.gymbro.GymBroApplication
import com.my.gymbro.data.Profilo
import com.my.gymbro.data.giornoDi
import com.my.gymbro.data.inizioSettimana
import com.my.gymbro.data.minutiSettimana
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.max

/** Le macro sezioni dell'app, scelte dalla Home. */
enum class MacroSezione(val label: String, val descrizione: String, val icona: ImageVector, val disponibile: Boolean) {
    PALESTRA("Palestra", "Schede, esercizi, timer e Gym Buddy", Icons.Filled.FitnessCenter, true),
    CARDIO("Cardio", "Corsa con GPS, bici, tapis roulant e macchine", Icons.AutoMirrored.Filled.DirectionsRun, true),
    NUOTO("Nuoto", "In arrivo", Icons.Filled.Pool, false),
}

data class VistaHome(
    val profilo: Profilo = Profilo(),
    val allenamentiSettimana: Int = 0,
    val minutiCardio: Int = 0,
)

class HomeViewModel(app: GymBroApplication) : ViewModel() {
    val vista: StateFlow<VistaHome> = combine(
        app.repository.sessioni,
        app.repository.sessioniCardio,
        app.memoriaBuddy.dati,
    ) { palestra, cardio, dati ->
        val oggi = LocalDate.now()
        val lunedi = inizioSettimana(oggi)
        VistaHome(
            profilo = dati.profilo,
            allenamentiSettimana = palestra.count { it.dataFine != null && inizioSettimana(giornoDi(it.dataInizio)) == lunedi },
            minutiCardio = minutiSettimana(cardio, oggi),
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), VistaHome())

    companion object {
        val Factory = viewModelFactory {
            initializer {
                HomeViewModel(this[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY] as GymBroApplication)
            }
        }
    }
}

@Composable
fun HomeScreen(
    onApri: (MacroSezione) -> Unit,
    onProfilo: () -> Unit,
    onImpostazioni: () -> Unit,
    /** Allenamento o corsa in corso, mostrati in cima: (etichetta, testo, azione). */
    inCorso: @Composable () -> Unit,
) {
    val vm: HomeViewModel = viewModel(factory = HomeViewModel.Factory)
    val v by vm.vista.collectAsStateWithLifecycle()
    val ora = LocalTime.now().hour
    val saluto = when (ora) {
        in 5..12 -> "Buongiorno"
        in 13..17 -> "Buon pomeriggio"
        else -> "Buonasera"
    }

    // Fuori da uno Scaffold il colore del testo va dato a mano (altrimenti è nero anche nel tema scuro).
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
    Column(Modifier.fillMaxSize().sfondoApp()) {
        IntestazioneMacro(
            sopratitolo = saluto + (v.profilo.nome?.let { ", $it" } ?: ""),
            titolo = "GymBro",
            onHome = null,
            onProfilo = onProfilo,
            onImpostazioni = onImpostazioni,
        )
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            inCorso()
            CardMacro(MacroSezione.PALESTRA, { onApri(MacroSezione.PALESTRA) }) {
                TestoSecondario(
                    when (v.allenamentiSettimana) {
                        0 -> "Nessun allenamento questa settimana"
                        1 -> "1 allenamento questa settimana"
                        else -> "${v.allenamentiSettimana} allenamenti questa settimana"
                    } + " · obiettivo ${v.profilo.allenamentiSettimana}"
                )
                LinearProgressIndicator(
                    progress = { (v.allenamentiSettimana.toFloat() / max(v.profilo.allenamentiSettimana, 1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                )
            }
            CardMacro(MacroSezione.CARDIO, { onApri(MacroSezione.CARDIO) }) {
                val obiettivo = v.profilo.obiettivoCardio
                TestoSecondario("${v.minutiCardio} di $obiettivo minuti questa settimana")
                LinearProgressIndicator(
                    progress = { (v.minutiCardio.toFloat() / max(obiettivo, 1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(6.dp),
                    strokeCap = StrokeCap.Round,
                    drawStopIndicator = {},
                )
            }
            CardMacro(MacroSezione.NUOTO, onClick = null)
        }
        Box(Modifier.navigationBarsPadding())
    }
    }
}

@Composable
private fun CardMacro(m: MacroSezione, onClick: (() -> Unit)?, extra: @Composable () -> Unit = {}) {
    val cs = MaterialTheme.colorScheme
    val forma = RoundedCornerShape(24.dp)
    val contenuto: @Composable () -> Unit = {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Surface(shape = CircleShape, color = cs.primaryContainer, modifier = Modifier.size(52.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(m.icona, null, tint = cs.onPrimaryContainer, modifier = Modifier.size(28.dp))
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(m.label, style = MaterialTheme.typography.titleLarge)
                    Text(m.descrizione, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                }
            }
            extra()
        }
    }
    val modifier = Modifier.fillMaxWidth().magnesite(forma).alpha(if (m.disponibile) 1f else 0.55f)
    if (onClick != null) {
        Surface(onClick = onClick, shape = forma, color = cs.surfaceContainer, border = bordoCard(), modifier = modifier) { contenuto() }
    } else {
        Surface(shape = forma, color = cs.surfaceContainer, border = bordoCard(), modifier = modifier) { contenuto() }
    }
}
