package fr.karma.workai

/** Logique pure KARMA VIDEO ENGINE V2 (testable sans Android).
 *  Miroir du core Python : mêmes styles, mêmes négatifs, même règle zero cost. */
object Core {

    data class Moteur(val nom: String, val statut: String, val note: String)

    // Statuts honnêtes : aucun moteur déclaré connecté sans test réel.
    val moteurs = listOf(
        Moteur("MiniMax H3 (LoreMotion)", "assisté gratuit",
            "Dialogues et personnages. 1 pub par rendu, sans filigrane, commercial autorisé."),
        Moteur("LTX-Video 2.5 (LoreMotion)", "assisté gratuit",
            "Mouvements et action. 1 pub par rendu, sans filigrane, commercial autorisé."),
        Moteur("LTX Continue", "non vérifié", "Existence non confirmée : ne pas utiliser."),
        Moteur("Modèles premium (Veo/Grok/Kling)", "BLOQUÉ payant",
            "Crédits payants : interdits par le zero cost."),
        Moteur("FFmpeg / montage local (PC)", "vérifié", "Assemblage et export MP4 testés."),
        Moteur("Templates locaux FR", "vérifié", "Histoire et prompts générés dans l'app, zéro quota."),
        Moteur("WAN local (KARMA-VIDEO-AI)", "non vérifié ici",
            "Inférence locale prouvée dans le dépôt, lente, non retestée."),
        Moteur("Agnès Flash", "bloqué", "Prix du compte non confirmé : zero cost non garanti."),
        Moteur("HappyOne / Google Flow / Kaggle / Colab / HF / OpenToonz",
            "non vérifiés", "Listés pour mémoire, jamais déclarés connectés sans test."),
        Moteur("Suno", "manuel", "Audio uniquement, par Eric-James."),
    )

    val styles = listOf(
        "2D traditionnelle" to "animation 2D traditionnelle dessinée main, contours nets, couleurs lumineuses",
        "Cartoon humoristique" to "cartoon humoristique, expressions exagérées, couleurs vives",
        "Manga" to "manga animé, traits précis, ombres cel-shading",
        "BD animée" to "bande dessinée animée, encrage marqué, aplats de couleur",
        "Cinéma peint" to "animation cinématographique peinte, lumière douce, profondeur",
        "Classique peint" to "dessin animé classique peint, décors détaillés",
    )

    const val NEGATIFS = "pas de visage déformé, pas de membre supplémentaire, " +
        "pas de doigts en trop, pas de personnage incohérent, pas de changement " +
        "de style, pas d'image fixe, pas de simple zoom, pas de flou excessif, " +
        "pas de traînées, pas de texte incrusté, pas de sous-titres"

    data class Scene(val numero: Int, val type: String, val description: String,
                     val moteur: String, val prompt: String)

    private val arcDessinAnime = listOf(
        "personnage" to "découvre le lieu et réagit avec surprise",
        "action" to "se lance dans l'aventure en courant et en riant",
        "dialogue" to "parle face caméra, lèvres synchronisées",
        "mouvement" to "tourne, saute et interagit avec le décor",
        "personnage" to "rencontre un compagnon et ils se saluent joyeusement",
        "action" to "réussit son défi dans un moment de joie partagée",
    )
    private val arcClip = listOf(
        "personnage" to "chante en marchant, regard caméra, lèvres synchronisées sur les paroles",
        "mouvement" to "danse en avançant, gestes amples sur le rythme",
        "personnage" to "chante le refrain avec émotion, foule qui grandit derrière",
        "action" to "traverse un décor nouveau en chantant et en riant",
        "dialogue" to "phrase chantée en gros plan, expression sincère",
        "mouvement" to "finale joyeuse, tout le monde danse ensemble",
    )

    fun moteurPour(typeScene: String): String = when (typeScene) {
        "dialogue", "personnage" -> "MiniMax H3 (gratuit LoreMotion)"
        else -> "LTX-Video 2.5 (gratuit LoreMotion)"
    }

    fun storyboard(idee: String, clipMusical: Boolean, styleIdx: Int,
                   dureeS: Int, vertical: Boolean): List<Scene> {
        val arc = if (clipMusical) arcClip else arcDessinAnime
        val nb = (dureeS / 5).coerceIn(2, 24)
        val style = styles[styleIdx.coerceIn(0, styles.lastIndex)].second
        val ratio = if (vertical) "vertical 9:16" else "horizontal 16:9"
        return (1..nb).map { i ->
            val (type, action) = arc[(i - 1) % arc.size]
            val desc = "Le héros $action. Contexte : $idee."
            val prompt = "$style, format $ratio. $desc Mouvement réel et fluide, " +
                "pas d'image fixe. Même personnage, même tenue, même style que la " +
                "scène précédente ; visage fidèle à l'image de référence. " +
                "Éviter : $NEGATIFS."
            Scene(i, type, desc, moteurPour(type), prompt)
        }
    }

    fun publication(titre: String, idee: String, clipMusical: Boolean): String {
        val tags = if (clipMusical) "#KARMA #clipmusical #musique #animation"
                   else "#KARMA #animation #dessinanimé #famille #humour"
        return "$titre\n$idee\nCréé avec KARMA VIDEO ENGINE V2.\n$tags"
    }
}
