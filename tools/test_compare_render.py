import unittest
from compare_render import compare

class BenchmarkTests(unittest.TestCase):
    def setUp(self):
        self.base = dict(device="test-device", input_sha256="fixture", prompt="walk", seed=1, frames=80, width=256, height=448, fps=16, seconds=400, peak_rss_mib=3000)
    def test_speedup(self):
        candidate = dict(self.base, seconds=100, peak_rss_mib=1500)
        result = compare(self.base, candidate)
        self.assertEqual(result["speedup"], 4)
        self.assertEqual(result["rss_ratio"], .5)
        self.assertFalse(result["quality_verified"])
    def test_reject_different_inputs(self):
        for key in ("device","input_sha256","prompt","seed","frames","width","height","fps"):
            with self.subTest(key=key):
                with self.assertRaises(ValueError):
                    compare(self.base, dict(self.base, **{key: None}))

if __name__ == "__main__":
    unittest.main()
