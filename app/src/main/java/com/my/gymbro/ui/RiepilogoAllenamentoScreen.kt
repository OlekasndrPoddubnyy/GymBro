package com.my.gymbro.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.sp
import com.my.gymbro.ui.theme.StileTitoloSchermata
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.my.gymbro.data.Esercizio
import com.my.gymbro.data.SerieEseguita
import java.util.concurrent.TimeUnit

// Riepilogo a fine allenamento: durata, volume, serie per esercizio e confronto con le volte precedenti.

@Composable
internal fun Riepilogo(stato: StatoEsecuzione, onChiudi: () -> Unit) {
    val perEsercizio = remember(stato.log) { stato.log.groupBy { it.esercizioId } }
    val volume = remember(stato.log, stato.nomiEseguiti) { volumeSerie(stato, stato.log) }
    val confronto = confrontoConStorico(stato.log)
    val record = confronto.values.count { it.record }
    val muscoli = remember(stato.log, stato.esercizi) { muscoliAllenamento(stato) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(Modifier.padding(top = 24.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Sopratitolo("Allenamento completato")
                    Text("grande\nlavoro!", style = StileTitoloSchermata.copy(fontSize = 38.sp, lineHeight = 58.sp), color = MaterialTheme.colorScheme.primary)
                    Text(stato.nomeScheda, style = MaterialTheme.typography.titleMedium)
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TesseraStat("Durata", formattaDurataBreve(stato.durataTotaleMs), Modifier.weight(1f))
                        TesseraStat("Esercizi", "${perEsercizio.size}", Modifier.weight(1f))
                        TesseraStat("Serie", "${stato.log.size}", Modifier.weight(1f))
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TesseraStat("Volume", if (volume > 0) "${formattaKgRuota(volume.toFloat())} kg" else "—", Modifier.weight(1.3f))
                        TesseraStat(
                            "Record",
                            if (record > 0) "$record" else "—",
                            Modifier.weight(1f),
                            coloreValore = if (record > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
            item { ProposteFineAllenamento(stato) }

            muscoli?.let { m ->
                item {
                    Card(
                        Modifier.fillMaxWidth().magnesite(RoundedCornerShape(18.dp)),
                        shape = RoundedCornerShape(18.dp),
                        colors = coloriCard(),
                        border = bordoCard(),
                        elevation = elevazioneCard()
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            TitoloSezione("Muscoli lavorati")
                            MappaMuscoli(m, Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            if (perEsercizio.isEmpty()) {
                item { Text("Nessuna serie registrata.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                item { TitoloSezione("Dettaglio", Modifier.padding(top = 8.dp)) }
            }

            items(perEsercizio.entries.toList()) { (id, serie) ->
                val conf = confronto[id]
                Card(
                    Modifier.fillMaxWidth().animateItem().magnesite(RoundedCornerShape(18.dp)),
                    shape = RoundedCornerShape(18.dp),
                    colors = coloriCard(),
                    border = bordoCard(),
                    elevation = elevazioneCard()
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                stato.nomiEseguiti[id] ?: "Esercizio",
                                Modifier.weight(1f, fill = false),
                                style = MaterialTheme.typography.titleMedium
                            )
                            when {
                                conf?.record == true -> EtichettaRiepilogo("RECORD", evidenziata = true)
                                conf?.primaVolta == true -> EtichettaRiepilogo("PRIMA VOLTA", evidenziata = false)
                            }
                        }
                        serie.sortedBy { it.numero }.forEach { se ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${se.numero}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.width(22.dp)
                                )
                                Text(descriviSerieEseguita(se), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        // Volume dell'esercizio e confronto con l'ultima volta
                        val volEs = volumeSerie(stato, serie)
                        if (volEs > 0) {
                            val delta = conf?.deltaVolume
                            val confrontoTesto = when {
                                delta == null -> ""
                                delta > 0 -> " · ▲ ${formattaKgRuota(delta.toFloat())} kg rispetto all'ultima volta"
                                delta < 0 -> " · ▼ ${formattaKgRuota(-delta.toFloat())} kg rispetto all'ultima volta"
                                else -> " · come l'ultima volta"
                            }
                            Text(
                                "Volume ${formattaKgRuota(volEs.toFloat())} kg$confrontoTesto",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (delta != null && delta > 0) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }
            }
        }

        BottonePrincipale(
            testo = "Fine",
            onClick = onChiudi,
            icona = Icons.Filled.Check,
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp)
        )
    }
}

@Composable
private fun EtichettaRiepilogo(testo: String, evidenziata: Boolean) {
    val cs = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = if (evidenziata) cs.primaryContainer else cs.surfaceContainerHigh,
        contentColor = if (evidenziata) cs.onPrimaryContainer else cs.onSurfaceVariant
    ) {
        Text(testo, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

private fun descriviSerieEseguita(se: SerieEseguita): String = when {
    se.durataSec != null -> "${se.durataSec}s"
    else -> {
        val rip = se.ripetizioni?.toString() ?: "—"
        val peso = se.pesoKg?.let { " × ${formattaKgRuota(it)} kg" } ?: ""
        "$rip rip$peso"
    }
}

private fun formattaDurataBreve(ms: Long): String {
    val min = TimeUnit.MILLISECONDS.toMinutes(ms)
    return if (min >= 60) "%dh%02d".format(min / 60, min % 60) else "$min′"
}
