package io.github.njko.boardmeeting.son

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Bruitages synthétisés : durée attendue, audibles, sans saturation, identiques d'une fois à l'autre. */
class SyntheseTest {
    @Test
    fun chaqueBruitageEstAudibleSansSaturer() {
        for (b in Bruitage.entries) {
            val pcm = b.synthese()
            assertTrue(pcm.size in 500..Synthese.FREQUENCE * 2, "$b : durée")
            val crete = pcm.maxOf { abs(it.toInt()) }
            assertTrue(crete in 8000..32000, "$b : crête $crete")
            assertEquals(pcm.toList(), b.synthese().toList(), "$b : même son à chaque fois")
        }
    }
}
