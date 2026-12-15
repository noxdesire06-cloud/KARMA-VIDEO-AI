import unittest,tempfile,sys
from pathlib import Path
from unittest.mock import patch
from PIL import Image,ImageDraw
from cpu_drawing import draw

class DrawingTests(unittest.TestCase):
    def test_adapter(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d); exe=root/"sd"; model=root/"model"; out=root/"out.png"; ref=root/"ref.png"
            exe.touch();model.touch();Image.new("RGB",(64,64),"black").save(ref)
            calls=[]
            def run(cmd,**kwargs):
                calls.append(cmd)
                if "--help" in cmd:
                    from types import SimpleNamespace
                    return SimpleNamespace(stdout="--backend --init-img --strength",stderr="")
                im=Image.new("RGB",(64,64),"black")
                ImageDraw.Draw(im).rectangle((10,10,40,40),fill="white")
                im.save(cmd[cmd.index("-o")+1])
            with patch("cpu_drawing.subprocess.run",side_effect=run):
                self.assertEqual(draw(exe,model,"new pose",out,width=64,height=64,reference=ref),out)
                self.assertIn("--init-img",calls[-1]);self.assertIn("cpu",calls[-1])
                with self.assertRaises(FileExistsError):draw(exe,model,"new pose",out)
    def test_missing(self):
        with self.assertRaises(FileNotFoundError):draw("absent","absent","test","out.png")
if __name__=="__main__":unittest.main()
