package com.my.gymbro

import com.my.gymbro.data.AttivitaCardio
import com.my.gymbro.data.DatiBackup
import com.my.gymbro.data.ObiettivoPersonale
import com.my.gymbro.data.Profilo
import com.my.gymbro.data.PuntoGps
import com.my.gymbro.data.SessioneCardio
import com.my.gymbro.data.TracciaGps
import com.my.gymbro.data.calorieStimate
import com.my.gymbro.data.codificaBackup
import com.my.gymbro.data.comeMappa
import com.my.gymbro.data.decodificaBackup
import com.my.gymbro.data.distanzaM
import com.my.gymbro.data.formattaDistanza
import com.my.gymbro.data.formattaDurata
import com.my.gymbro.data.formattaPasso
import com.my.gymbro.data.minutiPerSettimana
import com.my.gymbro.data.minutiSettimana
import com.my.gymbro.data.profiloDa
import com.my.gymbro.data.totaliPerAttivita
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class CardioTest {

    private fun kcal(a: AttivitaCardio, min: Int, m: Int?, pend: Float? = null) =
        calorieStimate(a, min * 60, m, pend, 65f)!!

    @Test
    fun calorieConLeEquazioniAcsm() {
        // Corsa a 10 km/h per 30 min: MET ≈ 10,5
        assertEquals(342, kcal(AttivitaCardio.CORSA, 30, 5000), 2)
        // Camminata a 5 km/h per un'ora: MET ≈ 3,4
        assertEquals(220, kcal(AttivitaCardio.CAMMINATA, 60, 5000), 2)
        // Tapis roulant a 6 km/h e 10%: si cammina, ma in salita costa quanto correre
        assertEquals(293, kcal(AttivitaCardio.TAPIS_ROULANT, 30, 3000, 10f), 2)
        // Sopra gli 8 km/h il tapis roulant è corsa
        assertEquals(kcal(AttivitaCardio.CORSA, 30, 5000), kcal(AttivitaCardio.TAPIS_ROULANT, 30, 5000))
        // Senza distanza: MET medio dell'attività
        assertEquals(163, kcal(AttivitaCardio.ELLITTICA, 30, null), 1)
        assertNull(calorieStimate(AttivitaCardio.CORSA, 1800, 5000, null, null))
    }

    private fun assertEquals(atteso: Int, reale: Int, tolleranza: Int) =
        assertTrue("atteso ~$atteso, ottenuto $reale", kotlin.math.abs(atteso - reale) <= tolleranza)

    @Test
    fun passoEVelocita() {
        val s = SessioneCardio(attivita = AttivitaCardio.CORSA, inizio = 0, durataSec = 1650, distanzaM = 5000)
        assertEquals(330, s.passoSecKm)
        assertEquals("5:30", formattaPasso(s.passoSecKm!!))
        assertEquals(10.9, s.velocitaKmh!!, 0.05)
        assertEquals("27:30", formattaDurata(1650))
        assertEquals("1:05:12", formattaDurata(3912))
        assertEquals("5,24 km", formattaDistanza(5240))
        assertEquals("850 m", formattaDistanza(850))
    }

    @Test
    fun distanzaTraDuePunti() {
        // Un millesimo di grado di latitudine ≈ 111 m
        assertEquals(111.2, distanzaM(45.0, 9.0, 45.001, 9.0), 0.5)
    }

    @Test
    fun tracciaScartaPuntiImprecisiESalti() {
        val t = TracciaGps(AttivitaCardio.CORSA)
        val passo = 0.0001 // ≈ 11 m di latitudine
        assertTrue(t.aggiungi(0, 45.0, 9.0, 5f))
        assertFalse("impreciso", t.aggiungi(4000, 45.0 + passo, 9.0, 40f))
        assertTrue(t.aggiungi(4000, 45.0 + passo, 9.0, 5f))
        // 1 km in 4 secondi: salto del GPS
        assertFalse("salto", t.aggiungi(8000, 45.0 + passo + 0.009, 9.0, 5f))
        // Tremolio da fermo: 1 m non conta
        assertFalse("tremolio", t.aggiungi(10000, 45.0 + passo + 0.00001, 9.0, 5f))
        assertTrue(t.aggiungi(12000, 45.0 + 2 * passo, 9.0, 5f))
        assertEquals(22.2, t.distanzaM, 0.5)
        // In pausa ci si sposta: alla ripresa la distanza non salta
        t.pausa()
        assertTrue(t.aggiungi(60000, 45.01, 9.0, 5f))
        assertEquals(22.2, t.distanzaM, 0.5)
        assertEquals(4, t.punti.size)
    }

    @Test
    fun minutiDellaSettimana() {
        val zona = ZoneOffset.UTC
        fun il(g: LocalDate, min: Int) = SessioneCardio(
            attivita = AttivitaCardio.CYCLETTE,
            inizio = g.atTime(18, 0).toInstant(zona).toEpochMilli(),
            durataSec = min * 60,
        )
        val mercoledi = LocalDate.of(2026, 12, 9)
        val sessioni = listOf(
            il(LocalDate.of(2026, 12, 7), 30),  // lunedì: conta
            il(mercoledi, 25),
            il(LocalDate.of(2026, 12, 6), 40),  // domenica prima: settimana scorsa
        )
        assertEquals(55, minutiSettimana(sessioni, mercoledi, zona))
        val ultime = minutiPerSettimana(sessioni, mercoledi, 3, zona)
        assertEquals(listOf(0, 40, 55), ultime.map { it.second })
        assertEquals(LocalDate.of(2026, 12, 7), ultime.last().first)
        assertEquals(95 * 60, totaliPerAttivita(sessioni).single().durataSec)
    }

    @Test
    fun obiettivoSettimanaleNelProfilo() {
        assertEquals(150, Profilo().obiettivoCardio)
        assertEquals(200, Profilo(obiettivo = ObiettivoPersonale.DIMAGRIRE).obiettivoCardio)
        val scelto = Profilo(obiettivo = ObiettivoPersonale.DIMAGRIRE, minutiCardio = 90)
        assertEquals(90, scelto.obiettivoCardio)
        assertEquals(scelto, profiloDa(scelto.comeMappa()))
    }

    @Test
    fun backupConCardio() {
        val sessione = SessioneCardio(
            id = 7, attivita = AttivitaCardio.CORSA, inizio = 1_000, durataSec = 1800, distanzaM = 5000,
            dislivelloM = 30, calorie = 340, note = "parco", gps = true,
        )
        val tapis = SessioneCardio(id = 8, attivita = AttivitaCardio.TAPIS_ROULANT, inizio = 2_000, durataSec = 1200, pendenzaPct = 7.5f, fcMedia = 140)
        val punti = listOf(
            PuntoGps(id = 0, sessioneId = 7, tempo = 1_000, lat = 45.0, lon = 9.0, altitudine = 120.5),
            PuntoGps(id = 0, sessioneId = 7, tempo = 3_000, lat = 45.0001, lon = 9.0),
        )
        val d = DatiBackup(
            creatoIl = 1, esercizi = emptyList(), schede = emptyList(), eserciziScheda = emptyList(),
            seriePianificate = emptyList(), sessioni = emptyList(), serieEseguite = emptyList(),
            buddy = emptyMap(), predefinitiEliminati = emptySet(),
            sessioniCardio = listOf(sessione, tapis), puntiGps = punti,
        )
        val letto = decodificaBackup(codificaBackup(d))
        assertEquals(listOf(sessione, tapis), letto.sessioniCardio)
        assertEquals(punti, letto.puntiGps)
    }
}
