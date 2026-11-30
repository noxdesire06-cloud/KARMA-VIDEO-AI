# KARMA VIDEO AI

- **Dernière version valide** — v2.0.5.1 compilée et vérifiée. Aucune version WAN validée en génération sur le Xiaomi 14T Pro.
- **Dernier commit** — [c91c22e, source du dernier APK](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/commit/c91c22e55588c0dc80be96709a696cec719afe7a).
- **Erreur actuelle** — L’ancien APK affiche un échec d’architecture ou de format pendant WAN 2.2 Turbo sur le Xiaomi. Le journal brut de cette tentative est indisponible.
- **Cause identifiée** — WAN demandait OpenCL par défaut. Le backend ggml épinglé accepte Adreno et Intel et refuse Immortalis.
- **Corrections réalisées** — WAN utilise la voie CPU sur MT6989/Dimensity 9300, y compris si OpenCL est mémorisé. Le journal affiche le backend réel. L’ancien workflow est manuel et le workflow natif conserve les bibliothèques compilées et leurs en-têtes dans son cache.
- **Tests réussis** — 11 tests Kotlin ciblés, en-têtes WAN 2.2 GGUF v3/SafeTensors et métadonnées SHA-256 vérifiés, tests Android et compilation GitHub réussis, signature, SHA-256, activité de lancement et ELF ARM64 de l’APK vérifiés.
- **Tests échoués** — Génération WAN 2.2 avec l’ancien APK sur le Xiaomi. La différence de certificat entre v2.0.2.1 et v2.0.5.1 empêche la mise à jour directe. Le correctif reste à valider en génération réelle.
- **Prochaine action indispensable** — Avec le pack déjà installé, désactiver « GPU OpenCL DiT vidéo » dans les options vidéo de l’ancienne version puis tester en mode avion à 256 × 448, 5 images. Relever le chargement, le rendu et l’export. Prévoir une signature persistante et une migration des données avant distribution des mises à jour.
- **Dernier APK** — [KARMA-NATIVE-v2.0.5.1](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46347943582/artifacts/15345857124).
