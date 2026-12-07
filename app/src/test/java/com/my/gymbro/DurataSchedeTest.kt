package com.my.gymbro.ui

import com.my.gymbro.data.GruppoMuscolare
import com.my.gymbro.data.SchedaTemplate
import com.my.gymbro.data.schedePredefinite
import org.junit.Assert.assertTrue
import org.junit.Test

/** Le schede predefinite devono stare entro 50 minuti di lavoro, come stimati dall'app. */
class DurataSchedeTest {

    private val esclusi = setOf("Tapis roulant")

    private fun SchedaTemplate.inEsecuzione(senzaFacoltativi: Boolean): List<EsercizioEsec> {
        var gruppo = 0
        var aperto: Int? = null
        return esercizi
            .filterNot { senzaFacoltativi && it.nomeEsercizio in esclusi }
            .mapIndexed { i, et ->
                val g = aperto ?: if (et.supersetConProssimo) ++gruppo else null
                aperto = if (et.supersetConProssimo) g else null
                EsercizioEsec(
                    esercizioId = i.toLong(),
                    nome = et.nomeEsercizio,
                    modalita = et.modalita,
                    gruppo = g,
                    gruppoMuscolare = if (et.nomeEsercizio.startsWith("Stretching")) GruppoMuscolare.STRETCHING else null,
                    serie = et.serie.mapIndexed { n, s ->
                        SerieEsec(n + 1, s.durataSec, s.ripetizioni, s.pesoKg, s.recuperoSec)
                    },
                )
            }
    }

    @Test
    fun schedePredefinite_entro50MinutiSenzaCamminata() {
        for (t in schedePredefinite()) {
            val stima = stimaTempi(t.inEsecuzione(senzaFacoltativi = true))
            val minuti = stima.totaleSec / 60.0
            println("${t.nome}: ${"%.1f".format(minuti)} min, ${stima.serie} serie")
            assertTrue("${t.nome} dura ${"%.1f".format(minuti)} min", minuti <= 50.0)
        }
    }
}
