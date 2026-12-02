package com.my.gymbro.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// Report: riepilogo del periodo e confronto con il periodo precedente.

internal fun descriviPeriodo(p: PeriodoReport): String = when (p) {
    PeriodoReport.TUTTO -> "da sempre"
    PeriodoReport.M1 -> "ultimi 30 giorni"
    PeriodoReport.M3 -> "ultimi 90 giorni"
    PeriodoReport.A1 -> "ultimo anno"
}

/** Come si chiama il periodo precedente di pari durata, es. "30 giorni prima". */
internal fun descriviPeriodoPrima(p: PeriodoReport): String = when (p) {
    PeriodoReport.TUTTO -> ""
    PeriodoReport.M1 -> "30 giorni prima"
    PeriodoReport.M3 -> "90 giorni prima"
    PeriodoReport.A1 -> "anno prima"
}

@Composable
internal fun RiepilogoReport(stato: ReportState) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = cs.surfaceContainer, border = bordoCard(), modifier = Modifier.magnesite(RoundedCornerShape(24.dp))) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Column {
                Sopratitolo("Volume totale · ${descriviPeriodo(stato.periodo)}")
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(compatto(stato.volumeTotale), style = MaterialTheme.typography.displayMedium, color = cs.primary)
                    Text(" kg", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 6.dp))
                }
                stato.confronto?.let {
                    ConfrontoVolume(stato.volumeTotale, it, descriviPeriodoPrima(stato.periodo))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TesseraStat("Allenamenti", stato.numeroSessioni.toString(), Modifier.weight(1f))
                TesseraStat("Giorni attivi", stato.giorniAllenati.toString(), Modifier.weight(1f))
                TesseraStat("Serie", stato.serieTotali.toString(), Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TesseraStat(
                    "Durata media",
                    if (stato.durataMediaMs > 0) durataBreve(stato.durataMediaMs) else "—",
                    Modifier.weight(1f)
                )
                val medio = if (stato.numeroSessioni > 0) stato.volumeTotale / stato.numeroSessioni else 0.0
                TesseraStat(
                    "Volume a seduta",
                    if (medio > 0) "${compatto(medio)} kg" else "—",
                    Modifier.weight(1f)
                )
            }
        }
    }
}

/** "▲ 12% rispetto ai 30 giorni prima" (in evidenza se si sale), o quanti allenamenti c'erano prima. */
@Composable
internal fun ConfrontoVolume(attuale: Double, prima: ConfrontoPeriodo, nomePrima: String) {
    val cs = MaterialTheme.colorScheme
    val articolo = if (nomePrima.startsWith("anno")) "all'" else "ai "
    val (testo, colore) = when {
        prima.volume <= 0.0 && attuale <= 0.0 -> return
        prima.volume <= 0.0 ->
            "Nessun volume " + (if (nomePrima.startsWith("anno")) "nell'" else "nei ") + nomePrima to cs.onSurfaceVariant
        else -> {
            val delta = ((attuale - prima.volume) / prima.volume * 100).roundToInt()
            val rif = "rispetto $articolo$nomePrima"
            when {
                delta > 0 -> "▲ $delta% $rif" to cs.primary
                delta < 0 -> "▼ ${-delta}% $rif" to cs.onSurfaceVariant
                else -> "Stesso volume $rif" to cs.onSurfaceVariant
            }
        }
    }
    Text(testo, style = MaterialTheme.typography.labelLarge, color = colore)
}
