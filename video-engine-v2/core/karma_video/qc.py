"""Contrôle qualité réel via FFprobe/FFmpeg.

Mesures brutes uniquement, seuils documentés, refus motivé. Aucun score
inventé : le score QC est une fonction déterministe et documentée des
mesures (voir calculer_score), pas une estimation d'IA.
"""
import json
import subprocess
from pathlib import Path

# Seuils documentés
SEUIL_MOUVEMENT = 2.0      # différence moyenne de luminance (0-255) entre
                           # frames éloignées ; en dessous = image quasi-fixe
LARGEUR_MIN = 240
HAUTEUR_MIN = 240
DUREE_MIN_S = 1.0


def _run(cmd):
    return subprocess.run(cmd, capture_output=True, text=True)


def sonder(chemin: str | Path) -> dict:
    r = _run(["ffprobe", "-v", "error", "-show_streams", "-show_format",
              "-of", "json", str(chemin)])
    if r.returncode != 0:
        raise RuntimeError(f"ffprobe a échoué sur {chemin}: {r.stderr.strip()}")
    data = json.loads(r.stdout)
    video = next((s for s in data["streams"] if s["codec_type"] == "video"), None)
    audio = next((s for s in data["streams"] if s["codec_type"] == "audio"), None)
    return {
        "duree_s": round(float(data["format"]["duration"]), 3),
        "largeur": int(video["width"]) if video else 0,
        "hauteur": int(video["height"]) if video else 0,
        "codec_video": video["codec_name"] if video else None,
        "codec_audio": audio["codec_name"] if audio else None,
        "audio_present": audio is not None,
    }


def _frame_grise(chemin, t: float, w=64, h=64) -> bytes:
    r = subprocess.run(
        ["ffmpeg", "-v", "error", "-ss", str(t), "-i", str(chemin),
         "-frames:v", "1", "-vf", f"scale={w}:{h},format=gray",
         "-f", "rawvideo", "-"], capture_output=True)
    return r.stdout


def mouvement(chemin, duree: float) -> dict:
    """Différence moyenne absolue de luminance entre frames à 10/50/90 %."""
    frames = [_frame_grise(chemin, duree * f) for f in (0.1, 0.5, 0.9)]
    frames = [f for f in frames if len(f) == 64 * 64]
    if len(frames) < 2:
        return {"diff_moyenne": 0.0, "frames_lues": len(frames)}
    diffs = []
    for a, b in zip(frames, frames[1:]):
        diffs.append(sum(abs(x - y) for x, y in zip(a, b)) / len(a))
    return {"diff_moyenne": round(sum(diffs) / len(diffs), 3),
            "frames_lues": len(frames)}


def extraire_frames(chemin, dossier: str | Path, prefixe="frame") -> list[str]:
    dossier = Path(dossier)
    dossier.mkdir(parents=True, exist_ok=True)
    duree = sonder(chemin)["duree_s"]
    sorties = []
    for nom, frac in (("debut", 0.05), ("milieu", 0.5), ("fin", 0.95)):
        out = dossier / f"{prefixe}-{nom}.jpg"
        r = _run(["ffmpeg", "-v", "error", "-y", "-ss", str(duree * frac),
                  "-i", str(chemin), "-frames:v", "1", "-q:v", "3", str(out)])
        if r.returncode == 0 and out.exists():
            sorties.append(str(out))
    return sorties


def calculer_score(mesures: dict) -> float:
    """Score 0-100 déterministe : 40 pts mouvement (plafonné à diff=12),
    25 pts résolution (>=540 de petit côté = plein), 20 pts audio présent,
    15 pts durée >= 3 s (proportionnel en dessous). Documenté, reproductible."""
    diff = mesures.get("diff_moyenne", 0.0)
    pts_mouvement = 40.0 * min(diff / 12.0, 1.0)
    petit_cote = min(mesures.get("largeur", 0), mesures.get("hauteur", 0))
    pts_res = 25.0 * min(petit_cote / 540.0, 1.0)
    pts_audio = 20.0 if mesures.get("audio_present") else 0.0
    pts_duree = 15.0 * min(mesures.get("duree_s", 0.0) / 3.0, 1.0)
    return round(pts_mouvement + pts_res + pts_audio + pts_duree, 1)


def controler(chemin, exiger_audio: bool = True) -> dict:
    """Retourne mesures + verdict. Refus motivé, jamais silencieux."""
    mesures = sonder(chemin)
    mesures.update(mouvement(chemin, mesures["duree_s"]))
    refus = []
    if mesures["largeur"] < LARGEUR_MIN or mesures["hauteur"] < HAUTEUR_MIN:
        refus.append(f"résolution trop faible {mesures['largeur']}x{mesures['hauteur']}")
    if mesures["duree_s"] < DUREE_MIN_S:
        refus.append(f"durée trop courte {mesures['duree_s']} s")
    if mesures["diff_moyenne"] < SEUIL_MOUVEMENT:
        refus.append(f"image quasi-fixe (diff {mesures['diff_moyenne']} < "
                     f"seuil {SEUIL_MOUVEMENT}) : zoom/diaporama refusé")
    if exiger_audio and not mesures["audio_present"]:
        refus.append("aucune piste audio")
    mesures["score"] = calculer_score(mesures)
    mesures["verdict"] = "refuse" if refus else "accepte"
    mesures["refus"] = refus
    return mesures
