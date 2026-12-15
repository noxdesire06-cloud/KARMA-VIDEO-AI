import tempfile
import unittest
from pathlib import Path
from factory_supervisor import Supervisor
from work_loop import run_mission

class WorkLoopTests(unittest.TestCase):
    def test_resume(self):
        with tempfile.TemporaryDirectory() as d:
            path = Path(d) / 'state.db'
            execute = lambda task: str(task['stage'])
            verify = lambda stage, evidence: evidence == str(stage)
            first = run_mission(Supervisor(path), 'demo', execute, verify, max_steps=3)
            self.assertEqual(first['completed'], [1,2,3])
            second = run_mission(Supervisor(path), 'demo', execute, verify)
            self.assertEqual(second['completed'], list(range(4,13)))
            self.assertEqual(second['status'], 'complete')

    def test_reject(self):
        with tempfile.TemporaryDirectory() as d:
            s = Supervisor(Path(d) / 'state.db')
            result = run_mission(s, 'demo', lambda task: 'invalid', lambda stage, evidence: False)
            self.assertEqual(result['status'], 'blocked')
            self.assertEqual(s.next_instruction('demo')['stage'], 1)

    def test_error(self):
        with tempfile.TemporaryDirectory() as d:
            s = Supervisor(Path(d) / 'state.db')
            def fail(task):
                raise RuntimeError('failure')
            result = run_mission(s, 'demo', fail, lambda stage, evidence: True)
            self.assertEqual(result['status'], 'blocked')
            self.assertEqual(s.next_instruction('demo')['stage'], 1)

if __name__ == '__main__':
    unittest.main()
