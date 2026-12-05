# Mesures KARMA VIDEO AI

## Version de mesure ARM64 2.3.11.1

Le test Android 16 en mode avion installe l'APK, importe une photo, exporte le MP4, analyse le morceau, assemble le flipbook et enregistre le rapport depuis les réglages. L'assemblage WAN est vérifié séparément avec trois segments VP8 synthétiques. Le banc Android utilise un émulateur SDK 36 sur hôte x86-64. Les chiffres ci-dessous correspondent à un essai.

| Opération sur l'émulateur | Temps écoulé | Pic RSS échantillonné | Sortie |
| --- | ---: | ---: | --- |
| Activité jusqu'au premier pré-dessin | 1,730 s | 268,0 Mio | Démarrage à froid ADB de 3,978 s, avec un périmètre de mesure plus large |
| Analyse d'un WAV de 4 s | 0,198 s | 293,6 Mio | 2 accents détectés |
| Export d'un aperçu de 5 images | 0,935 s | 292,0 Mio | H.264, 0,312 s, 22 685 octets |
| Montage de deux images et d'une piste audio | 2,419 s | 393,8 Mio | H.264, 720 × 720, 24 i/s, 96 images sur 4,000 s, AAC, 90 778 octets |
| Assemblage WAN de test et transcodage | 2,184 s | 299,1 Mio | H.264, 256 × 448 affiché, 80 images sur 4,999 s, 162 876 octets |

L'analyse du MP4 musical confirme une coupe à **1,500 s** et une première attaque AAC à **1,540 s** selon le seuil de détection utilisé. Le débit d'images de 24 i/s vient de la piste vidéo. Le rapport Android donne aussi une estimation par le rapport entre le nombre d'images et la durée du conteneur, qui inclut la piste AAC de 4,012 s. Les capteurs de l'émulateur déclarent 25 °C pour la batterie et un niveau thermique de 0. La variation de charge est indisponible sur ce test.

[Compilation et tests unitaires](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47213172553) · [Test Android 16](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47213172662) · [Médias et rapports de test](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47213172662/artifacts/15778522399)

L'APK de test signé pèse **115 081 650 octets**. Huit bibliothèques ELF ARM64 alignées sur 16 Kio ont été vérifiées. Son identifiant est `ai.karma.video.metricstest`, pour une installation parallèle. SHA-256 `fd8428bd9836e9511f50b03cd3c5d1228e29a487944afd0c77936145fb60f336`. [APK et empreinte](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47213172553/artifacts/15777569138)

## Inférence réelle hors ligne sur Linux ARM64

| Travail | Sortie | Temps de calcul | Pic RSS |
| --- | --- | ---: | ---: |
| WAN Rapide, portrait NASA, trois segments | H.264, 256 × 448, 16 i/s, 80 images distinctes sur 5,000 s, 310 114 octets | 435,71 s | 3,06 Gio |
| DreamShaper 8 LCM, 4 étapes, 4 threads CPU | PNG 384 × 384, 243 363 octets | 64,49 s | 2,42 Gio |
| DreamShaper 8 LCM, 8 étapes, 4 threads CPU | PNG 512 × 512, 582 490 octets | 245,14 s | 3,14 Gio |

Le rendu WAN a demandé 87,14 secondes de calcul par seconde produite. Le SSIM global par rapport au portrait initial est de 0,928 à la première image et 0,425 à la dernière, avec une moyenne de 0,586 sur 80 images. Le calcul FFmpeg compare toutes les images au même portrait. Le score varie avec le mouvement de la tête, le bruit et les distorsions. La revue visuelle constate une rotation de tête et une déformation croissante du visage.

[Portrait et vidéo WAN](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46551682713/artifacts/15441737412) · [Images DreamShaper](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46495387565/artifacts/15415381008)

## Portrait WAN Turbo — comparaison du 5 décembre 2026

Les deux essais ont été exécutés hors ligne successivement sur le même runner Linux ARM64. Même portrait NASA, même consigne, même graine 42, même modèle WAN Turbo Q4_0, quatre threads CPU, 256 × 448 et 17 images à 16 i/s. La deuxième exécution a pu bénéficier du cache disque de la première.

| Étapes de diffusion | Temps | Pic RSS | Images distinctes | SSIM moyen par rapport au portrait initial |
| --- | ---: | ---: | ---: | ---: |
| 1 | 114,01 s | 3,06 Gio | 17 | 0,5440 |
| 2 | 161,34 s | 3,06 Gio | 17 | 0,5442 |

La deuxième étape coûte **47,33 s supplémentaires (+41,5 %)** pour 1,0625 s de vidéo. L'écart entre les deux rendus est de 1,10 niveau de luminance sur 255 en moyenne, image par image. Les trois vignettes de chaque rendu montrent des déformations proches du visage et une rotation peu lisible. Le SSIM global aide à comparer les sorties et varie avec le mouvement de tête. Pour ce profil Turbo, cet essai justifie le réglage Rapide à une étape.

Les données du rendu historique de 5 s situent les raccords aux images 30 et 58 en numérotation commençant à 1. Les variations moyennes de luminance à ces raccords sont de 7,66 et 6,16 niveaux sur 255. Les autres transitions ont une médiane de 3,16 et un 95e centile de 9,34. La perte progressive de fidélité est aussi visible à l'intérieur des segments.

[Comparaison et fichiers de preuve](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47565799850/artifacts/15951754040)

## Relevé sur le Xiaomi 14T Pro

Dans **Réglages → Exporter les mesures**, l'application produit `KARMA-mesures.json` avec les 100 derniers relevés. Elle enregistre les durées, le RSS du processus échantillonné toutes les deux secondes, l'état thermique Android, la température de la batterie et les caractéristiques disponibles de la sortie. Les phases de génération vidéo et d'inférence native sont consignées séparément. La variation de charge en µAh est relevée si le capteur répond et que les relevés indiquent une session débranchée. Elle comprend la consommation de tout le téléphone. Les rapports contiennent chiffres et identifiants de tâche. Les photos, morceaux, textes et chemins de fichiers restent hors du rapport.

Les mesures physiques restent à faire sur le Xiaomi. Le scénario reproductible comprend un rendu WAN **Rapide, 5 s** en mode avion, un deuxième rendu identique pour observer l'effet de la chauffe, un export MP4 et un montage musical. Utiliser le même portrait autorisé et la même consigne lors des deux rendus. Laisser le téléphone débranché pendant l'essai de batterie. Un classement face à Runway exige le même média, une consigne comparable et une mesure de qualité définie avant l'essai.
