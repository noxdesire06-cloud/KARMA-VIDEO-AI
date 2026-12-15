import tempfile
import unittest
from pathlib import Path
from verify_candidate import verify

class VerifyTests(unittest.TestCase):
    def test_candidates(self):
        cases = [('def add(a,b):\n return a+b\n', True), ('def add(a,b):\n return a-b\n', False), ('import os\ndef add(a,b):\n return a+b\n', False), ('def add(a,b):\n return a+a\n', False), ('def add(', False), ('#' * 4097, False)]
        with tempfile.TemporaryDirectory() as d:
            p = Path(d)/'calc.py'
            self.assertFalse(verify(p))
            for source, expected in cases:
                with self.subTest(source=source[:60]):
                    p.write_text(source, encoding='utf-8')
                    self.assertEqual(verify(p), expected)
            link = Path(d)/'link.py'
            link.symlink_to(p)
            self.assertFalse(verify(link))

if __name__ == '__main__':
    unittest.main()
