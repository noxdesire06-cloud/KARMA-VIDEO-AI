import unittest, tempfile, time
from pathlib import Path
from concurrent.futures import ThreadPoolExecutor
from resource_ledger import Ledger

class LedgerTests(unittest.TestCase):
    def test_atomic_and_persistent(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/"quota.db"
            ledger=Ledger(p)
            ledger.configure("provider",5,time.time()+60)
            with ThreadPoolExecutor(max_workers=8) as pool:
                results=list(pool.map(lambda i: Ledger(p).reserve("provider",str(i),1),range(20)))
            self.assertEqual(sum(results),5)
            self.assertFalse(Ledger(p).reserve("provider","extra",1))
    def test_unknown_and_duplicate(self):
        with tempfile.TemporaryDirectory() as d:
            ledger=Ledger(Path(d)/"quota.db")
            self.assertFalse(ledger.reserve("unknown","job",1))
            ledger.configure("provider",2,time.time()+60)
            self.assertTrue(ledger.reserve("provider","job",1))
            self.assertFalse(ledger.reserve("provider","job",1))
            with self.assertRaises(RuntimeError):
                ledger.configure("provider",2,time.time()+60)
            ledger.settle("job")
            self.assertTrue(ledger.reserve("provider","other",1))
            self.assertFalse(ledger.reserve("provider","extra",1))
