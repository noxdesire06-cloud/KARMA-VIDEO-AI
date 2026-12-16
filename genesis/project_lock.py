import sqlite3
import uuid
from contextlib import closing, contextmanager

class ProjectBusy(RuntimeError):
    pass

@contextmanager
def project_lock(path, project):
    token = uuid.uuid4().hex
    with closing(sqlite3.connect(str(path), timeout=5)) as db, db:
        db.execute('CREATE TABLE IF NOT EXISTS project_locks (project TEXT PRIMARY KEY, owner TEXT NOT NULL, created_at TEXT DEFAULT CURRENT_TIMESTAMP)')
        acquired = db.execute('INSERT OR IGNORE INTO project_locks(project,owner) VALUES (?,?)', (project,token)).rowcount
        if acquired != 1:
            raise ProjectBusy(project)
    try:
        yield token
    finally:
        with closing(sqlite3.connect(str(path), timeout=5)) as db, db:
            db.execute('DELETE FROM project_locks WHERE project=? AND owner=?', (project,token))

# A crashed process leaves its lock intact. Recovery requires independent
# confirmation that the old executor has stopped before clearing the lock.


def recover_stopped_lock(path, project, owner, confirm_stopped):
    """Remove only the observed owner after independent stop confirmation."""
    if not owner or not confirm_stopped(project, owner):
        return False
    with closing(sqlite3.connect(str(path), timeout=5)) as db, db:
        return db.execute('DELETE FROM project_locks WHERE project=? AND owner=?', (project, owner)).rowcount == 1
