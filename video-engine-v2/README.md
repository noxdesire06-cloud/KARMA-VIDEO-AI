# KARMA VIDEO ENGINE V2

Transformer un simple prompt en dessin animé ou clip musical, **zero cost** :
aucune API payante, aucun abonnement, aucun contournement de publicité ou
de CAPTCHA, aucun moteur déclaré connecté sans test réel.

## Comment ça marche, honnêtement

1. **L'app / le core préparent tout** : histoire, découpage en scènes, fiches
   personnages, prompts vidéo optimisés (mouvement réel, continuité,
   négatifs anti-défauts), choix du moteur gratuit adapté à chaque scène.
2. **L'animation se rend dans LoreMotion** (https://loremotion.com/generate/) :
   MiniMax H3 et LTX-Video 2.5 y sont gratuits illimités avec un compte
   gratuit, une publicité par rendu, sans filigrane, usage commercial
   autorisé, clips gardés 48 h (vérifié le 2026-12-30). Il n'existe pas
   d'API publique : c'est un **mode assisté**, pas une fausse automatisation.
   Les modèles premium à crédits sont **bloqués** par l'orchestrateur.
3. **Les clips téléchargés sont importés**, contrôlés (QC réel FFprobe/FFmpeg :
   résolution, durée, audio, détection d'image quasi-fixe), puis assemblés
   en MP4 vertical ou horizontal avec la musique synchronisée.
4. **KARMA VIDEO INTELLIGENCE** (SQLite) mémorise chaque génération, ses
   mesures et ses erreurs, apprend le meilleur moteur par type de scène à
   partir des scores réels, et permet de reprendre une production interrompue.
5. **Publication préparée, jamais automatique** : titre, description,
   hashtags ; Eric-James valide avant tout envoi.

## Contenu

- `core/` — moteur Python zéro dépendance (PC Windows 10 / Linux) + tests.
- `android/` — app Kotlin zéro dépendance (Xiaomi 14T Pro), patron KARMA CYBER.
- `audit/` — audit du dépôt KARMA-VIDEO-AI existant (conservé, complété).
- `docs/` — installation, récupération après erreur, tableau des moteurs,
  rapport de tests.
- `livrables/pack-i-have-a-dream/` — premier test réel préparé sur le titre
  « I have a dream » (KarManoX), en attente de l'audio Suno.

## Démarrage rapide PC

```bat
lancer-karma-video.bat moteurs
lancer-karma-video.bat nouveau --idee "Un chanteur voyage en chantant" --type clip-musical --duree 30
```

Linux : `cd core && python3 -m karma_video moteurs`

## Limites réelles

- Pas d'API LoreMotion : le rendu demande un geste humain par scène
  (coller le prompt, regarder la pub du modèle gratuit, télécharger).
- LTX Continue non confirmé ; HappyOne, Google Flow, Kaggle, Colab,
  Hugging Face, OpenToonz non vérifiés — listés, jamais déclarés connectés.
- Le lip-sync fin dépend du moteur de rendu (MiniMax H3 recommandé pour les
  scènes de dialogue/chant) ; le QC mesure le mouvement et la synchro
  globale, pas la qualité artistique — l'œil d'Eric-James reste le juge.
