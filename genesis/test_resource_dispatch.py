import unittest,tempfile,time
from pathlib import Path
from resource_router import Resource
from resource_ledger import Ledger
from resource_dispatch import dispatch,Unavailable

class DispatchTests(unittest.TestCase):
    def test_fallback(self):
        with tempfile.TemporaryDirectory() as d:
            ledger=Ledger(Path(d)/"q.db")
            resources=[Resource(n,True,frozenset({"draw"}),.9,t,100,2,0,True,True) for n,t in [("a",1),("b",2)]]
            for r in resources: ledger.configure(r.name,2,time.time()+60)
            calls=[]
            def fail(job):
                calls.append("a")
                raise Unavailable("busy")
            def ok(job):
                calls.append("b")
                return "valid"
            result=dispatch(dict(id="one",capability="draw",min_quality=.8,units=1),resources,{"a":fail,"b":ok},ledger,lambda r,j:r=="valid",available_ram=200)
            self.assertEqual(result["provider"],"b")
            self.assertEqual(calls,["a","b"])
    def test_private_never_remote(self):
        with tempfile.TemporaryDirectory() as d:
            ledger=Ledger(Path(d)/"q.db")
            r=Resource("remote",False,frozenset({"draw"}),1,1,0,2,0,True,True)
            ledger.configure(r.name,2,time.time()+60)
            with self.assertRaises(Unavailable):
                dispatch(dict(id="private",capability="draw",min_quality=.8,units=1,sensitive=True),[r],{"remote":lambda j:self.fail("private data sent")},ledger,lambda r,j:True,available_ram=200,external_allowed=True)
