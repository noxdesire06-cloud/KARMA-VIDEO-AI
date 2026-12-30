# Récupération après erreur

- **Production interrompue** : chaque production est sauvée en SQLite.
  `python -m karma_video reprendre <nom>` réaffiche son état et ses données ;
  le pack sur disque (prompts, réglages, clips déjà téléchargés) reste valide.
- **Clip refusé au QC** : le refus est motivé (résolution, durée, image
  quasi-fixe, audio absent). Régénérer la scène dans LoreMotion avec le même
  prompt, ou renforcer le mouvement dans le prompt, puis réimporter.
  Ne jamais forcer un clip quasi-fixe dans le montage.
- **Clip LoreMotion expiré** (gardés 48 h) : relancer le rendu de la scène
  concernée ; les prompts sont conservés dans le pack.
- **Moteur gratuit indisponible / saturé** : basculer la scène sur l'autre
  moteur gratuit confirmé (MiniMax H3 ↔ LTX 2.5). Ne jamais basculer vers un
  modèle à crédits : l'orchestrateur le bloque, c'est voulu.
- **Configuration dégradée** : KARMA VIDEO INTELLIGENCE conserve la dernière
  configuration stable (`config_stable()`) ; y revenir plutôt que d'empiler
  des réglages non testés.
- **APK qui ne s'installe pas par-dessus l'ancien** : la V2 a un identifiant
  différent, elle s'installe à côté. Le problème de signature de l'ancienne
  app KARMA-VIDEO-AI reste ouvert (clé d'origine à retrouver).
- **Base SQLite corrompue** : la renommer, elle sera recréée vide ; les packs
  et MP4 sur disque ne sont pas perdus, seules les statistiques repartent à zéro.
