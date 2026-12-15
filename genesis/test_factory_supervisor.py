import unittest,tempfile
from pathlib import Path
from factory_supervisor import Supervisor

class SupervisorTests(unittest.TestCase):
    def test_progress(self):
        with tempfile.TemporaryDirectory() as d:
            p=Path(d)/"factory.db"
            s=Supervisor(p)
            self.assertEqual(s.next_instruction("factory")["stage"],1)
            self.assertFalse(s.advance("factory",1,"bad",lambda a,b:False))
            self.assertFalse(s.advance("factory",2,"ok",lambda a,b:True))
            for i in range(1,13):
                self.assertTrue(s.advance("factory",i,"proof",lambda a,b:True))
                s=Supervisor(p)
            self.assertIsNone(s.next_instruction("factory"))
            self.assertEqual(s.next_instruction("other")["stage"],1)
