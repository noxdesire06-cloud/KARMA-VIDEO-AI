"""Pipeline KARMA VIDEO ENGINE V2 : prompt -> histoire -> scènes -> prompts
vidéo -> pack LoreMotion assisté -> import clips -> QC -> montage FFmpeg ->
MP4 -> préparation publication (sans jamais publier).

Génération d'histoire/prompts 100 % locale par gabarits FR (zéro quota).
Les moteurs externes gratuits confirmés sont utilisés en mode assisté :
l'app prépare tout, l'utilisateur rend dans LoreMotion (pub par rendu,
aucun contournement), puis importe les MP4 téléchargés.
"""
import json
import re
import shutil
import subprocess
from pathlib import Path

from . import engines, qc

STYLES = {
    "2d-traditionnelle": "animation 2D traditionnelle dessinée main, contours nets, couleurs lumineuses",
    "cartoon": "cartoon humoristique, expressions exagérées, couleurs vives",
    "manga": "manga animé, traits précis, ombres cel-shading",
    "bd-animee": "bande dessinée animée, encrage marqué, aplats de couleur",
    "cinema": "animation cinématographique peinte, lumière douce, profondeur",
    "classique-peint": "dessin animé classique peint, décors détaillés",
}
# Pas de 3D simplifiée imposée : aucun style 3D dans le catalogue.

NEGATIFS = ("pas de visage déformé, pas de membre supplémentaire, pas de doigts "
            "en trop, pas de personnage incohérent, pas de changement de style, "
            "pas d'image fixe, pas de simple zoom, pas de flou excessif, "
            "pas de traînées, pas de texte incrusté, pas de sous-titres")

# Gabarits d'arcs narratifs (type de scène, action, mouvement caméra)
ARCS = {
    "dessin-anime": [
        ("personnage", "découvre le lieu et réagit avec surprise", "plan moyen, léger travelling avant"),
        ("action", "se lance dans l'aventure en courant et en riant", "suivi latéral fluide"),
        ("dialogue", "parle face caméra avec une expression expressive, lèvres synchronisées", "gros plan stable"),
        ("mouvement", "tourne, saute et interagit avec le décor", "plan large, caméra qui pivote doucement"),
        ("personnage", "rencontre un compagnon et ils se saluent joyeusement", "plan moyen deux personnages"),
        ("action", "réussit son défi dans un moment de joie partagée", "travelling arrière révélant le décor"),
    ],
    "clip-musical": [
        ("personnage", "chante en marchant, regard vers la caméra, lèvres synchronisées sur les paroles", "travelling arrière face au chanteur"),
        ("mouvement", "danse en avançant, gestes amples sur le rythme", "suivi latéral dynamique"),
        ("personnage", "chante le refrain avec émotion, foule qui grandit derrière", "plan moyen puis élargissement"),
        ("action", "traverse un décor nouveau en chantant et en riant", "caméra qui orbite lentement"),
        ("dialogue", "phrase chantée en gros plan, expression sincère", "gros plan, fond vivant"),
        ("mouvement", "finale joyeuse, tout le monde danse ensemble", "plan large festif"),
    ],
}


def slug(texte: str) -> str:
    s = re.sub(r"[^a-z0-9]+", "-", texte.lower().encode("ascii", "ignore").decode())
    return s.strip("-")[:48] or "production"


def creer_histoire(idee: str, type_prod: str, style: str, duree_s: int,
                   personnages: list[str] | None = None) -> dict:
    if style not in STYLES:
        raise ValueError(f"Style inconnu: {style}. Choix: {sorted(STYLES)}")
    if type_prod not in ARCS:
        raise ValueError(f"Type inconnu: {type_prod}. Choix: {sorted(ARCS)}")
    arc = ARCS[type_prod]
    nb_scenes = max(2, min(24, round(duree_s / 5)))
    duree_scene = round(duree_s / nb_scenes, 1)
    persos = personnages or ["le héros"]
    fiches = [{"nom": p, "description": f"{p}, apparence constante dans toutes "
               "les scènes, même tenue, mêmes proportions, visage fidèle à "
               "l'image de référence"} for p in persos]
    scenes = []
    for i in range(nb_scenes):
        type_scene, action, camera = arc[i % len(arc)]
        scenes.append({
            "numero": i + 1, "type_scene": type_scene,
            "duree_s": duree_scene,
            "description": f"{persos[0]} {action}. Contexte : {idee}.",
            "camera": camera,
            "continuite": ("Même personnage, même tenue, même style que la "
                           "scène précédente ; décor cohérent."),
        })
    return {"idee": idee, "type": type_prod, "style": style,
            "duree_s": duree_s, "personnages": fiches, "scenes": scenes}


def prompt_video(histoire: dict, scene: dict, format_video: str) -> str:
    ratio = "vertical 9:16" if format_video == "vertical" else "horizontal 16:9"
    return (
        f"{STYLES[histoire['style']]}, format {ratio}. "
        f"{scene['description']} Mouvement réel et fluide des personnages, "
        f"pas d'image fixe. Caméra : {scene['camera']}. "
        f"{scene['continuite']} "
        f"Personnages : {'; '.join(f['description'] for f in histoire['personnages'])}. "
        f"Éviter : {NEGATIFS}.")


def preparer_pack(histoire: dict, format_video: str, dossier: str | Path,
                  intelligence=None, images_ref: dict | None = None) -> dict:
    """Crée le pack LoreMotion assisté : un dossier par scène avec prompt
    copiable ligne par ligne, réglages et image de référence si fournie."""
    dossier = Path(dossier)
    dossier.mkdir(parents=True, exist_ok=True)
    manifeste = {"production": slug(histoire["idee"]), "format": format_video,
                 "style": histoire["style"], "scenes": []}
    scores = {}
    if intelligence is not None:
        scores = {m: v["score_moyen"]
                  for m, v in intelligence.scores_par_moteur().items()}
    for scene in histoire["scenes"]:
        moteur = engines.selectionner("video", scene["type_scene"], scores)
        prompt = prompt_video(histoire, scene, format_video)
        d = dossier / f"scene-{scene['numero']:02d}"
        d.mkdir(exist_ok=True)
        (d / "prompt.txt").write_text(prompt + "\n", encoding="utf-8")
        reglages = [
            f"Moteur gratuit à choisir dans LoreMotion : {moteur.nom}",
            f"Format : {'9:16 vertical' if format_video == 'vertical' else '16:9 horizontal'}",
            f"Durée visée : {scene['duree_s']} s",
            "Image de départ : image-reference (si présente dans ce dossier)",
            "Après le rendu : télécharger le MP4 (gardé 48 h sur LoreMotion)",
            f"Enregistrer le clip sous : scene-{scene['numero']:02d}.mp4",
            "Modèles premium à crédits : NE PAS utiliser (zero cost).",
        ]
        (d / "reglages.txt").write_text("\n".join(reglages) + "\n", encoding="utf-8")
        img = (images_ref or {}).get(scene["numero"])
        if img and Path(img).exists():
            shutil.copy(img, d / f"image-reference{Path(img).suffix}")
        manifeste["scenes"].append({
            "numero": scene["numero"], "type_scene": scene["type_scene"],
            "moteur": moteur.id, "prompt": prompt, "dossier": str(d),
            "clip_attendu": f"scene-{scene['numero']:02d}.mp4"})
    (dossier / "manifeste.json").write_text(
        json.dumps(manifeste, ensure_ascii=False, indent=2), encoding="utf-8")
    (dossier / "LISEZ-MOI.txt").write_text(
        "1. Ouvrir https://loremotion.com/generate/ (compte gratuit).\n"
        "2. Pour chaque scène : choisir le moteur gratuit indiqué dans "
        "reglages.txt, coller prompt.txt, ajouter l'image de référence.\n"
        "3. Lancer le rendu (une publicité par rendu, c'est le modèle "
        "gratuit : ne pas la contourner).\n"
        "4. Télécharger chaque MP4 et le placer dans le dossier clips/ "
        "avec le nom indiqué.\n"
        "5. Lancer le montage : python -m karma_video montage ...\n",
        encoding="utf-8")
    (dossier / "clips").mkdir(exist_ok=True)
    return manifeste


def montage(clips: list[str | Path], sortie: str | Path,
            format_video: str = "vertical", audio: str | Path | None = None,
            duree_max_s: float | None = None) -> dict:
    """Assemble les clips (normalisés) + audio optionnel synchronisé dès 0.
    Retourne les mesures ffprobe du fichier produit."""
    if not clips:
        raise ValueError("Aucun clip à assembler.")
    for c in clips:
        if not Path(c).exists():
            raise FileNotFoundError(f"Clip introuvable : {c}")
    largeur, hauteur = (540, 960) if format_video == "vertical" else (960, 540)
    sortie = Path(sortie)
    sortie.parent.mkdir(parents=True, exist_ok=True)
    entrees, filtres = [], []
    for i, c in enumerate(clips):
        entrees += ["-i", str(c)]
        filtres.append(
            f"[{i}:v]scale={largeur}:{hauteur}:force_original_aspect_ratio=increase,"
            f"crop={largeur}:{hauteur},fps=24,setsar=1[v{i}]")
    filtres.append("".join(f"[v{i}]" for i in range(len(clips)))
                   + f"concat=n={len(clips)}:v=1:a=0[vout]")
    cmd = ["ffmpeg", "-v", "error", "-y", *entrees]
    if audio:
        cmd += ["-i", str(audio)]
        audio_idx = len(clips)
        cmd += ["-filter_complex", ";".join(filtres), "-map", "[vout]",
                "-map", f"{audio_idx}:a", "-c:a", "aac", "-b:a", "160k",
                "-shortest"]
    else:
        # Audio des clips concaténé aussi, pour ne pas perdre le son existant
        filtres_audio = [f"[{i}:a]aresample=44100[a{i}]" for i in range(len(clips))]
        filtres_all = filtres + filtres_audio + [
            "".join(f"[a{i}]" for i in range(len(clips)))
            + f"concat=n={len(clips)}:v=0:a=1[aout]"]
        cmd += ["-filter_complex", ";".join(filtres_all), "-map", "[vout]",
                "-map", "[aout]", "-c:a", "aac", "-b:a", "160k"]
    if duree_max_s:
        cmd += ["-t", str(duree_max_s)]
    cmd += ["-c:v", "libx264", "-preset", "medium", "-crf", "20",
            "-pix_fmt", "yuv420p", "-movflags", "+faststart", str(sortie)]
    r = subprocess.run(cmd, capture_output=True, text=True)
    if r.returncode != 0:
        raise RuntimeError(f"Montage FFmpeg échoué : {r.stderr[-800:]}")
    return qc.sonder(sortie)


def preparer_publication(titre: str, idee: str, type_prod: str) -> dict:
    """Prépare titre/description/hashtags. Ne publie RIEN."""
    tags = ["#KARMA", "#animation", "#dessinanimé"]
    tags += ["#clipmusical", "#musique"] if type_prod == "clip-musical" \
        else ["#famille", "#humour"]
    return {"titre": titre,
            "description": f"{idee}\nCréé avec KARMA VIDEO ENGINE V2.",
            "hashtags": " ".join(tags),
            "plateformes": ["TikTok", "Instagram", "YouTube"],
            "publie": False,
            "note": "Préparation uniquement : publication après validation "
                    "d'Eric-James, jamais automatique."}
