# KARMA VIDEO AI

- **Dernière version valide** — v2.0.2.1 compilée sur GitHub. Aucune version WAN validée en génération sur le Xiaomi 14T Pro.
- **Dernier commit** — [HEAD de main](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/commits/main/).
- **Erreur actuelle** — WAN 2.2 Turbo affiche un échec d’architecture ou de format sur le Xiaomi. Le journal brut de cette tentative n’est pas disponible.
- **Cause identifiée** — WAN demande OpenCL par défaut. Le backend ggml épinglé accepte Adreno et Intel et refuse Immortalis. Les trois tailles et SHA-256 du manifeste WAN 2.2 correspondent aux métadonnées des fournisseurs.
- **Corrections réalisées** — WAN utilise son chemin CPU sur MT6989/Dimensity 9300, y compris si un réglage OpenCL est enregistré. Le journal indique le backend réellement utilisé. L’ancien workflow est manuel et le workflow natif met en cache ses dépendances compilées.
- **Tests réussis** — Application des correctifs sur Omni épinglé, manifeste WAN 2.2 comparé aux sources, 11 tests Kotlin de commande native, dont CPU avec photo et 5 images, et validation des déclencheurs CI.
- **Tests échoués** — Génération WAN 2.2 avec l’APK précédent sur le Xiaomi. Chargement et rendu réels du correctif encore à vérifier.
- **Prochaine action indispensable** — Vérifier le build ARM64, puis exécuter WAN 2.2 avec le pack déjà installé en mode avion, CPU, 256 × 448, 5 images. Relever le journal de chargement et vérifier la lecture et l’export.
- **Dernier APK** — [KARMA-NATIVE-v2.0.2.1](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46341599434/artifacts/15342911873).
