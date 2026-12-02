package com.my.gymbro

import com.my.gymbro.ui.ComandoNotifica
import com.my.gymbro.ui.CronometroNotifica
import com.my.gymbro.ui.FaseTimer
import com.my.gymbro.ui.StatoTimer
import com.my.gymbro.ui.notificaTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificaTimerTest {

    private val fine = CronometroNotifica(1_000_000L, indietro = true)

    @Test
    fun inConfigurazione_nessunaNotifica() {
        assertNull(notificaTimer(StatoTimer()))
    }

    @Test
    fun recupero_tempoContatoDaAndroid_eUgualeAOgniSecondo() {
        val s = StatoTimer(fase = FaseTimer.RECUPERO, serieCorrente = 1, secondiRimanenti = 20, cronometro = fine)
        val n = notificaTimer(s)!!
        assertEquals("Riposo · serie 2/4", n.testo)
        assertEquals(fine, n.cronometro)
        assertEquals(listOf(ComandoNotifica.TIMER_SALTA, ComandoNotifica.TIMER_STOP), n.pulsanti.map { it.comando })
        assertEquals(n, notificaTimer(s.copy(secondiRimanenti = 19)))
    }

    @Test
    fun attesa_avantiSenzaCronometro() {
        val n = notificaTimer(StatoTimer(fase = FaseTimer.ATTESA, cronometro = fine))!!
        assertNull(n.cronometro)
        assertEquals(ComandoNotifica.TIMER_AVANTI, n.pulsanti.first().comando)
    }

    @Test
    fun lavoroLibero_ultimaSerieSiChiudeConFine() {
        val s = StatoTimer(serieTotali = 2, durataSec = 0, fase = FaseTimer.SERIE, serieCorrente = 1)
        assertEquals("Fine", notificaTimer(s)!!.pulsanti.first().etichetta)
    }
}
