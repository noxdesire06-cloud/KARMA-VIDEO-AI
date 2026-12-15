import tempfile
import unittest
from pathlib import Path
from project_lock import project_lock, ProjectBusy
from factory_supervisor import Supervisor
from work_loop import run_mission

class ProjectLockTests(unittest.TestCase):
    def test_exclusion_and_release(self):
        with tempfile.TemporaryDirectory() as d:
            path = Path(d)/'state.db'
            with project_lock(path,'a'):
                with self.assertRaises(ProjectBusy):
                    with project_lock(path,'a'):
                        self.fail('duplicate lock')
                with project_lock(path,'b'):
                    pass
            with project_lock(path,'a'):
                pass
    def test_mission_busy(self):
        with tempfile.TemporaryDirectory() as d:
            s = Supervisor(Path(d)/'state.db')
            with project_lock(s.path,'a'):
                result = run_mission(s,'a',lambda t:self.fail('executed while locked'),lambda s,e:True)
                self.assertEqual(result['status'],'busy')
            result = run_mission(s,'a',lambda t:'synthetic evidence',lambda s,e:True,max_steps=1)
            self.assertEqual(result['completed'],[1])
    def test_exception_releases(self):
        with tempfile.TemporaryDirectory() as d:
            path = Path(d)/'state.db'
            with self.assertRaises(RuntimeError):
                with project_lock(path,'a'):
                    raise RuntimeError('test')
            with project_lock(path,'a'):
                pass
