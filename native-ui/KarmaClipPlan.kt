package com.tiggy.qwenimage.data

import ai.karma.video.KarmaTiming
internal data class ClipCue(val startMs: Long, val endMs: Long, val text: String)
internal data class ClipShot(val cue: ClipCue, val image: String, val motion: String, val poses: List<String>)

internal object KarmaClipPlan {
    private val timed = Regex("""^\s*\[?(\d{1,3}):([0-5]\d)(?:[.,](\d{1,3}))?\]?\s*(?:[-–:]\s*)?(.+?)\s*$""")
    private val section = Regex("""^\[[^\]]+]$""")
    private val framing = listOf("plan large lisible", "plan moyen à hauteur du regard", "gros plan expressif", "plan de trois quarts")
    private val direction = listOf("poser le décor et l'action", "montrer la réaction du personnage", "souligner le détail qui porte l'émotion", "préparer le raccord vers le plan suivant")

    // Port of the pose progression idea from KARMA Animation Studio's photo-director.
    private val poseRules = listOf(
        Regex("""\b(oiseaux?|birds?)\b.*\b(travers\w*|vol\w*|fl\w*)""") to listOf(
            "les oiseaux entrent au bord du cadre", "leurs ailes changent de position au milieu de la traversée", "les oiseaux atteignent l’autre côté du cadre"),
        Regex("""\b(sais\w*|attrap\w*|prend\w*)\b.*\b(réveil|reveil|alarm)\b""") to listOf(
            "la main s’approche du réveil", "les doigts se referment autour du réveil", "le bras soulève le réveil, la prise reste visible"),
        Regex("""\b(danse\w*|dansent|danc\w*)\b""") to listOf(
            "poids sur un pied, genoux détendus", "un pied s’écarte et le bassin accompagne le déplacement", "le poids passe sur l’autre pied et les bras suivent"),
        Regex("""\b(saut\w*|jump\w*|bond\w*)\b""") to listOf(
            "genoux fléchis, les pieds sont encore au sol", "le corps monte et les deux pieds quittent le sol", "les pieds retouchent le sol, genoux amortis"),
        Regex("""\b(march\w*|walk\w*|avance\w*)\b""") to listOf(
            "un pied en appui et l’autre talon se lève", "le pied libre passe devant", "le talon touche le sol et le poids se transfère"),
        Regex("""\b(tourn\w*|pivot\w*|turn\w*)\b""") to listOf(
            "la tête amorce la rotation", "les épaules suivent à mi-course", "le corps termine le mouvement dans la direction annoncée")
    )
    private fun poses(text: String): List<String> = poseRules
        .filter { (pattern, _) -> pattern.containsMatchIn(text.lowercase()) }
        .take(3)
        .map { it.second }
        .takeIf { it.isNotEmpty() }
        ?.let { matches -> (0..2).map { phase -> matches.joinToString(" ; ") { it[phase] } } }
        ?: listOf("pose de départ, mouvement sur le point de commencer",
            "étape intermédiaire lisible, geste ou expression distincte", "pose finale, conséquence visible du mouvement")

    fun build(source: String, durationMs: Long, style: String, identity: String, accents: LongArray = longArrayOf()): List<ClipShot> {
        require(durationMs in 1_000..3_600_000) { "La durée doit être comprise entre 1 seconde et 1 heure." }
        val lines = source.lineSequence().map(String::trim).filter(String::isNotBlank).toList()
        require(lines.isNotEmpty()) { "Ajoute des paroles ou des indications de scène." }
        val marks = lines.mapIndexedNotNull { i, line -> timed.matchEntire(line)?.let { i to it } }
        val cues = if (marks.isNotEmpty()) {
            require(marks.first().first == 0) { "Commence par un repère (par exemple 0:00) ou enlève les timecodes." }
            val hints = marks.mapIndexed { i, (lineIndex, tag) ->
                val ms = tag.groupValues[1].toLong() * 60_000 + tag.groupValues[2].toLong() * 1_000 +
                    tag.groupValues[3].padEnd(3, '0').toLong()
                val note = (listOf(tag.groupValues[4]) + lines.subList(lineIndex + 1,
                    marks.getOrNull(i + 1)?.first ?: lines.size)).joinToString(" ")
                ms to note
            }
            require(hints.all { it.first < durationMs } && hints.zipWithNext().all { it.first.first < it.second.first }) {
                "Les repères doivent être croissants et placés avant la fin du morceau."
            }
            val padded = if (hints.first().first == 0L) hints else listOf(0L to "Introduction du morceau, avant le premier repère.") + hints
            padded.mapIndexed { i, (start, note) -> ClipCue(start, padded.getOrNull(i + 1)?.first ?: durationMs, note) }
        } else {
            val blocks = ArrayList<String>()
            var current = ArrayList<String>()
            lines.forEach { line ->
                if (line.matches(section) || current.size >= 4) {
                    if (current.isNotEmpty()) blocks += current.joinToString(" ")
                    current = ArrayList()
                }
                current += line
            }
            if (current.isNotEmpty()) blocks += current.joinToString(" ")
            require(blocks.size <= durationMs / 100) { "Trop de scènes pour cette durée." }
            val cuts = KarmaTiming.boundaries(durationMs, blocks.size, accents)
            blocks.mapIndexed { i, block -> ClipCue(cuts[i], cuts[i + 1], block) }
        }
        require(cues.size <= 120) { "Limite du storyboard : 120 scènes. Regroupe quelques indications." }
        val look = style.trim().ifBlank { "bande dessinée détaillée, couleurs et lumière cohérentes" }
        val subject = identity.trim().ifBlank { "même personnage et même tenue d'un plan à l'autre" }
        return cues.mapIndexed { i, cue ->
            val idx = i % framing.size
            val note = cue.text.take(1200)
            val image = "Image originale, format 9:16. Style : $look. Continuité : $subject. Cadre : ${framing[idx]}. " +
                "Intention : ${direction[idx]}. Indication de scène ou paroles à traduire visuellement : « $note ». Pas de texte incrusté."
            val poses = poses(note)
            ClipShot(cue, image,
                "Animer le sujet dans le cadre selon cette indication : « $note ». " +
                    "Progression : ${poses.joinToString(" → ")}. Garder visage, tenue, lumière et décor. " +
                    "Pas de simple zoom sur une image fixe.",
                poses.map { phase -> "$image Même cadrage pour toute la scène. Pose à dessiner : $phase." })
        }
    }

    fun label(ms: Long): String {
        val frac = (ms % 1000).toString().padStart(3, '0').trimEnd('0')
        return "${ms / 60_000}:${(ms / 1000 % 60).toString().padStart(2, '0')}" + if (frac.isEmpty()) "" else ".$frac"
    }
}
