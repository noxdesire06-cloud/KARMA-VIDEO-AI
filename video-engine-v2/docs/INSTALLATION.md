# Installation — KARMA VIDEO ENGINE V2

## Android (Xiaomi 14T Pro)

1. L'APK se compile via GitHub Actions (workflow `video-engine-v2.yml`) :
   onglet Actions du dépôt KARMA-VIDEO-AI → artefact
   `karma-video-engine-v2-apk` → télécharger `app-debug.apk`.
   Pas de Java sur le poste de développement : compilation CI uniquement,
   c'est dit honnêtement.
2. Sur le téléphone : ouvrir l'APK, autoriser l'installation depuis cette
   source si Android le demande. L'app s'installe **à côté** de l'ancienne
   KARMA-VIDEO-AI (identifiant différent), sans l'écraser.
3. Aucun compte requis dans l'app. Pour animer : compte gratuit LoreMotion
   (https://loremotion.com/generate/), déjà créé par Eric-James.

## PC Windows 10

1. Installer Python 3 (python.org, cocher « Add to PATH ») et FFmpeg
   (ffmpeg.org), vérifier dans un terminal : `python --version`,
   `ffmpeg -version`.
2. Double-cliquer `lancer-karma-video.bat moteurs` pour vérifier.
3. Créer un pack : `lancer-karma-video.bat nouveau --idee "..." --type clip-musical`
4. Suivre `LISEZ-MOI.txt` du pack, placer les clips rendus dans `clips/`,
   puis : `lancer-karma-video.bat montage --clips clips/scene-01.mp4 ... --audio chanson.mp3 --sortie final.mp4`

## Linux

Identique avec `python3 -m karma_video ...` depuis `core/`.
