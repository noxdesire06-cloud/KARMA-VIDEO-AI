import sqlite3
from contextlib import closing

STAGES=("audit","memory","director","watch","architecture","coding","resources","testing","repair","maintenance","delivery","multiproject")

class Supervisor:
    def __init__(self,path):
        self.path=str(path)
        with closing(sqlite3.connect(self.path)) as db, db:
            db.execute("CREATE TABLE IF NOT EXISTS factory_progress (project TEXT PRIMARY KEY, stage INTEGER NOT NULL DEFAULT 0)")
            db.execute("CREATE TABLE IF NOT EXISTS factory_evidence (project TEXT, stage INTEGER, evidence TEXT NOT NULL, PRIMARY KEY(project,stage))")
    def next_instruction(self,project):
        with closing(sqlite3.connect(self.path)) as db, db:
            db.execute("INSERT OR IGNORE INTO factory_progress(project) VALUES (?)",(project,))
            stage=db.execute("SELECT stage FROM factory_progress WHERE project=?",(project,)).fetchone()[0]
        if stage==len(STAGES): return None
        return {"stage":stage+1,"name":STAGES[stage],"instruction":"Execute "+STAGES[stage]+"; test and submit verified evidence before advancing."}
    def advance(self,project,stage,evidence,verify):
        if not 1<=stage<=len(STAGES) or not evidence or not verify(stage,evidence):
            return False
        with closing(sqlite3.connect(self.path)) as db, db:
            db.execute("BEGIN IMMEDIATE")
            changed=db.execute("UPDATE factory_progress SET stage=stage+1 WHERE project=? AND stage=?",(project,stage-1)).rowcount
            if changed!=1:return False
            db.execute("INSERT INTO factory_evidence VALUES (?,?,?)",(project,stage,evidence))
            return True
