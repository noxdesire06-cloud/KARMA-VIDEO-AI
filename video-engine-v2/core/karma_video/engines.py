"""Registre honnête des moteurs KARMA VIDEO ENGINE V2.

Règle absolue ZERO COST : tout moteur dont le coût est inconnu ou > 0 est
bloqué dur par l'orchestrateur. Un moteur n'est « vérifié » qu'après un test
réel réussi ; « assisté » = l'utilisateur rend dans l'outil, l'app prépare et
importe ; « non vérifié » = listé mais jamais testé ici.
"""
from dataclasses import dataclass, field

VERIFIE = "verifie"
ASSISTE = "assiste"
NON_VERIFIE = "non_verifie"
BLOQUE_PAYANT = "bloque_payant"


@dataclass
class Engine:
    id: str
    nom: str
    role: str                      # image / video / audio / texte / montage / qc
    statut: str
    cout_eur: float | None         # None = inconnu -> bloqué
    droits: str = ""
    duree_max_s: float | None = None
    resolutions: tuple = ()
    forces: tuple = ()             # types de scènes où il excelle
    note: str = ""

    @property
    def utilisable(self) -> bool:
        return (self.statut in (VERIFIE, ASSISTE)
                and self.cout_eur is not None and self.cout_eur == 0)


REGISTRE = [
    Engine("loremotion-minimax-h3", "MiniMax H3 (via LoreMotion)", "video",
           ASSISTE, 0.0, "commercial autorisé (vérifié 2026-12-30)",
           duree_max_s=None, forces=("dialogue", "personnage", "lip-sync"),
           note="Gratuit illimité, 1 pub/rendu, sans filigrane, clips gardés 48 h. "
                "Aucune API publique : mode assisté uniquement."),
    Engine("loremotion-ltx-25", "LTX-Video 2.5 (via LoreMotion)", "video",
           ASSISTE, 0.0, "commercial autorisé (vérifié 2026-12-30)",
           forces=("mouvement", "action", "camera"),
           note="Gratuit illimité, 1 pub/rendu, sans filigrane, clips gardés 48 h. "
                "Aucune API publique : mode assisté uniquement."),
    Engine("loremotion-ltx-continue", "LTX Continue (via LoreMotion)", "video",
           NON_VERIFIE, None, forces=("continuite",),
           note="Existence non confirmée le 2026-12-30. Ne pas utiliser avant vérification."),
    Engine("loremotion-premium", "Modèles premium LoreMotion (Veo/Grok/Kling…)",
           "video", BLOQUE_PAYANT, None,
           note="Crédits payants : interdits par le zero cost, bloqués dans l'orchestrateur."),
    Engine("ffmpeg-local", "FFmpeg local", "montage", VERIFIE, 0.0,
           "logiciel libre", forces=("montage", "export"),
           note="Testé dans cette passe : assemblage + export MP4 réels."),
    Engine("ffprobe-qc", "FFprobe + analyse de frames", "qc", VERIFIE, 0.0,
           "logiciel libre", forces=("qc",),
           note="Testé dans cette passe : mesures brutes, aucun score inventé."),
    Engine("templates-locaux", "Templates locaux FR (histoire/prompts)", "texte",
           VERIFIE, 0.0, forces=("scenario", "prompt"),
           note="Zéro quota : génération locale par gabarits, testée."),
    Engine("wan-local-karma-video-ai", "WAN local (app KARMA-VIDEO-AI existante)",
           "video", NON_VERIFIE, 0.0,
           note="Inférence locale prouvée dans le dépôt (5 s, 256x448) mais lente "
                "(435 s de calcul) et non retestée dans cette passe."),
    Engine("agnes-flash", "Agnès Video 2.5 Flash (relais existant)", "video",
           NON_VERIFIE, None,
           note="Catalogue OK mais prix du compte non confirmé : bloqué tant que "
                "le zero cost n'est pas garanti par le fournisseur."),
    Engine("grok-images", "Grok (images de référence)", "image", NON_VERIFIE, None,
           note="Non testé dans cette passe ; quotas à préserver."),
    Engine("deepseek", "DeepSeek (recherche/scénario)", "texte", NON_VERIFIE, None,
           note="Non intégré dans cette passe."),
    Engine("chatgpt", "ChatGPT (supervision)", "texte", NON_VERIFIE, None,
           note="Quotas à préserver : jamais appelé automatiquement."),
    Engine("gemini", "Gemini (multimodal)", "texte", NON_VERIFIE, None,
           note="Non intégré dans cette passe."),
    Engine("happyone", "HappyOne", "video", NON_VERIFIE, None,
           note="À identifier et vérifier avant toute intégration."),
    Engine("google-flow", "Google Flow", "video", NON_VERIFIE, None,
           note="Gratuité et droits non vérifiés dans cette passe."),
    Engine("kaggle-colab-hf", "Kaggle / Colab / Hugging Face", "video",
           NON_VERIFIE, None, note="Secours possibles, non testés ; Kaggle abandonné "
           "par décision d'Eric-James le 2026-12-27, ne pas relancer sans accord."),
    Engine("opentoonz", "OpenToonz (animation locale)", "video", NON_VERIFIE, None,
           note="Non installé ni testé dans cette passe."),
    Engine("mediapipe-opencv", "MediaPipe / OpenCV (QC mouvement)", "qc",
           NON_VERIFIE, 0.0, note="Non installés ici ; le QC V2 utilise FFmpeg."),
    Engine("suno", "Suno (audio uniquement)", "audio", NON_VERIFIE, None,
           note="Réservé à l'audio, usage manuel par Eric-James."),
]


def par_id(engine_id: str) -> Engine:
    for e in REGISTRE:
        if e.id == engine_id:
            return e
    raise KeyError(engine_id)


def selectionner(role: str, type_scene: str = "", scores: dict | None = None) -> Engine:
    """Choisit le meilleur moteur utilisable (coût 0 confirmé) pour un rôle.

    scores : {engine_id: score moyen mesuré} issu de KARMA VIDEO INTELLIGENCE.
    Sans historique, on privilégie les forces déclarées puis le statut vérifié.
    Lève RuntimeError si aucun moteur gratuit confirmé n'existe : jamais de
    repli silencieux vers un moteur payant ou inconnu.
    """
    candidats = [e for e in REGISTRE if e.role == role and e.utilisable]
    if not candidats:
        raise RuntimeError(
            f"Aucun moteur '{role}' gratuit confirmé : production bloquée "
            "(zero cost). Vérifier un moteur avant de continuer.")
    scores = scores or {}

    def cle(e: Engine):
        return (scores.get(e.id, -1.0),
                1 if type_scene in e.forces else 0,
                1 if e.statut == VERIFIE else 0)

    return max(candidats, key=cle)


def tableau() -> list[dict]:
    return [{"id": e.id, "nom": e.nom, "role": e.role, "statut": e.statut,
             "cout_eur": e.cout_eur, "utilisable": e.utilisable,
             "droits": e.droits, "note": e.note} for e in REGISTRE]
