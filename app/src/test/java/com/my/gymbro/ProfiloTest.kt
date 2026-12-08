package com.my.gymbro

import com.my.gymbro.data.ObiettivoPersonale
import com.my.gymbro.data.Profilo
import com.my.gymbro.data.Sesso
import com.my.gymbro.data.categoriaBmi
import com.my.gymbro.data.comeMappa
import com.my.gymbro.data.profiloDa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProfiloTest {

    private val io = Profilo(sesso = Sesso.UOMO, eta = 27, altezzaCm = 170, pesoKg = 65f)

    @Test
    fun bmiEFabbisogno() {
        assertEquals(22.5f, io.bmi!!, 0.05f)
        assertEquals("normopeso", categoriaBmi(io.bmi!!))
        // 10·65 + 6,25·170 − 5·27 + 5 = 1582,5
        assertEquals(1583, io.metabolismoBasale)
        assertEquals(2454, io.fabbisogno) // × 1,55 con 3 allenamenti
    }

    @Test
    fun obiettivo_cambiaCalorieEProteine() {
        val ricomposizione = io.copy(obiettivo = ObiettivoPersonale.RICOMPOSIZIONE)
        assertEquals(2204, ricomposizione.calorieObiettivo)
        assertEquals(104..130, ricomposizione.proteine)
    }

    @Test
    fun datiMancanti_nessunaStima() {
        assertNull(io.copy(sesso = null).metabolismoBasale)
        assertNull(io.copy(altezzaCm = null).bmi)
        assertEquals(io.bmi, io.copy(eta = null).bmi)
    }

    @Test
    fun salvataggio_rileggeTuttoUguale() {
        val p = io.copy(nome = "Ale", obiettivo = ObiettivoPersonale.MASSA, allenamentiSettimana = 4, pesoKg = 65.5f)
        assertEquals(p, profiloDa(p.comeMappa()))
        assertEquals(Profilo(), profiloDa(emptyMap()))
    }
}
