# KARMA VIDEO AI

- **Dernière version valide** — APK ARM64 v2.0.8.1 installé et lancé en mode avion sur Android 15 émulé. Export H.264 vérifié.
- **Dernier commit** — [9b2e78d, test d’export](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/commit/9b2e78d8e1a71f2621d0fa720c3a266bd11758f3). Source APK `0a5dd04`.
- **Erreur actuelle** — Le téléchargement sur le Xiaomi a échoué à résoudre `huggingface.co`. La v2.0.8.1 est signée par un certificat de test différent de celui des APK précédents.
- **Cause identifiée** — Échec de résolution DNS observé sur le Xiaomi. Le backend OpenCL épinglé refuse Immortalis. Les premiers essais d’export avaient des problèmes de transfert ou de vérification du fichier de référence.
- **Corrections réalisées** — WAN en CPU sur MT6989. Import local Wan2.2 Turbo par fichiers avec vérification de taille et SHA-256. Export des clips WAN sans audio via Media3. Tests GitHub Linux ARM64 et Android avec intégrité du fichier d’entrée et contrôle de la rotation du MP4.
- **Tests réussis** — Téléchargement et SHA-256 des poids réels, génération WAN CPU hors réseau sur Linux ARM64 de 5 images en 83,33 s. Sur Android émulé, installation et démarrage de l’APK exact en mode avion, accès à l’import WAN et export MP4 H.264 de 5 images distinctes affichées en 256 × 448. Trois tests d’intégrité de l’import passent. [Vidéo et journaux](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46359915874/artifacts/15350280536).
- **Tests échoués** — Téléchargement du pack sur le Xiaomi. Mise à jour directe depuis les anciennes versions de test à cause du certificat. Import complet du pack et génération Android sur Xiaomi non exécutés.
- **Prochaine action indispensable** — Valider l’import des 5,92 Go et la génération hors ligne sur un Xiaomi 14T Pro accessible au test, puis stabiliser la signature des futures mises à jour.
- **Dernier APK** — [KARMA-NATIVE-v2.0.8.1](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46358307274/artifacts/15349487497).
