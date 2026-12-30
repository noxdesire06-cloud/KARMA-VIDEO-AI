import json
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from karma_video import engines, pipeline, qc
from karma_video.intelligence import Intelligence


class TestMoteurs(unittest.TestCase):
    def test_zero_cost_bloque_payant_et_inconnu(self):
        for e in engines.REGISTRE:
            if e.cout_eur is None or e.cout_eur > 0:
                self.assertFalse(e.utilisable, e.id)
        premium = engines.par_id("loremotion-premium")
        self.assertEqual(premium.statut, engines.BLOQUE_PAYANT)
        self.assertFalse(premium.utilisable)

    def test_selection_video_gratuite(self):
        m = engines.selectionner("video", "dialogue")
        self.assertEqual(m.cout_eur, 0.0)
        self.assertIn(m.statut, (engines.VERIFIE, engines.ASSISTE))

    def test_selection_sans_moteur_bloque(self):
        with self.assertRaises(RuntimeError):
            engines.selectionner("role-inexistant")

    def test_non_verifies_jamais_declares_connectes(self):
        for mid in ("happyone", "google-flow", "kaggle-colab-hf", "opentoonz",
                    "loremotion-ltx-continue"):
            self.assertEqual(engines.par_id(mid).statut, engines.NON_VERIFIE)
            self.assertFalse(engines.par_id(mid).utilisable)


class TestIntelligence(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.intel = Intelligence(Path(self.tmp.name) / "db.sqlite3")

    def tearDown(self):
        self.intel.fermer()
        self.tmp.cleanup()

    def test_apprentissage_meilleur_moteur(self):
        self.assertIsNone(self.intel.meilleur_moteur("dialogue"))
        self.intel.enregistrer("p", "s1", "dialogue", "loremotion-ltx-25",
                               "prompt a", "ok", 60.0)
        self.intel.enregistrer("p", "s2", "dialogue", "loremotion-minimax-h3",
                               "prompt b", "ok", 90.0)
        best = self.intel.meilleur_moteur("dialogue")
        self.assertEqual(best["moteur"], "loremotion-minimax-h3")
        self.assertEqual(best["n"], 1)

    def test_reprise_et_config_stable(self):
        self.intel.sauver_production("prod", "pack_pret", {"x": 1})
        self.assertEqual(self.intel.reprendre("prod")["donnees"]["x"], 1)
        self.intel.sauver_config("v1", {"moteur": "a"}, stable=True)
        self.intel.sauver_config("v2", {"moteur": "b"}, stable=False)
        self.assertEqual(self.intel.config_stable()["nom"], "v1")


class TestPipeline(unittest.TestCase):
    def test_histoire_et_pack(self):
        h = pipeline.creer_histoire("Un bourdon chanteur voyage",
                                    "clip-musical", "2d-traditionnelle", 30,
                                    ["le chanteur", "le bourdon"])
        self.assertEqual(len(h["scenes"]), 6)
        with tempfile.TemporaryDirectory() as tmp:
            manifeste = pipeline.preparer_pack(h, "vertical", tmp)
            self.assertEqual(len(manifeste["scenes"]), 6)
            prompt = Path(tmp, "scene-01", "prompt.txt").read_text("utf-8")
            self.assertIn("Mouvement réel", prompt)
            self.assertIn("pas de membre supplémentaire", prompt)
            reglages = Path(tmp, "scene-01", "reglages.txt").read_text("utf-8")
            self.assertIn("NE PAS utiliser", reglages)
            json.loads(Path(tmp, "manifeste.json").read_text("utf-8"))

    def test_style_3d_refuse(self):
        with self.assertRaises(ValueError):
            pipeline.creer_histoire("x", "dessin-anime", "3d-simplifiee", 30)

    def test_publication_ne_publie_pas(self):
        pub = pipeline.preparer_publication("Titre", "idée", "clip-musical")
        self.assertFalse(pub["publie"])


@unittest.skipUnless(Path("/usr/bin/ffmpeg").exists() or
                     subprocess.run(["which", "ffmpeg"],
                                    capture_output=True).returncode == 0,
                     "ffmpeg absent")
class TestQcEtMontage(unittest.TestCase):
    def _clip(self, chemin, source):
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "lavfi",
                        "-i", source, "-f", "lavfi", "-i",
                        "sine=frequency=440:duration=3", "-t", "3",
                        "-c:v", "libx264", "-pix_fmt", "yuv420p",
                        "-c:a", "aac", "-shortest", str(chemin)], check=True)

    def test_qc_accepte_mouvement_refuse_fixe(self):
        with tempfile.TemporaryDirectory() as tmp:
            bouge = Path(tmp, "bouge.mp4")
            fixe = Path(tmp, "fixe.mp4")
            self._clip(bouge, "testsrc2=size=540x960:rate=24")
            self._clip(fixe, "color=c=red:size=540x960:rate=24")
            self.assertEqual(qc.controler(bouge)["verdict"], "accepte")
            verdict_fixe = qc.controler(fixe)
            self.assertEqual(verdict_fixe["verdict"], "refuse")
            self.assertTrue(any("quasi-fixe" in r for r in verdict_fixe["refus"]))

    def test_montage_deux_clips(self):
        with tempfile.TemporaryDirectory() as tmp:
            a, b, out = Path(tmp, "a.mp4"), Path(tmp, "b.mp4"), Path(tmp, "out.mp4")
            self._clip(a, "testsrc2=size=480x864:rate=24")
            self._clip(b, "testsrc2=size=480x864:rate=24")
            infos = pipeline.montage([a, b], out, "vertical")
            self.assertEqual((infos["largeur"], infos["hauteur"]), (540, 960))
            self.assertAlmostEqual(infos["duree_s"], 6.0, delta=0.3)
            self.assertTrue(infos["audio_present"])


if __name__ == "__main__":
    unittest.main()
