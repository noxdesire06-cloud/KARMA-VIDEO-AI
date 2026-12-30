# Rapport de tests — 2026-12-30

## Tests automatisés core (unittest, Python 3.12, FFmpeg 9.1)
11 tests, tous verts (9,3 s) : blocage zero cost (payant + inconnu),
sélection moteur gratuit, blocage si aucun moteur, non-vérifiés jamais
déclarés connectés, apprentissage meilleur moteur, reprise + config stable,
histoire + pack LoreMotion, refus style 3D, publication sans publier,
QC accepte le mouvement / refuse l'image fixe, montage 2 clips 540×960.

## Validation technique interne d'assemblage (pas le clip de test livré)
6 clips existants assemblés par le nouveau moteur : MP4 31,68 s, 540×960,
H.264 + AAC, audio présent. QC : diff moyenne de mouvement 58,451
(seuil quasi-fixe 2,0), score documenté 100/100, verdict accepté.
Frames début/milieu/fin extraites et inspectées visuellement : personnage
cohérent, style 2D lumineux, aucun membre déformé visible.
Ce fichier sert uniquement de preuve technique interne ; le premier test
réel livré sera l'extrait « I have a dream » dès l'audio Suno récupéré.

## Android
Tests unitaires Kotlin écrits (storyboard, blocage premium, choix moteur).
Compilation APK via GitHub Actions uniquement (pas de Java local) :
statut réel rapporté après le push, jamais déclaré prêt avant CI verte.
