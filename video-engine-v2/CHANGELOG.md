# Changelog KARMA VIDEO ENGINE V2

## 2.0.0 — 2026-12-30
- Audit lecture seule du dépôt KARMA-VIDEO-AI (choisi par Eric-James ;
  KARMA-WORK-AI n'existe pas) : existant conservé, V2 en sous-dossier
  `video-engine-v2/`, `main` (création de branche refusée à l'intégration GitHub : 403 ; fichiers 100 % nouveaux, aucun existant écrasé).
- Core Python zéro dépendance : orchestrateur moteurs avec blocage dur de
  tout coût inconnu ou > 0, KARMA VIDEO INTELLIGENCE SQLite (apprentissage
  par scores réels, reprise, config stable), pipeline prompt → pack
  LoreMotion assisté → QC réel → montage FFmpeg → MP4 → publication préparée.
- App Android Kotlin zéro dépendance (Xiaomi 14T Pro), identifiant distinct
  de l'ancienne app, tableau de bord moteurs honnête, imports réels,
  statistiques locales SQLite.
- Tests core : 11 tests unittest verts. Validation technique interne
  d'assemblage sur clips existants : 31,68 s, 540×960, QC accepté
  (diff mouvement 58,451, score documenté 100/100), frames inspectées.
- Premier test réel : titre « I have a dream » (KarManoX) choisi par
  Eric-James à la place d'ENJOY YOUR LIFE ; pack prêt, audio Suno en attente
  de récupération — aucun extrait produit avec une autre musique.
