package fr.karma.workai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreTest {
    @Test
    fun storyboard_clip_vertical() {
        val scenes = Core.storyboard("Un chanteur voyage", true, 0, 30, true)
        assertEquals(6, scenes.size)
        assertTrue(scenes[0].prompt.contains("vertical 9:16"))
        assertTrue(scenes[0].prompt.contains("pas de membre supplémentaire"))
    }

    @Test
    fun moteurs_payants_bloques() {
        val premium = Core.moteurs.first { it.nom.contains("premium") }
        assertTrue(premium.statut.contains("BLOQUÉ"))
        assertTrue(Core.moteurs.none {
            it.statut == "connecté" || it.statut == "vérifié" &&
                it.nom.contains("HappyOne")
        })
    }

    @Test
    fun choix_moteur_par_scene() {
        assertTrue(Core.moteurPour("dialogue").contains("MiniMax"))
        assertTrue(Core.moteurPour("action").contains("LTX"))
    }
}
