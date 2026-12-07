package com.my.gymbro

import com.my.gymbro.data.descrizioneSenzaMacchina
import com.my.gymbro.data.SEZIONI_GUIDA
import com.my.gymbro.data.eserciziPredefiniti
import com.my.gymbro.data.guideEsecuzione
import com.my.gymbro.data.macchinaTechnogym
import com.my.gymbro.data.schedePredefinite
import com.my.gymbro.data.slugEsercizio
import com.my.gymbro.ui.fileAsset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SeedDataTest {

    private val seed = eserciziPredefiniti()

    @Test
    fun nomiUnici() {
        // Il seeding deduplica per nome: due voci con lo stesso nome finirebbero entrambe nel DB.
        val doppi = seed.groupBy { it.nome.lowercase() }.filterValues { it.size > 1 }.keys
        assertTrue("Nomi duplicati: $doppi", doppi.isEmpty())
    }

    @Test
    fun slugUnici() {
        val doppi = seed.groupBy { slugEsercizio(it.nome) }.filterValues { it.size > 1 }.keys
        assertTrue("Slug duplicati: $doppi", doppi.isEmpty())
    }

    @Test
    fun immaginiRiusateEsistono() {
        val cartella = listOf("src/main/assets/esercizi", "app/src/main/assets/esercizi")
            .map(::File).firstOrNull { it.isDirectory } ?: return
        val mancanti = seed.mapNotNull { it.immaginePath }
            .filterNot { File(cartella, fileAsset("$it/0.jpg")).isFile }
        assertTrue("Cartelle immagini inesistenti: $mancanti", mancanti.isEmpty())
    }

    @Test
    fun immaginiPredefinite_dueFasiWebp() {
        val cartella = listOf("src/main/assets/esercizi", "app/src/main/assets/esercizi")
            .map(::File).firstOrNull { it.isDirectory } ?: return
        val incomplete = cartella.listFiles()!!.filter { it.isDirectory }
            .filterNot { File(it, "0.webp").isFile && File(it, "1.webp").isFile }
            .map { it.name }
        assertTrue("Cartelle senza 0.webp/1.webp: $incomplete", incomplete.isEmpty())
        assertEquals("esercizi/x/1.webp", fileAsset("esercizi/x/1.jpg"))
        assertEquals("esercizi/x/1.webp", fileAsset("esercizi/x/1.webp"))
    }

    @Test
    fun schedePredefinite_esistonoInCatalogoESenzaDoppioni() {
        // Le schede cercano gli esercizi per chiave di catalogo (il nome originale).
        val nomi = seed.map { it.chiaveSeed!! }.toSet()
        for (scheda in schedePredefinite()) {
            val usati = scheda.esercizi.map { it.nomeEsercizio }
            assertEquals("${scheda.nome}: non in catalogo", emptyList<String>(), usati.filterNot { it in nomi })
            assertEquals("${scheda.nome}: esercizi ripetuti", usati.distinct(), usati)
        }
    }

    @Test
    fun descrizioniPresenti() {
        val senza = seed.filter { descrizioneSenzaMacchina(it.descrizione).isNullOrBlank() }.map { it.nome }
        assertTrue("Esercizi senza descrizione: $senza", senza.isEmpty())
    }

    @Test
    fun chiaviUniche() {
        val chiavi = seed.map { it.chiaveSeed!! }
        assertEquals("Chiavi duplicate", chiavi.distinct(), chiavi)
        // Una chiave non può essere il nome di un altro esercizio: si confonderebbero.
        val nomi = seed.associate { it.nome to it.chiaveSeed }
        seed.filter { it.chiaveSeed != it.nome }
            .forEach { assertTrue("${it.chiaveSeed} è anche un nome", it.chiaveSeed !in nomi) }
    }

    @Test
    fun guidaCompletaPerOgniEsercizio() {
        val nomi = seed.map { it.nome }.toSet()
        assertEquals("Esercizi senza guida", emptySet<String>(), nomi - guideEsecuzione.keys)
        assertEquals("Guide di esercizi non in catalogo", emptySet<String>(), guideEsecuzione.keys - nomi)
        for ((nome, g) in guideEsecuzione) {
            assertTrue("$nome: partenza", g.partenza.isNotBlank())
            assertTrue("$nome: almeno 3 passi", g.passi.size >= 3 && g.passi.all { it.isNotBlank() })
            assertTrue("$nome: respirazione", g.respirazione.isNotBlank())
            assertTrue("$nome: almeno 2 errori", g.errori.size >= 2 && g.errori.all { it.isNotBlank() })
            assertTrue("$nome: sicurezza", g.sicurezza.isNotBlank())
        }
    }

    @Test
    fun descrizioniConTutteLeSezioni() {
        for (e in seed) {
            val d = descrizioneSenzaMacchina(e.descrizione)!!
            var da = 0
            for (sezione in SEZIONI_GUIDA) {
                val i = d.indexOf("\n\n$sezione\n", da)
                assertTrue("${e.nome}: sezione $sezione mancante o fuori ordine", i >= 0)
                da = i + 1
            }
            // La prima riga resta una sintesi breve: è quella mostrata negli elenchi.
            assertTrue("${e.nome}: sintesi su più righe", '\n' !in d.substringBefore("\n\n"))
        }
    }

    @Test
    fun rigaTechnogym() {
        assertEquals("Chest Press", macchinaTechnogym("Technogym: Chest Press\nSpingi."))
        assertEquals("Spingi.", descrizioneSenzaMacchina("Technogym: Chest Press\nSpingi."))
        assertNull(macchinaTechnogym("Spingi."))
        assertEquals("Spingi.", descrizioneSenzaMacchina("Spingi."))
    }
}
