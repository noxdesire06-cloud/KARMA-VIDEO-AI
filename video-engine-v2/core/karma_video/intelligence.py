"""KARMA VIDEO INTELLIGENCE — mémoire persistante SQLite.

Enregistre chaque génération (moteur, type de scène, prompt, mesures QC,
erreurs, quotas observés), apprend le meilleur moteur par type de scène à
partir des scores RÉELS enregistrés, gère la reprise de production
interrompue et le retour à la dernière configuration stable.
Aucune statistique inventée : sans données, les réponses le disent.
"""
import json
import sqlite3
import time
from pathlib import Path

SCHEMA = """
CREATE TABLE IF NOT EXISTS generations(
  id INTEGER PRIMARY KEY, ts REAL, production TEXT, scene TEXT,
  type_scene TEXT, moteur TEXT, prompt TEXT, statut TEXT,
  score REAL, mesures TEXT, erreur TEXT);
CREATE TABLE IF NOT EXISTS quotas(
  id INTEGER PRIMARY KEY, ts REAL, moteur TEXT, observation TEXT);
CREATE TABLE IF NOT EXISTS productions(
  nom TEXT PRIMARY KEY, ts REAL, etat TEXT, donnees TEXT);
CREATE TABLE IF NOT EXISTS configs(
  id INTEGER PRIMARY KEY, ts REAL, nom TEXT, donnees TEXT, stable INTEGER);
"""


class Intelligence:
    def __init__(self, chemin: str | Path):
        self.chemin = str(chemin)
        Path(self.chemin).parent.mkdir(parents=True, exist_ok=True)
        self.db = sqlite3.connect(self.chemin)
        self.db.executescript(SCHEMA)
        self.db.commit()

    def fermer(self):
        self.db.close()

    # --- générations -----------------------------------------------------
    def enregistrer(self, production, scene, type_scene, moteur, prompt,
                    statut, score=None, mesures=None, erreur=""):
        self.db.execute(
            "INSERT INTO generations(ts,production,scene,type_scene,moteur,"
            "prompt,statut,score,mesures,erreur) VALUES(?,?,?,?,?,?,?,?,?,?)",
            (time.time(), production, scene, type_scene, moteur, prompt,
             statut, score, json.dumps(mesures or {}), erreur))
        self.db.commit()

    def scores_par_moteur(self, type_scene: str | None = None) -> dict:
        q = ("SELECT moteur, AVG(score), COUNT(*) FROM generations "
             "WHERE score IS NOT NULL")
        args = []
        if type_scene:
            q += " AND type_scene=?"
            args.append(type_scene)
        q += " GROUP BY moteur"
        return {m: {"score_moyen": round(s, 3), "n": n}
                for m, s, n in self.db.execute(q, args)}

    def meilleur_moteur(self, type_scene: str) -> dict | None:
        scores = self.scores_par_moteur(type_scene)
        if not scores:
            return None  # pas de données : on ne prétend rien
        moteur, infos = max(scores.items(), key=lambda kv: kv[1]["score_moyen"])
        return {"moteur": moteur, **infos}

    def prompts_performants(self, limite: int = 5) -> list[dict]:
        rows = self.db.execute(
            "SELECT prompt, moteur, score FROM generations WHERE score IS NOT NULL "
            "ORDER BY score DESC LIMIT ?", (limite,))
        return [{"prompt": p, "moteur": m, "score": s} for p, m, s in rows]

    def erreurs_recentes(self, limite: int = 10) -> list[dict]:
        rows = self.db.execute(
            "SELECT production, scene, moteur, erreur FROM generations "
            "WHERE erreur != '' ORDER BY ts DESC LIMIT ?", (limite,))
        return [{"production": p, "scene": s, "moteur": m, "erreur": e}
                for p, s, m, e in rows]

    # --- quotas observés (jamais inventés) -------------------------------
    def observer_quota(self, moteur: str, observation: str):
        self.db.execute("INSERT INTO quotas(ts,moteur,observation) VALUES(?,?,?)",
                        (time.time(), moteur, observation))
        self.db.commit()

    def quotas(self) -> list[dict]:
        return [{"moteur": m, "observation": o} for m, o in self.db.execute(
            "SELECT moteur, observation FROM quotas ORDER BY ts DESC LIMIT 20")]

    # --- productions : reprise après interruption ------------------------
    def sauver_production(self, nom: str, etat: str, donnees: dict):
        self.db.execute(
            "INSERT INTO productions(nom,ts,etat,donnees) VALUES(?,?,?,?) "
            "ON CONFLICT(nom) DO UPDATE SET ts=excluded.ts, etat=excluded.etat, "
            "donnees=excluded.donnees",
            (nom, time.time(), etat, json.dumps(donnees)))
        self.db.commit()

    def reprendre(self, nom: str) -> dict | None:
        row = self.db.execute(
            "SELECT etat, donnees FROM productions WHERE nom=?", (nom,)).fetchone()
        if not row:
            return None
        return {"etat": row[0], "donnees": json.loads(row[1])}

    def productions_en_cours(self) -> list[dict]:
        return [{"nom": n, "etat": e} for n, e in self.db.execute(
            "SELECT nom, etat FROM productions WHERE etat != 'termine' ORDER BY ts DESC")]

    # --- configurations : retour à la dernière stable --------------------
    def sauver_config(self, nom: str, donnees: dict, stable: bool = False):
        self.db.execute("INSERT INTO configs(ts,nom,donnees,stable) VALUES(?,?,?,?)",
                        (time.time(), nom, json.dumps(donnees), 1 if stable else 0))
        self.db.commit()

    def config_stable(self) -> dict | None:
        row = self.db.execute(
            "SELECT nom, donnees FROM configs WHERE stable=1 ORDER BY ts DESC "
            "LIMIT 1").fetchone()
        if not row:
            return None
        return {"nom": row[0], "donnees": json.loads(row[1])}

    def statistiques(self) -> dict:
        total = self.db.execute("SELECT COUNT(*) FROM generations").fetchone()[0]
        ok = self.db.execute(
            "SELECT COUNT(*) FROM generations WHERE statut='ok'").fetchone()[0]
        return {"generations": total, "reussies": ok,
                "scores_par_moteur": self.scores_par_moteur(),
                "quotas_observes": self.quotas(),
                "productions_en_cours": self.productions_en_cours()}
