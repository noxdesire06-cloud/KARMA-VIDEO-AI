# KARMA VIDEO AI

## Mesures locales — APK ARM64 2.3.11.1

- [Rapport des mesures](docs/KARMA_MEASURES.md) et [APK signé](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47213172553/artifacts/15777569138).
- [Vérification Android 16 en mode avion](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47213172662) réussie. Analyse audio en 198 ms, clip musical de 4 s exporté en 2,419 s et assemblage WAN de 80 images en 2,184 s sur émulateur.
- **Réglages → Exporter les mesures** enregistre un rapport JSON. Les chiffres de génération réelle, de chauffe et d'autonomie sur le Xiaomi 14T Pro exigent un essai physique.

## Calage musical hors ligne — APK ARM64 2.2.8.1

- KARMA décode localement le morceau et détecte les accents d’intensité sur des fenêtres de 25 ms. Cette analyse s’applique aux morceaux de trois minutes maximum. Le storyboard rapproche les coupes des accents détectés et conserve les repères saisis manuellement.
- Le flipbook cale les images sur le morceau dès que des accents sont trouvés. Le mode à durée fixe reste accessible. L’ordre des images affiche les durées avant export, avec un recadrage des coupes sur la grille vidéo à 24 i/s.
- [Compilation Android](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47190882315) et [tests Kotlin et Java](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47190882351) réussis. APK signé, SHA-256 `8274b452342bb7f6be255db702b0d907c0999f855b066bd8f16f4043245d7649`. Huit bibliothèques ELF ARM64 alignées sur 16 Kio. [APK et empreinte](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47190882315/artifacts/15768477786).
- [Test Android 16 en mode avion réussi](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47190882244). Sur un WAV de test de quatre secondes, la coupe est affichée à 1,50 s et apparaît à l’image 36 sur 96 dans le MP4 H.264 carré 720 × 720, à 24 i/s. La première attaque du signal AAC décodé apparaît à environ 1,54 s, soit un écart d’environ une image. L’export WAN de test conserve 80 images assemblées à 16 i/s en 4,999 s. [Médias, rapports et captures de test](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47190882244/artifacts/15768169591).
- Le correctif conserve les repères enregistrés au retour du sélecteur d’images. L’APK porte l’identifiant `ai.karma.video.rhythmtest` et une signature de test, séparément de la version 2.1.4.1. Analyse des morceaux réels et performances sur le Xiaomi à mesurer. La qualité et la vitesse du moteur d’animation WAN restent celles de la version de référence.

## Validation de la branche runway-local-integration — 3 décembre 2026

Le workflow [47152542710](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47152542710) compilait les APK et vérifiait leur signature. Le paquet n'incluait pas `libsd_jni.so`, car le workflow omettait les commandes de construction des bibliothèques d'inférence. La branche rétablit les compilations WAN et Yue2, contrôle les ELF ARM64, publie l'APK et son SHA-256 et permet de tester l'ensemble hors ligne sur Android 16. La branche principale est préservée.

### Feuille de route

| Étape | Résultat et vérification |
| --- | --- |
| 1. Récupération et audit | Branche prioritaire, historique de compilation, branche `karma-consolidation-p0`, scripts Omni et archive KARMA Studio Clip Musical réutilisés. |
| 2. Architecture unifiée | Studio Compose, moteur existant Omni et montage Media3 dans le même paquet. |
| 3. Intelligence créative | Plan local à partir de paroles ou consignes. Treize contrôles couvrent les repères exacts, la durée et les variantes de pose. Analyse automatique du rythme et transcription à faire. |
| 4. Générateur d'images | Accès au moteur image d'Omni avec le prompt prérempli. Inférence sur le Xiaomi à vérifier. |
| 5. Storyboard intelligent | Repères, prompts par pose et contraintes de continuité. Sélection, aperçu et réordonnancement des images pour le montage. Génération automatique de toute la planche et verrouillage d'identité à faire. |
| 6. Moteur d'animation | WAN conservé. Les durées de 1 à 180 s séparent les images requises par le VAE et les images conservées dans le MP4. Les durées sont couvertes par les tests du planificateur. |
| 7. Optimisation vidéo | Découpage, validation des segments, invalidation des raccords dépendants et contrôle thermique conservés. Aucun gain de vitesse mesuré dans cette version. Interpolation et super-résolution à faire. |
| 8. Montage automatique | Montage local de séquences et flipbook avec bande-son via Media3. Le montage suit l'ordre choisi. Synchro automatique aux temps forts à faire. |
| 9. Interface et performances | Le parcours musical part de Créer et réutilise les écrans image et vidéo. L'export montage propose trois cadrages à 720p. Le natif WAN de référence reste à 256 × 448 et 16 i/s. |
| 10. Tests et livraison | APK ARM64 compilé, signé et testé sur émulateur Android 16. Premier rendu WAN et chauffe du Xiaomi à vérifier sur l'appareil physique. |

### Provenance et modèles

- Base [Omni Pocket Apache-2.0](https://github.com/Tiggy-Chan/omni-pocket/tree/b2caa7ca50dfa3f33827f05e2ba251285d36d576), stable-diffusion.cpp MIT et llama.cpp MIT, dépendances épinglées par cette révision. Notices de licence conservées.
- Dans **Modèles**, télécharger ou importer les trois fichiers WAN. Le manifeste contrôle les tailles et les SHA-256. Poids totaux de 5,915 Go hors APK et fichiers de travail. [WAN Turbo GGUF](https://huggingface.co/hum-ma/Wan2.2-TI2V-5B-Turbo-GGUF), [UMT5 GGUF](https://huggingface.co/city96/umt5-xxl-encoder-gguf), [autoencodeur](https://huggingface.co/lightx2v/Autoencoders). Les trois cartes déclarent Apache-2.0. Aucun poids n'est redistribué dans l'APK.
- L'archive musicale récupérée adapte le planificateur historique et la préparation Media3 à la branche WAN. La branche de consolidation conserve ses preuves Android 16, ses projets par scènes LTX et ses copies sources Godot, Animation Studio et MobileI2V. Le montage WAN de cette branche fonctionne sans fournisseur distant. LTX reste une piste en ligne séparée.
- KARMA-ANIMATION-STUDIO est visible via le connecteur GitHub mais son accès public renvoie 404. Karma2 et le dépôt Xiaomi répondent. La licence de réutilisation des exemples Laurent n'a pas été confirmée. MobileI2V reste écarté de l'APK pour les défauts de conditionnement et de décodage déjà documentés. Les autres moteurs n'ont pas fait l'objet d'une intégration sans benchmark compatible.
- Références fonctionnelles Runway [Gen-4.5](https://help.runwayml.com/hc/en-us/articles/46974685288467-Creating-with-Gen-4-5) et [Edit Studio](https://help.runwayml.com/hc/en-us/articles/51683104370451-Creating-with-Edit-Studio). La priorité de cette version est photo vers vidéo, préparation musicale et montage local. Le GIF natif, le 1080p, le remplacement d'arrière-plan, le video-to-video et la synchronisation labiale restent hors de l'APK validé.

### Preuves

- [Planificateur WAN](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47171575905) et [tests du storyboard et du comparateur](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47171575906) réussis. Vérifiés également en local avec Kotlin et Python. Pour 5 s, le moteur produit 29, 29 et 25 images. L'assembleur en garde 29, 28 et 23.
- [Rendu historique sur un portrait NASA](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46551682713/artifacts/15441737412) relu et contrôlé avec ffprobe et les empreintes des images. H.264, 5,000 s, 256 × 448, 16 i/s, 80 images distinctes. Les segments cumulent 435,71 s de calcul et le pic mesuré est de 3,06 Gio. Le visage tourne, puis se déforme visiblement. Mesure ARM64 Linux historique, sans mesure correspondante sur Android ou le Xiaomi.
- [Images DreamShaper 8 LCM Q4_0](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46495387565/artifacts/15415381008) téléchargées, PNG et empreintes vérifiés. Deux résultats historiques distincts sur ARM64 Linux hors ligne, CPU quatre threads, CFG 2.0. 384 × 384 à 4 étapes en 64,49 s et 2,42 Gio. 512 × 512 à 8 étapes en 245,14 s et 3,14 Gio. [GGUF DreamShaper](https://huggingface.co/haven-ai-companion/dreamshaper8-lcm-gguf/tree/56ac67e016b599c1eaf5be04e68980ff6bbdfa32) sous CreativeML Open RAIL-M. Option d'import de modèle et validation Android à distinguer du benchmark ARM64 Linux.
- [Compilation et tests unitaires Android réussis](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47171575981) pour le commit `77df0bf`. [APK ARM64 2.1.4.1 et fichier SHA-256](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47171575981/artifacts/15758744799). L'APK de 115 028 302 octets porte l'identité `ai.karma.video.localtest`. Empreinte SHA-256 `cee056f73bfdb36a6918029726d6d16554df02c92f19c52b8e86535a31bd1ec8`. Signature Android v2, archive, manifeste WAN et huit bibliothèques ELF ARM64 alignées sur 16 Kio vérifiés indépendamment.
- [Validation Android 16 réussie en mode avion](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47179848451) sur cet APK. Installation, ouverture, import du portrait NASA, export H.264 et vérification de 80 images distinctes assemblées à 16 i/s en 4,999 s à partir de segments VP8 de test. Flipbook de deux images distinctes en H.264 720 × 720, 24 i/s, 2,000 s, avec la piste AAC issue de la source audio importée. Fréquence retrouvée de 659,99 Hz pour un signal source de 660 Hz. [Captures, rapports et vidéos de test](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/47179848451/artifacts/15763270900). Les essais précédents ont identifié un blocage des miroirs APT et des différences de navigation du sélecteur de fichiers, corrigés dans le workflow et le script de test. Les séquences Android de ce test proviennent de médias de test. Le rendu WAN réel est la mesure Linux ARM64 historique ci-dessus.

- Les tests Godot réassemblés à partir des copies conservées passent en mode headless pour la trajectoire de poses et les mouvements d'un personnage articulé. Aucun rendu Android Godot n'a été intégré à cet APK.

### Installation et signature

Extraire l'artefact GitHub et ouvrir l'APK sur Android. Si la clé de signature d'origine est absente, l'APK est installé comme application distincte `ai.karma.video.localtest`. Conserver l'application existante. Les projets et les modèles stockés dans les données privées de l'ancienne application ne sont pas repris automatiquement. Une identité pérenne pour cette application de test requiert une clé dédiée stockée dans les secrets du dépôt. Aucune clé privée n'est distribuée.

## État historique de v2.0.17.1

- **Dernière version valide** — APK ARM64 v2.0.17.1 compilé, signature APK vérifiée et test Android 15 en mode avion réussi. Dernier essai réussi sur Xiaomi 14T Pro documenté : v2.0.12.1, cinq images.
- **Dernier commit de l’APK** — [e836b64](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/commit/e836b64e4e7a67ab72e3da607be9b7625a46333a).
- **Erreur actuelle** — Mise à jour par-dessus l’ancienne installation non validée. Déclenchement d’une vidéo de 5 s sur le Xiaomi non validé.
- **Cause identifiée** — Le pipeline a signé l’APK avec un certificat de test temporaire, faute de clé d’origine. Le premier smoke test avait choisi le dossier Images dans le sélecteur Android ; le second a correctement ouvert Download.
- **Corrections réalisées** — Parcours Android local 5 s par défaut, réglages vidéo repliés. Reprise avec validation des segments VP8 et invalidation des raccords dépendants. [Correctif du test](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/commit/59e374bed48984e5d80a84ef96c4af587ad780d7).
- **Tests réussis** — [Tests unitaires, APK et SHA-256](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46548849079). [Émulateur en mode avion](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46550388700) : installation, import photo, export H.264, validation et assemblage vérifiés sur des segments préparés, 80 images, 4,999 s. [Inférence réelle ARM64 antérieure](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46479312088/artifacts/15408360563) : 5,000 s, 80 images distinctes, 256 × 448, 16 i/s, 435 s de calcul, 3,06 Gio de RSS en pic.
- **Tests échoués** — [Première passe de l’émulateur](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46549621556) : navigation du sélecteur Android. Corrigée sur la deuxième passe, avec le même APK.
- **Prochaine action indispensable** — Retrouver la clé de signature d’origine pour installer la mise à jour par-dessus l’ancienne application et mesurer le rendu de 5 s sur le Xiaomi.
- **Dernier APK** — [KARMA-VIDEO-AI-v2.0.17.1](https://github.com/noxdesire06-cloud/KARMA-VIDEO-AI/actions/runs/46548849079/artifacts/15440591789). SHA-256 : `f3f11bd72eb53843e5e983792455c1208fc9859fa9e02dcfc2feaea33c0a5afa`.
