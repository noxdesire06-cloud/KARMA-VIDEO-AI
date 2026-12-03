package com.tiggy.qwenimage.data

fun main() {
    val plan = KarmaClipPlan.build(
        "0:00 Il saisit le réveil\n[0:32] Le couplet commence\n0:40.125 Les oiseaux traversent un ciel gris\nUn plan de trois quarts",
        147_000, "BD détaillée", "cheveux bruns bouclés, boucle gauche")
    check(plan.map { it.cue.startMs to it.cue.endMs } == listOf(0L to 32_000L, 32_000L to 40_125L, 40_125L to 147_000L))
    check(plan[2].image.contains("Les oiseaux") && plan[2].image.contains("boucle gauche"))
    check(plan[2].motion.contains("Pas de simple zoom") && plan[2].cue.text.contains("Un plan de trois quarts"))
    check(KarmaClipPlan.label(40_125) == "0:40.125")
    check(KarmaClipPlan.label(147_000) == "2:27")
    check(KarmaClipPlan.build("0:10 Refrain", 60_000, "", "").map { it.cue.startMs } == listOf(0L, 10_000L))
    check(KarmaClipPlan.build("[Couplet]\nUne phrase\n[Refrain]\nUne autre", 5_001, "", "").map { it.cue.endMs } == listOf(2_500L, 5_001L))
    check(runCatching { KarmaClipPlan.build("0:10 A\n0:05 B", 60_000, "", "") }.isFailure)
    check(runCatching { KarmaClipPlan.build("0:10 A\n0:10 B", 60_000, "", "") }.isFailure)
    check(runCatching { KarmaClipPlan.build("1:00 Trop tard", 60_000, "", "") }.isFailure)
    check(runCatching { KarmaClipPlan.build("", 60_000, "", "") }.isFailure)
    check(runCatching { KarmaClipPlan.build("Une phrase", 0, "", "") }.isFailure)
    check(plan[2].poses.size == 3 && plan[2].poses.distinct().size == 3 &&
        plan[2].poses[1].contains("leurs ailes changent"))
    check(plan[0].poses[1].contains("les doigts se referment") && plan[0].poses.all { it.contains("boucle gauche") })
    println("13 contrôles du storyboard validés")
}
