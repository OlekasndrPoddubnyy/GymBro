package com.my.gymbro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import java.time.format.TextStyle
import java.util.Locale

// Report: costanza (settimane di fila) e calendario degli allenamenti.

@Composable
internal fun SezioneCostanza(stato: ReportState) {
    val cs = MaterialTheme.colorScheme
    SezioneCard("Costanza") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TesseraStat("Di fila", "${stato.settimaneConsecutive} sett.", Modifier.weight(1f), coloreValore = cs.primary)
            TesseraStat("Record", "${stato.migliorStreak} sett.", Modifier.weight(1f))
            TesseraStat("Questa sett.", stato.allenamentiSettimana.toString(), Modifier.weight(1f))
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Settimane di fila con almeno un allenamento: la settimana in corso non interrompe la serie.",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        Heatmap(stato.heatmap)
    }
}

@Composable
internal fun Heatmap(settimane: List<SettimanaAttivita>) {
    if (settimane.isEmpty()) return
    val cs = MaterialTheme.colorScheme
    val vuoto = cs.surfaceVariant
    val basso = cs.primaryContainer.copy(alpha = 0.45f)
    val alto = cs.primaryContainer
    val giorniLabel = listOf("L", "M", "M", "G", "V", "S", "D")
    // Oggi = ultimo giorno non futuro dell'ultima settimana
    val oggiIdx = settimane.last().giorni.indexOfLast { it != null }
    val gap = 3.dp
    val colonnaGiorni = 16.dp

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cella = ((maxWidth - colonnaGiorni - gap * settimane.size) / settimane.size).coerceAtMost(26.dp)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            // Nome del mese sopra la prima settimana di ciascuno
            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                Spacer(Modifier.width(colonnaGiorni))
                settimane.forEachIndexed { i, s ->
                    Box(Modifier.width(cella).height(18.dp)) {
                        if (i == 0 || s.inizio.month != settimane[i - 1].inizio.month) {
                            Text(
                                s.inizio.month.getDisplayName(TextStyle.SHORT, Locale.ITALIAN),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.wrapContentWidth(Alignment.Start, unbounded = true)
                            )
                        }
                    }
                }
            }
            giorniLabel.forEachIndexed { g, etichetta ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        etichetta,
                        Modifier.width(colonnaGiorni),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                    settimane.forEachIndexed { w, settimana ->
                        val conteggio = settimana.giorni[g]
                        val colore = when {
                            conteggio == null -> Color.Transparent
                            conteggio == 0 -> vuoto
                            conteggio == 1 -> basso
                            else -> alto
                        }
                        val forma = RoundedCornerShape(4.dp)
                        val oggi = w == settimane.lastIndex && g == oggiIdx
                        Box(
                            Modifier
                                .size(cella)
                                .clip(forma)
                                .background(colore)
                                .then(if (oggi) Modifier.border(2.dp, cs.onSurface, forma) else Modifier)
                        )
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Ultime ${settimane.size} settimane · bordo = oggi",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Meno", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(vuoto))
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(basso))
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(alto))
                    Text("Più", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}
