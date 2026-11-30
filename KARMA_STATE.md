# KARMA VIDEO AI

- **Dernière version validée en CI** — APK ARM64 v2.0.12.1. Installation, import photo, navigation et export MP4 en mode avion sur Android 15 émulé.
- **Code moteur** — [b40305f](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/commit/b40305ff0bece390c5bca0632a00f6a1eb5a04ec).
- **Incident sur le Xiaomi** — Le processus Android de WAN se déconnecte pendant un aperçu 256 × 448 de cinq images. Le message précédent évoquait la mémoire sans identifier la cause.
- **Correctif** — WAN 2.2 Turbo sur MT6989 utilise le CPU, les poids lus depuis le stockage et le décodage par blocs. Le diagnostic utilise le motif de sortie Android s’il est disponible et s’affiche en français. Le pack existant reste compatible.
- **Tests** — 12 tests de commande native. Sur Linux ARM64, la même référence WAN hors ligne a produit cinq images distinctes en 83,87 s. Pic RSS de 3 209 892 Kio contre 6 281 424 Kio avant, soit environ 49 % de moins. [Test WAN](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46432533636/artifacts/15385466435) · [Contrôle Android](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46434754016).
- **Limites** — La génération corrigée reste à valider sur le Xiaomi. Les APK v2.0.12.1 et v2.0.11.1 portent des certificats de test différents. La clé précédente et une signature stable en CI restent indisponibles. Conserver l’installation de l’utilisateur et ses modèles.
- **APK archivé** — [KARMA-NATIVE-v2.0.12.1](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46433188622/artifacts/15387361222).
