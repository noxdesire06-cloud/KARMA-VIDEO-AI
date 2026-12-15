import unittest,tempfile
from pathlib import Path
from unittest.mock import patch
from PIL import Image
from cpu_pipeline import create
from cpu_boards import boards

class PipelineTests(unittest.TestCase):
    def test_board_order(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)
            for i,c in enumerate(["red","green","blue"]):
                Image.new("RGB",(64,64),c).save(root/("frame_%06d.png"%i))
            result=boards(root,2,2)
            with Image.open(result[0]) as im:
                self.assertEqual(im.size,(128,128))
                self.assertEqual(im.getpixel((0,0)),(255,0,0))
                self.assertEqual(im.getpixel((0,64)),(0,0,255))
    def test_pipeline_wiring(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)/"job"
            config=dict(llama="l",language_model="lm",diffusion="sd",image_model="im",ffmpeg="ff",piper="p",voice="v")
            plan=dict(fps=24,frames=["a","b"],dialogues=[dict(start_frame=0,text="Bonjour")])
            with patch("cpu_pipeline.prepare_dialogue"),patch("cpu_pipeline.compile_story",return_value=plan),patch("cpu_pipeline.produce",return_value={"video":"silent.mp4"}),patch("cpu_pipeline.boards",return_value=[]),patch("cpu_pipeline.dialogue",return_value={"video":"spoken.mp4"}) as audio:
                result=create("story",root,config)
                self.assertEqual(result["audio"]["video"],"spoken.mp4")
                self.assertEqual(result["artistic_validation"],"pending")
                audio.assert_called_once()
                self.assertTrue((root/"result.json").exists())

    def test_board_resume_and_tamper(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)
            Image.new("RGB",(64,64),"red").save(root/"frame_000000.png")
            first=boards(root,2,2)
            self.assertEqual(first,boards(root,2,2))
            Image.new("RGB",(64,64),"blue").save(root/"frame_000000.png")
            with self.assertRaises(RuntimeError):boards(root,2,2)

    def test_interrupted_story_is_not_regenerated(self):
        with tempfile.TemporaryDirectory() as d:
            root=Path(d)/"job"
            config=dict(llama="l",language_model="lm",diffusion="sd",image_model="im",ffmpeg="ff",piper="p",voice="v")
            plan=dict(fps=24,frames=["a","b"],dialogues=[])
            with patch("cpu_pipeline.compile_story",return_value=plan) as compile,patch("cpu_pipeline.produce",side_effect=RuntimeError("interrupted")):
                with self.assertRaises(RuntimeError):create("story",root,config)
                compile.assert_called_once()
            with patch("cpu_pipeline.compile_story") as compile,patch("cpu_pipeline.produce",return_value={"video":"silent.mp4"}),patch("cpu_pipeline.boards",return_value=[]):
                create("story",root,config)
                compile.assert_not_called()
                with self.assertRaises(ValueError):create("different",root,config)
