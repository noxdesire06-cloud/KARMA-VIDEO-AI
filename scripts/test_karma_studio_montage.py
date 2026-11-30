"""Browser integration test. Serve docs/web over HTTP and supply the 5 s WAN fixture."""
import argparse
import array
import json
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory

from playwright.sync_api import expect, sync_playwright


def command(*args):
    return subprocess.check_output(args)


def run_browser(url, chrome, inputs, output):
    with sync_playwright() as pw:
        browser = pw.chromium.launch(executable_path=chrome)
        context = browser.new_context(viewport={"width": 393, "height": 852}, is_mobile=True, has_touch=True)
        page = context.new_page()
        errors = []
        page.on("pageerror", lambda error: errors.append(str(error)))
        page.on("request", lambda request: errors.append(request.url)
                if not request.url.startswith((url, "blob:", "data:")) else None)
        page.goto(url)
        expect(page.locator("#storage-status")).to_have_text("Sauvegarde locale active")
        page.locator("#name").fill("Disco")
        page.locator("#media").set_input_files(inputs)
        page.get_by_role("button", name="Bibliothèque").click()
        for button in page.get_by_role("button", name="Ajouter au montage").all():
            button.click()
        page.get_by_role("button", name="Monter le plan 2").click()
        expect(page.locator("#montage-clips li").first).to_contain_text("miroir.mp4")
        page.locator("#montage-ratio").select_option("16:9")
        page.locator("#montage-sound").select_option(label="musique.wav")
        page.locator("#montage-offset").fill("2.5")
        page.locator("#montage-offset").press("Tab")
        page.wait_for_function("navigator.serviceWorker.controller !== null")
        context.set_offline(True)
        page.locator("#montage-export").click()
        page.locator("#montage-cancel").click()
        expect(page.locator("#montage-status")).to_have_text("Export interrompu.")
        expect(page.locator("#gallery")).not_to_contain_text("Disco-montage.mp4")
        page.locator("#montage-export").click()
        expect(page.locator("#montage-status")).to_contain_text("MP4 prêt", timeout=29_000)
        card = page.locator("#gallery article").filter(has_text="Disco-montage.mp4")
        with page.expect_download() as downloading:
            card.get_by_role("link", name="Enregistrer").click()
        downloading.value.save_as(output)
        page.get_by_role("button", name="Projets").click()
        page.reload()
        page.get_by_role("button", name="Bibliothèque").click()
        expect(page.locator("#gallery")).to_contain_text("Disco-montage.mp4")
        expect(page.locator("#montage-clips li").first).to_contain_text("miroir.mp4")
        expect(page.locator("#montage-offset")).to_have_value("2.5")
        assert not errors, errors


def verify_output(output):
    probe = json.loads(command("ffprobe", "-v", "error", "-count_frames", "-show_streams", "-of", "json", output))
    video, audio = probe["streams"]
    assert video["codec_name"] == "h264"
    assert (video["width"], video["height"]) == (1280, 720)
    assert 9.8 < float(video["duration"]) < 10.5
    assert 225 <= int(video["nb_read_frames"]) <= 251
    assert audio["codec_name"] in {"aac", "opus"}
    for at in ("1", "7"):
        samples = array.array("h", command("ffmpeg", "-v", "error", "-ss", at, "-i", output,
                              "-t", "0.5", "-vn", "-ac", "1", "-ar", "8000", "-f", "s16le", "-"))
        crossings = sum(a <= 0 < b for a, b in zip(samples, samples[1:]))
        assert abs(crossings * 8000 / len(samples) - 660) < 6
    print(f"MP4 H.264 + {audio['codec_name']}, {video['nb_read_frames']} images, {video['duration']} s.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base_url")
    parser.add_argument("video", type=Path)
    parser.add_argument("--chromium")
    args = parser.parse_args()
    with TemporaryDirectory() as folder:
        folder = Path(folder)
        mirror, music, output = (folder / name for name in ("miroir.mp4", "musique.wav", "montage.mp4"))
        command("ffmpeg", "-v", "error", "-i", args.video, "-vf", "hflip", "-c:v", "libx264", "-an", mirror)
        command("ffmpeg", "-v", "error", "-f", "lavfi", "-i", "sine=frequency=440:duration=2",
                "-f", "lavfi", "-i", "sine=frequency=660:duration=12",
                "-filter_complex", "[0:a][1:a]concat=n=2:v=0:a=1[a]", "-map", "[a]", music)
        run_browser(args.base_url.rstrip("/") + "/", args.chromium, [args.video, mirror, music], output)
        verify_output(output)


if __name__ == "__main__":
    main()
