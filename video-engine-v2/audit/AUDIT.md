# Audit KARMA-VIDEO-AI — 2026-12-30 (lecture seule)

Dépôt cible choisi par Eric-James : `noxdesire06-cloud/KARMA-VIDEO-AI` (public).
Le dépôt `KARMA-WORK-AI` et son issue n°4 n'existent pas (404 vérifié).
Audit fait sur un clone local, en lecture seule : aucun code du dépôt exécuté,
compilé ou copié dans le livrable V2.

## Ce qui existe déjà (à conserver, ne pas refaire)

- **APK Android ARM64 v2.0.17.1** compilé, signature vérifiée, test Android 15
  mode avion réussi ; dernier essai Xiaomi 14T Pro documenté : v2.0.12.1.
  Inférence locale réelle prouvée : vidéo 5,000 s, 80 images distinctes,
  256×448, 16 i/s (435 s de calcul, 3,06 Gio RSS) — moteur WAN local.
- **KARMA ONE STUDIO web** (`docs/web/`) : import, storyboard, export JSON,
  montage local (ordre des plans, bande-son avec décalage, export MP4 H.264
  720p 9:16 / 16:9 / 1:1, 24 i/s), tests Chrome 393 px hors ligne réussis.
- **Relais Agnès** (`server/agnes-worker.mjs`) : catalogue authentifié OK
  (`available:true`, Flash 720p), garde zero-cost prévue
  (`AGNES_BILLING_GUARD`), **aucun rendu distant lancé** : prix du compte
  non confirmé, donc bloqué à juste titre par la règle zero cost.
- `native-ui/` (KarmaStudio.kt, WanSequence.kt + tests), `app/`, `patches/`,
  `scripts/` dont un test d'acceptation Agnès avec QC FFmpeg.
- État honnête et détaillé dans `KARMA_STATE.md` et `docs/KARMA_ONE_STATE.md`.

## Ce qui bloque

1. **Signature APK** : certificat de test temporaire, clé d'origine introuvable
   → mise à jour par-dessus l'ancienne installation non validée.
2. **Rendu 5 s sur le Xiaomi** non mesuré (l'inférence locale est lente :
   435 s pour 5 s de vidéo en émulateur/CI).
3. **Agnès** : tarif du compte non confirmé → aucun rendu, correctement bloqué.
4. **GitHub Pages** : 404, activation par un administrateur requise.
5. Aucune intégration LoreMotion, pas d'orchestrateur multi-moteurs,
   pas de base d'apprentissage, pas de pipeline prompt → MP4 complet.

## Ce que la V2 ajoute (sans toucher à l'existant)

Dans un sous-dossier `video-engine-v2/` du dépôt, sur main (branche dédiée refusée : 403 intégration) :
core Python zéro dépendance (orchestrateur moteurs honnête, KARMA VIDEO
INTELLIGENCE SQLite, pipeline prompt → pack LoreMotion assisté → QC réel →
montage FFmpeg → MP4), app Android Kotlin zéro dépendance (patron KARMA
CYBER), tests automatisés, doc FR. L'existant (app/, native-ui/, docs/web/,
server/) n'est ni modifié ni remplacé : la V2 le complète, notamment le
montage web et le moteur local WAN restent des briques réutilisables.

## LoreMotion (vérifié 2026-12-30)

LTX-Video 2.5 et MiniMax H3 gratuits illimités avec compte gratuit, une
publicité par rendu, sans filigrane, usage commercial autorisé, clips gardés
48 h. Aucune API publique documentée. LTX Continue non confirmé.
→ Route légale : **mode assisté** (préparer, ouvrir, importer, assembler).
Modèles premium à crédits (Veo/Grok/Kling…) : bloqués par le zero cost.
