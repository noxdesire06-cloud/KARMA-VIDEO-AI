# KARMA VIDEO AI

- **Dernière version valide** — APK ARM64 v2.0.10.1. Installation, démarrage, import photo et export galerie vérifiés en mode avion sur Android 15 émulé.
- **Dernier commit** — [cb81c01, interface livrée](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/commit/cb81c01c602a5fe46e30f7f168fe9bd4fdde3a5a).
- **Erreur actuelle** — Le Xiaomi avait échoué à résoudre `huggingface.co`. L’APK de test est signé par un certificat différent de celui des anciennes versions.
- **Cause identifiée** — Échec DNS observé sur le Xiaomi et incompatibilité entre Immortalis et l’OpenCL du moteur épinglé. Les anciens APK CI utilisent des certificats de test distincts.
- **Corrections réalisées** — Interface native à quatre onglets et action principale fixe. Profils Aperçu, Standard et Détaillé avec adaptation au niveau thermique signalé par Android au lancement. Référence photo décodée, orientée et redimensionnée avant inférence. WAN CPU sur MT6989, import SHA-256, miroir au choix et export local Media3 vers Films/KARMA. Outils avancés accessibles dans Réglages.
- **Tests réussis** — Build ARM64, signature et sommes SHA-256 de l’APK, tests des profils, sélection réelle d’une image via le sélecteur Android, action principale visible après import, navigation sur les quatre onglets, export H.264 via la galerie en mode avion. Le clip exporté affiche cinq images distinctes en 256 × 448. Génération CPU de référence sur Linux ARM64 en 83,33 s. [Captures, vidéo et journaux](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46401657412/artifacts/15370046529).
- **Tests échoués** — Téléchargement sur le Xiaomi avec le DNS observé et mise à jour directe depuis des APK signés par un autre certificat. Génération, import des 5,92 Go, vitesse et chauffe sur Xiaomi 14T Pro non mesurés.
- **Prochaine action indispensable** — Valider la génération et les profils sur un Xiaomi 14T Pro accessible au test. Stabiliser la signature des futures versions avant leur diffusion en mise à jour.
- **Dernier APK** — [KARMA-NATIVE-v2.0.10.1](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46400417494/artifacts/15370910185).
