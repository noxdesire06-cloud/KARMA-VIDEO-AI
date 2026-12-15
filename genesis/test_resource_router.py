import unittest
from dataclasses import replace
from resource_router import Resource, choose

class RouterTests(unittest.TestCase):
    def setUp(self):
        self.local=Resource("local",True,frozenset({"draw"}),.9,10,100,100,0,True,True)
        self.remote=replace(self.local,name="remote",local=False,seconds=8)
    def pick(self,*resources,**kw):
        return choose(resources,"draw",**dict(min_quality=.8,available_ram=200,external_allowed=True,**kw))
    def test_local_preference(self):
        self.assertEqual(self.pick(self.local,self.remote),self.local)
    def test_fast_remote(self):
        r=replace(self.remote,seconds=1)
        self.assertEqual(self.pick(self.local,r),r)
    def test_privacy(self):
        self.assertIsNone(self.pick(self.remote,sensitive=True))
        self.assertIsNone(self.pick(self.remote,offline=True))
    def test_budget_and_quota(self):
        self.assertIsNone(self.pick(replace(self.remote,cost_eur=.01)))
        self.assertIsNone(self.pick(replace(self.remote,quota_remaining=0)))
    def test_quality_and_permission(self):
        self.assertIsNone(self.pick(replace(self.local,quality=.5)))
        self.assertIsNone(self.pick(replace(self.remote,authorized=False)))
    def test_memory(self):
        self.assertIsNone(self.pick(replace(self.local,ram_bytes=201)))
