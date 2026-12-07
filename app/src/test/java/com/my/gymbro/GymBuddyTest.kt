package com.my.gymbro

import com.my.gymbro.data.Obiettivo
import com.my.gymbro.data.Precedente
import com.my.gymbro.data.ProgressoBuddy
import com.my.gymbro.data.Proposta
import com.my.gymbro.data.RegoleBuddy
import com.my.gymbro.data.Scopo
import com.my.gymbro.data.SerieFatta
import com.my.gymbro.data.StatoBuddy
import com.my.gymbro.data.accetta
import com.my.gymbro.data.caricoInverso
import com.my.gymbro.data.codificaProgresso
import com.my.gymbro.data.decodificaProgresso
import com.my.gymbro.data.dopoAllenamento
import com.my.gymbro.data.dopoSessione
import com.my.gymbro.data.perScopo
import com.my.gymbro.data.rifiuta
import com.my.gymbro.data.rispondi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GymBuddyTest {

    private val regole = RegoleBuddy()
    private val forza = RegoleBuddy(Scopo.FORZA)
    private val resistenza = RegoleBuddy(Scopo.RESISTENZA)

    private fun StatoBuddy.fai(vararg rip: Int, r: RegoleBuddy = regole, kg: Float? = obiettivo.caricoKg) =
        dopoSessione(r, 3, rip.map { SerieFatta(it, kg) })

    @Test
    fun tabellaDelDocumento() {
        var s = StatoBuddy(Obiettivo(8, 10f)).fai(8, 8, 8)
        assertNull(s.proposta)
        s = s.fai(8, 8, 8)
        assertEquals(Proposta.PiuRipetizioni(Obiettivo(10, 10f)), s.proposta)

        s = s.accetta().fai(10, 10, 9)
        assertEquals(0, s.completeDiFila)
        assertNull(s.proposta)
        s = s.fai(10, 10, 10)
        assertNull(s.proposta)
        s = s.fai(10, 10, 10)
        assertEquals(Proposta.PiuRipetizioni(Obiettivo(12, 10f)), s.proposta)

        s = s.accetta().fai(12, 12, 12)
        assertNull(s.proposta)
        s = s.fai(12, 12, 12)
        assertEquals(Proposta.PiuPeso(Obiettivo(8, 12.5f)), s.proposta)
        assertEquals(Obiettivo(8, 12.5f), s.accetta().obiettivo)
    }

    @Test
    fun senzaConferma_obiettivoInvariato() {
        val proposta = StatoBuddy(Obiettivo(8, 10f)).fai(8, 8, 8).fai(8, 8, 8)
        assertEquals(Obiettivo(8, 10f), proposta.obiettivo)
        assertEquals(StatoBuddy(Obiettivo(8, 10f)), proposta.rifiuta())
    }

    @Test
    fun serieSaltata_sessioneIncompleta() {
        val s = StatoBuddy(Obiettivo(10, 10f), completeDiFila = 1).fai(10, 10)
        assertEquals(0, s.completeDiFila)
        assertEquals(1, s.incompleteDiFila)
    }

    @Test
    fun esercizioNonSvolto_nonCambiaNulla() {
        val s = StatoBuddy(Obiettivo(10, 10f), completeDiFila = 1)
        assertEquals(s, s.fai())
    }

    @Test
    fun treIncomplete_propongonoScarico() {
        val s = StatoBuddy(Obiettivo(10, 50f)).fai(10, 10, 9).fai(10, 9, 9).fai(9, 9, 9)
        assertEquals(Proposta.Scarico(Obiettivo(8, 45f)), s.proposta)
    }

    @Test
    fun oltreObiettivo_doppiaConfermaTranneNellaForza() {
        val inizio = StatoBuddy(Obiettivo(10, 10f))
        assertEquals(1, inizio.fai(11, 11, 11).completeDiFila)
        assertEquals(2, inizio.fai(12, 12, 12).completeDiFila)
        assertEquals(1, inizio.fai(12, 12, 12, r = forza).completeDiFila)
    }

    @Test
    fun calibrazione_correggeIlCaricoSenzaFallire() {
        val s = StatoBuddy(Obiettivo(8, 20f), calibrazione = true).fai(6, 8, 8, kg = 16f)
        assertEquals(0, s.incompleteDiFila)
        assertEquals(Proposta.CorreggiCarico(Obiettivo(8, 16f)), s.proposta)
    }

    @Test
    fun senzaCarico_progredisceARipetizioni_ePoiPrendeIlPesoUsato() {
        val s = StatoBuddy(Obiettivo(8, null), calibrazione = true).fai(8, 8, 8)
        assertEquals(1, s.completeDiFila)
        assertEquals(Proposta.PiuRipetizioni(Obiettivo(10, null)), s.fai(8, 8, 8).proposta)
        assertEquals(Proposta.CorreggiCarico(Obiettivo(8, 5f)), s.fai(8, 8, 8, kg = 5f).proposta)
    }

    @Test
    fun ultimoPasso_arrivaAlMassimo() {
        val r = resistenza
        val a19 = StatoBuddy(Obiettivo(17, 20f)).fai(17, 17, 17, r = r).accetta()
        assertEquals(19, a19.obiettivo.ripetizioni)
        assertEquals(20, a19.fai(19, 19, 19, r = r).accetta().obiettivo.ripetizioni)
    }

    @Test
    fun menoPesoDellObiettivo_sessioneIncompleta() {
        val s = StatoBuddy(Obiettivo(10, 20f)).fai(10, 10, 10, kg = 17.5f)
        assertEquals(0, s.completeDiFila)
        assertEquals(1, s.incompleteDiFila)
    }

    @Test
    fun scaricoAccettato_azzeraLoStallo() {
        var p = ProgressoBuddy(attivo = true, stato = StatoBuddy(Obiettivo(10, 50f)))
        repeat(3) { p = p.dopoAllenamento(3, List(3) { SerieFatta(7, 50f) }) }
        assertEquals(3, p.sessioniSenzaAumento)
        assertEquals(0, p.rispondi(accettata = true).sessioniSenzaAumento)
    }

    @Test
    fun salvataggio_rileggeTuttoUguale() {
        val p = ProgressoBuddy(
            attivo = true,
            regole = regole.copy(scopo = Scopo.RESISTENZA, incrementoKg = null),
            stato = StatoBuddy(Obiettivo(10, 12.5f), 1, 2, true, Proposta.Scarico(Obiettivo(8, 10f))),
            sessioniSenzaAumento = 3,
            inSchedaDal = 123L,
            rimandatoFino = 456L,
            ignorato = true,
            precedente = Precedente(7, listOf("riga 1\nriga 2 = 100% è", null), listOf(40f, null)),
            ultimaProposta = "scarico",
            ultimaAccettata = false,
        )
        assertEquals(p, decodificaProgresso(codificaProgresso(p)))
    }

    @Test
    fun pesiPiccoli_aumentoDimezzato() {
        val manubri = regole.copy(incrementoKg = 2f)
        assertEquals(Proposta.PiuPeso(Obiettivo(8, 5f)), StatoBuddy(Obiettivo(12, 4f), completeDiFila = 1).fai(12, 12, 12, r = manubri).proposta)
        assertEquals(Proposta.PiuPeso(Obiettivo(8, 22f)), StatoBuddy(Obiettivo(12, 20f), completeDiFila = 1).fai(12, 12, 12, r = manubri).proposta)
        val cavi = regole.copy(incrementoKg = 5f)
        assertEquals(Proposta.PiuPeso(Obiettivo(8, 12.5f)), StatoBuddy(Obiettivo(12, 10f), completeDiFila = 1).fai(12, 12, 12, r = cavi).proposta)
        assertEquals(Proposta.PiuPeso(Obiettivo(8, 25f)), StatoBuddy(Obiettivo(12, 20f), completeDiFila = 1).fai(12, 12, 12, r = cavi).proposta)
    }

    @Test
    fun pesiPiccoli_scaricoDiMezzoIncremento() {
        val cavi = regole.copy(incrementoKg = 5f)
        val s = StatoBuddy(Obiettivo(10, 10f)).fai(9, 9, 9, r = cavi).fai(9, 9, 9, r = cavi).fai(9, 9, 9, r = cavi)
        assertEquals(Proposta.Scarico(Obiettivo(8, 7.5f)), s.proposta)
    }

    private val assistita = forza.copy(incrementoKg = 5f, caricoInverso = true)

    @Test
    fun macchinaAssistita_progredisceTogliendoAiuto() {
        assertEquals(true, caricoInverso("Trazioni assistite alla macchina"))
        assertEquals(false, caricoInverso("Lat machine"))
        val s = StatoBuddy(Obiettivo(6, 30f)).fai(6, 6, 6, r = assistita)
        assertEquals(Proposta.MenoAiuto(Obiettivo(4, 25f)), s.proposta)
        // Ultimo aiuto tolto: si passa alla versione libera.
        assertEquals(Proposta.VariantePiuDifficile, StatoBuddy(Obiettivo(6, 5f)).fai(6, 6, 6, r = assistita).proposta)
    }

    @Test
    fun macchinaAssistita_piuAiutoDellObiettivo_incompleta() {
        val inizio = StatoBuddy(Obiettivo(10, 30f))
        val r = assistita.copy(scopo = Scopo.IPERTROFIA)
        assertEquals(1, inizio.fai(10, 10, 10, r = r, kg = 35f).incompleteDiFila)
        assertEquals(1, inizio.fai(10, 10, 10, r = r, kg = 25f).completeDiFila)
        val scarico = inizio.fai(9, 9, 9, r = r).fai(9, 9, 9, r = r).fai(9, 9, 9, r = r)
        assertEquals(Proposta.Scarico(Obiettivo(8, 35f)), scarico.proposta)
    }

    @Test
    fun menoAiuto_salvatoERiletto() {
        val p = ProgressoBuddy(attivo = true, stato = StatoBuddy(Obiettivo(10, 30f), proposta = Proposta.MenoAiuto(Obiettivo(8, 25f))))
        assertEquals(p, decodificaProgresso(codificaProgresso(p)))
    }

    @Test
    fun corpoLiberoAFineRange_proponeVariante() {
        val r = regole.copy(incrementoKg = null)
        val s = StatoBuddy(Obiettivo(15, null)).fai(15, 15, 15, r = r).fai(15, 15, 15, r = r)
        assertEquals(Proposta.VariantePiuDifficile, s.proposta)
    }

    @Test
    fun forza_unaRipetizioneAllaVolta_poiPesoPieno() {
        var s = StatoBuddy(Obiettivo(4, 100f)).fai(4, 4, 4, r = forza)
        assertEquals(Proposta.PiuRipetizioni(Obiettivo(5, 100f)), s.proposta)
        s = s.accetta().fai(5, 5, 5, r = forza).accetta().fai(6, 6, 6, r = forza)
        assertEquals(Proposta.PiuPeso(Obiettivo(4, 102.5f)), s.proposta)
    }

    @Test
    fun forza_scaricoDopoDueIncomplete() {
        val s = StatoBuddy(Obiettivo(5, 100f)).fai(5, 5, 4, r = forza).fai(5, 4, 4, r = forza)
        assertEquals(Proposta.Scarico(Obiettivo(4, 90f)), s.proposta)
    }

    @Test
    fun resistenza_contaLaMedia_maNonUnaSerieCrollata() {
        val inizio = StatoBuddy(Obiettivo(19, 20f))
        assertEquals(Proposta.PiuRipetizioni(Obiettivo(20, 20f)), inizio.fai(20, 20, 17, r = resistenza).proposta)
        assertEquals(1, inizio.fai(22, 22, 14, r = resistenza).incompleteDiFila)
        // Nell'ipertrofia invece conta la serie peggiore.
        assertEquals(1, StatoBuddy(Obiettivo(12, 20f)).fai(13, 13, 11).incompleteDiFila)
    }

    @Test
    fun resistenza_mezzoIncremento() {
        val s = StatoBuddy(Obiettivo(20, 40f)).fai(20, 20, 20, r = resistenza.copy(incrementoKg = 5f))
        assertEquals(Proposta.PiuPeso(Obiettivo(15, 42.5f)), s.proposta)
    }

    @Test
    fun cambioObiettivo_converteIlCarico() {
        val r = regole.copy(incrementoKg = 2.5f)
        assertEquals(Obiettivo(4, 50f), Obiettivo(12, 40f).perScopo(r, Scopo.FORZA))
        assertEquals(Obiettivo(15, 37.5f), Obiettivo(12, 40f).perScopo(r, Scopo.RESISTENZA))
        assertEquals(Obiettivo(4, 30f), Obiettivo(12, 30f).perScopo(r.copy(caricoInverso = true), Scopo.FORZA))
        assertEquals(Obiettivo(15, null), Obiettivo(10, null).perScopo(r.copy(incrementoKg = null), Scopo.RESISTENZA))
    }

    @Test
    fun datiVecchi_obiettivoDedottoDalRange() {
        fun scopoDa(min: Int) = decodificaProgresso("attivo=true\nmin=$min\nrip=$min\nkg=50\n").regole.scopo
        assertEquals(Scopo.FORZA, scopoDa(5))
        assertEquals(Scopo.IPERTROFIA, scopoDa(10))
        assertEquals(Scopo.RESISTENZA, scopoDa(15))
    }
}
