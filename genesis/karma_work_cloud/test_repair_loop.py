import tempfile
import unittest
from repair_loop import run

class RepairTests(unittest.TestCase):
    def test_repair(self):
        calls = []
        def generate(prompt, root):
            calls.append(prompt)
            (root/'calc.py').write_text('def add(a,b):\n return '+('a-b' if len(calls)==1 else 'a+b'))
            return True
        with tempfile.TemporaryDirectory() as d:
            self.assertEqual(run(generate,d), {'status':'verified','attempts':2})
    def test_exhaustion(self):
        with tempfile.TemporaryDirectory() as d:
            self.assertEqual(run(lambda p,r:False,d), {'status':'rejected','attempts':3})
    def test_exception(self):
        def fail(p,r):
            raise RuntimeError('engine unavailable')
        with tempfile.TemporaryDirectory() as d:
            self.assertEqual(run(fail,d)['status'],'blocked')
    def test_invalid_limit(self):
        with tempfile.TemporaryDirectory() as d:
            with self.assertRaises(ValueError):
                run(lambda p,r:True,d,4)
