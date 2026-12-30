# Tableau des moteurs — état honnête (2026-12-30)

| Moteur | Rôle | Statut | Coût | Preuve / note |
|---|---|---|---|---|
| MiniMax H3 (LoreMotion) | vidéo dialogue/personnage | assisté | 0 € | Gratuit illimité vérifié, 1 pub/rendu, sans filigrane, commercial autorisé, clips 48 h. Pas d'API : mode assisté. |
| LTX-Video 2.5 (LoreMotion) | vidéo mouvement/action | assisté | 0 € | Idem. |
| FFmpeg local | montage/export | **vérifié** | 0 € | Assemblage réel testé cette passe (31,68 s, 540×960, H.264+AAC). |
| FFprobe + frames | QC | **vérifié** | 0 € | Mesures réelles, refus image quasi-fixe testé. |
| Templates locaux FR | histoire/prompts | **vérifié** | 0 € | Tests automatisés verts. |
| LTX Continue | continuité | non vérifié | inconnu | Existence non confirmée. Bloqué. |
| Modèles premium LoreMotion | vidéo | **bloqué payant** | crédits | Interdits zero cost, blocage dur dans le code. |
| WAN local (KARMA-VIDEO-AI) | vidéo locale | non vérifié ici | 0 € | Prouvé dans le dépôt (5 s, 256×448, 435 s de calcul), non retesté. |
| Agnès Flash | vidéo distante | bloqué | inconnu | Catalogue OK, prix du compte non confirmé. |
| Grok / DeepSeek / ChatGPT / Gemini | image/texte | non vérifiés | inconnu | Quotas à préserver, jamais appelés automatiquement. |
| HappyOne / Google Flow / Kaggle / Colab / HF / OpenToonz | divers | non vérifiés | inconnu | Listés, jamais déclarés connectés sans test. |
| MediaPipe / OpenCV | QC mouvement | non vérifiés | 0 € | Non installés ; QC V2 = FFmpeg. |
| Suno | audio uniquement | manuel | — | Par Eric-James ; récupération « I have a dream » en attente. |

## MiniMax H3 vs LTX 2.5 — comparatif honnête

À partir des caractéristiques vérifiées le 2026-12-30 (mêmes conditions
gratuites pour les deux) : MiniMax H3 est le choix par défaut pour les
scènes de **dialogue, chant et personnage** (fidélité, lip-sync), LTX 2.5
pour les scènes de **mouvement et d'action**. C'est le réglage initial de
l'orchestrateur. Le comparatif terrain (même image, même prompt, mesures QC
des deux rendus) attend le premier rendu assisté sur « I have a dream » :
aucun chiffre de qualité n'est inventé avant ce test.
