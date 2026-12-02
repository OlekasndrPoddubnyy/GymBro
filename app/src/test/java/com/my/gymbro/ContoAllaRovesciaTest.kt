package com.my.gymbro

import com.my.gymbro.ui.ContoAllaRovescia
import com.my.gymbro.ui.Segnale
import com.my.gymbro.ui.msAlProssimoSecondo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Il conto alla rovescia si sveglia una volta per secondo, non a intervalli fissi più fitti. */
@OptIn(ExperimentalCoroutinesApi::class)
class ContoAllaRovesciaTest {

    /** Un conto che tiene il numero di risvegli (ogni risveglio legge l'ora una volta). */
    private class Prova(scope: TestScope) {
        var letture = 0
        val segnali = mutableListOf<Segnale>()
        val conto = ContoAllaRovescia(
            kotlinx.coroutines.CoroutineScope(
                scope.backgroundScope.coroutineContext + UnconfinedTestDispatcher(scope.testScheduler)
            ),
            ora = { letture++; scope.testScheduler.currentTime },
            segnala = { segnali += it },
        )
    }

    private fun TestScope.passa(ms: Long) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun contoAllaRovescia_unRisveglioAlSecondo() = runTest {
        val p = Prova(this)
        val secondi = mutableListOf<Int>()
        var finito = false
        p.conto.avvia(60, onSecondo = { secondi += it }, onFine = { finito = true })

        passa(59_000)
        assertEquals((59 downTo 1).toList(), secondi)
        passa(1_000)
        assertTrue(finito)
        assertEquals((59 downTo 0).toList(), secondi)
        // Una lettura all'avvio e una per secondo (prima erano cinque al secondo).
        assertEquals(61, p.letture)
        assertEquals(listOf(Segnale.TICK, Segnale.TICK, Segnale.TICK, Segnale.FINE), p.segnali)
    }

    @Test
    fun cronometroInAvanti_unRisveglioAlSecondo() = runTest {
        val p = Prova(this)
        val secondi = mutableListOf<Int>()
        p.conto.avviaInAvanti { secondi += it }
        passa(30_000)
        assertEquals((1..30).toList(), secondi)
        assertEquals(31, p.letture)
        p.conto.ferma()
    }

    @Test
    fun attesaFinoAlSecondoSuccessivo() {
        assertEquals(1000, msAlProssimoSecondo(60_000))
        assertEquals(500, msAlProssimoSecondo(59_500))
        assertEquals(1, msAlProssimoSecondo(59_001))
        assertEquals(1, msAlProssimoSecondo(1))
        assertEquals(0, msAlProssimoSecondo(0))
    }
}
