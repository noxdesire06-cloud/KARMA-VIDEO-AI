import tempfile,unittest
from pathlib import Path
from PIL import Image,ImageDraw
from cpu_artistic_review import inspect_sequence

class ArtisticEvidenceTests(unittest.TestCase):
    def test_distinct_and_duplicate(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)
            for i in range(2):
                im=Image.new("RGB",(64,64),"white")
                ImageDraw.Draw(im).rectangle((10+i*5,10,35+i*5,40),fill="black")
                im.save(root/("frame_%06d.png"%i))
            report=inspect_sequence(root)
            self.assertEqual(report["distinct_drawings"],2)
            self.assertGreater(report["frames"][1]["mean_pixel_change"],0)
            self.assertEqual(report["identity"],"unverified")
            (root/"frame_000002.png").write_bytes((root/"frame_000001.png").read_bytes())
            with self.assertRaises(ValueError):inspect_sequence(root)
