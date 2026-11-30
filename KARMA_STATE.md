# KARMA VIDEO AI

- **Dernière version valide** — APK ARM64 v2.0.11.1. Navigation, import photo, accès à l’import WAN et export MP4 vérifiés en mode avion sur Android 15 émulé.
- **Dernier commit moteur** — [d3c6a1c, reprise WAN](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/commit/d3c6a1c7a203b69ecb1f40f9ec81fb532c4d52cf).
- **Erreur actuelle** — L’utilisateur rapporte un conflit avec un fichier existant. Son écran exact reste à identifier. Le Xiaomi avait aussi enregistré une erreur DNS sur Hugging Face.
- **Corrections** — Réutilisation des fichiers WAN validés par taille et SHA-256, récupération des téléchargements déjà terminés qui sont restés temporaires, reprise des partiels de la bonne version et remplacement individuel après vérification. Import des fichiers renommés « (1) » et boutons de reprise et réparation. La chaîne de build accepte un certificat stable fourni comme secret GitHub.
- **Tests** — Trois tests ciblés de récupération, reprise et noms en doublon. Signature et SHA-256 de l’APK vérifiés. [Parcours Android et MP4 de test](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46404609384/artifacts/15371408300).
- **Limites** — Le certificat stable n’a pas été configuré. La signature v2.0.11.1 diffère de celle de la v2.0.10.1 et empêche la mise à jour directe. Récupération du pack réel et génération sur Xiaomi encore à vérifier.
- **Dernier APK** — [KARMA-NATIVE-v2.0.11.1](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46403409561/artifacts/15370938515).
