"""CLI KARMA VIDEO ENGINE V2 — PC Windows 10 / Linux, zéro dépendance.

Exemples :
  python -m karma_video moteurs
  python -m karma_video nouveau --idee "Un bourdon chanteur voyage" \
      --type clip-musical --style 2d-traditionnelle --duree 30 --format vertical
  python -m karma_video qc chemin/clip.mp4
  python -m karma_video montage --clips a.mp4 b.mp4 --audio chanson.mp3 \
      --sortie final.mp4 --format vertical
  python -m karma_video stats
"""
import argparse
import json
from pathlib import Path

from . import engines, pipeline, qc
from .intelligence import Intelligence

DB_DEFAUT = Path.home() / ".karma-video-engine" / "intelligence.sqlite3"


def main(argv=None) -> int:
    p = argparse.ArgumentParser(prog="karma_video",
                                description="KARMA VIDEO ENGINE V2 (zero cost)")
    p.add_argument("--db", default=str(DB_DEFAUT))
    sous = p.add_subparsers(dest="cmd", required=True)
    sous.add_parser("moteurs", help="Tableau honnête des moteurs")
    n = sous.add_parser("nouveau", help="Histoire + pack LoreMotion assisté")
    n.add_argument("--idee", required=True)
    n.add_argument("--type", choices=["dessin-anime", "clip-musical"],
                   default="dessin-anime")
    n.add_argument("--style", choices=sorted(pipeline.STYLES),
                   default="2d-traditionnelle")
    n.add_argument("--duree", type=int, default=30)
    n.add_argument("--format", choices=["vertical", "horizontal"],
                   default="vertical")
    n.add_argument("--personnages", nargs="*", default=None)
    n.add_argument("--dossier", default=None)
    q = sous.add_parser("qc", help="Contrôle qualité réel d'un MP4")
    q.add_argument("fichier")
    q.add_argument("--sans-audio", action="store_true")
    m = sous.add_parser("montage", help="Assembler des clips en MP4")
    m.add_argument("--clips", nargs="+", required=True)
    m.add_argument("--audio", default=None)
    m.add_argument("--sortie", required=True)
    m.add_argument("--format", choices=["vertical", "horizontal"],
                   default="vertical")
    m.add_argument("--duree-max", type=float, default=None)
    sous.add_parser("stats", help="Statistiques KARMA VIDEO INTELLIGENCE")
    r = sous.add_parser("reprendre", help="Reprendre une production interrompue")
    r.add_argument("nom")
    args = p.parse_args(argv)
    intel = Intelligence(args.db)

    if args.cmd == "moteurs":
        for e in engines.tableau():
            cout = "inconnu" if e["cout_eur"] is None else f"{e['cout_eur']} €"
            print(f"[{e['statut']}] {e['nom']} — rôle {e['role']}, coût {cout}, "
                  f"utilisable={e['utilisable']}")
            if e["note"]:
                print(f"    {e['note']}")
    elif args.cmd == "nouveau":
        histoire = pipeline.creer_histoire(args.idee, args.type, args.style,
                                           args.duree, args.personnages)
        dossier = args.dossier or f"productions/{pipeline.slug(args.idee)}"
        manifeste = pipeline.preparer_pack(histoire, args.format, dossier, intel)
        intel.sauver_production(manifeste["production"], "pack_pret",
                                {"histoire": histoire, "dossier": dossier})
        print(f"Pack prêt : {dossier} ({len(manifeste['scenes'])} scènes)")
        print("Ouvrir https://loremotion.com/generate/ et suivre LISEZ-MOI.txt")
    elif args.cmd == "qc":
        mesures = qc.controler(args.fichier, exiger_audio=not args.sans_audio)
        print(json.dumps(mesures, ensure_ascii=False, indent=2))
        return 0 if mesures["verdict"] == "accepte" else 2
    elif args.cmd == "montage":
        infos = pipeline.montage(args.clips, args.sortie, args.format,
                                 args.audio, args.duree_max)
        mesures = qc.controler(args.sortie)
        intel.enregistrer(Path(args.sortie).stem, "montage", "montage",
                          "ffmpeg-local", "", mesures["verdict"],
                          mesures["score"], mesures,
                          "; ".join(mesures["refus"]))
        print(json.dumps({**infos, "qc": mesures}, ensure_ascii=False, indent=2))
        return 0 if mesures["verdict"] == "accepte" else 2
    elif args.cmd == "stats":
        print(json.dumps(intel.statistiques(), ensure_ascii=False, indent=2))
    elif args.cmd == "reprendre":
        prod = intel.reprendre(args.nom)
        print(json.dumps(prod, ensure_ascii=False, indent=2) if prod
              else f"Aucune production nommée {args.nom}.")
        return 0 if prod else 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
