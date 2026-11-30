# KARMA VIDEO AI

- **Dernière version valide** — APK v2.0.5.1 compilé et vérifié. WAN 2.2 validé hors ligne sur Linux ARM64.
- **Dernier commit** — [2f04311, test WAN réel hors ligne](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/commit/2f043118b0af9f044972e4a12b9b7718e441b07a). Source de l’APK v2.0.5.1 `c91c22e`.
- **Erreur actuelle** — Sur le Xiaomi, le téléchargement ne résout pas `huggingface.co`. Le pack est affiché comme non téléchargé.
- **Cause identifiée** — L’échec de téléchargement est une erreur DNS observée sur le téléphone. Le backend OpenCL épinglé refuse aussi le GPU Immortalis, contourné par la voie CPU sur MT6989.
- **Corrections réalisées** — Voie CPU et diagnostic du backend dans l’APK, test WAN dédié à ARM64 sur GitHub avec vérification SHA-256, cache des trois poids, réseau isolé et contrôle des images produites.
- **Tests réussis** — Signature, SHA-256 et ELF ARM64 de l’APK, 11 tests Kotlin, téléchargement et empreintes des trois poids WAN 2.2, chargement et génération CPU hors ligne depuis une image de test, WebM de 5 images distinctes à 256 × 448 en 83,33 s et 6 281 424 Kio de mémoire résidente maximale sur Linux ARM64. [Journaux et vidéo](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46354100948/artifacts/15348495164).
- **Tests échoués** — Téléchargement du pack sur le Xiaomi dans la capture utilisateur. Mise à jour directe depuis v2.0.2.1 impossible avec les certificats actuels. Génération Android et export MP4 sur le Xiaomi non exécutés.
- **Prochaine action indispensable** — Fournir au Xiaomi un pack vérifié et tester l’APK Android hors ligne lorsqu’un appareil cible peut être piloté à distance. Prévoir une signature persistante et la migration des modèles avant distribution des mises à jour.
- **Dernier APK** — [KARMA-NATIVE-v2.0.5.1](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46347943582/artifacts/15345857124).
