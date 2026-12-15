import sqlite3
import time

class Ledger:
    def __init__(self,path):
        self.path=str(path)
        with sqlite3.connect(self.path) as db:
            db.execute("CREATE TABLE IF NOT EXISTS quota (provider TEXT PRIMARY KEY, remaining INTEGER NOT NULL CHECK(remaining>=0), expires REAL NOT NULL)")
            db.execute("CREATE TABLE IF NOT EXISTS reservation (job TEXT PRIMARY KEY, provider TEXT NOT NULL, units INTEGER NOT NULL, created REAL NOT NULL)")
    def configure(self,provider,remaining,expires):
        if type(remaining) is not int or remaining<0 or expires<=time.time():
            raise ValueError("Invalid verified quota")
        with sqlite3.connect(self.path) as db:
            db.execute("BEGIN IMMEDIATE")
            if db.execute("SELECT 1 FROM reservation WHERE provider=?",(provider,)).fetchone():
                raise RuntimeError("Outstanding reservations must be reconciled")
            db.execute("INSERT OR REPLACE INTO quota VALUES (?,?,?)",(provider,remaining,expires))
    def reserve(self,provider,job,units):
        if type(units) is not int or units<=0 or not job:
            raise ValueError("Invalid reservation")
        with sqlite3.connect(self.path) as db:
            db.execute("BEGIN IMMEDIATE")
            if db.execute("SELECT 1 FROM reservation WHERE job=?",(job,)).fetchone():
                return False
            changed=db.execute("UPDATE quota SET remaining=remaining-? WHERE provider=? AND remaining>=? AND expires>?",(units,provider,units,time.time())).rowcount
            if changed!=1:
                return False
            db.execute("INSERT INTO reservation VALUES (?,?,?,?)",(job,provider,units,time.time()))
            return True
    def settle(self,job):
        # Conservative: never refund ambiguous requests automatically.
        with sqlite3.connect(self.path) as db:
            db.execute("DELETE FROM reservation WHERE job=?",(job,))
