from pathlib import Path
import argparse
import json
from playwright.sync_api import sync_playwright, expect
parser = argparse.ArgumentParser(description='Test the web studio with a verified 5-second WAN sample.')
parser.add_argument('base_url', help='URL of the served docs/web directory')
parser.add_argument('reference', type=Path)
parser.add_argument('video', type=Path, help='WAN H.264 sample, 256 × 448')
parser.add_argument('--chromium', help='Optional path to an installed Chromium executable')
args = parser.parse_args()
local = args.base_url.rstrip('/') + '/'
with sync_playwright() as pw:
    browser = pw.chromium.launch(executable_path=args.chromium, args=['--no-sandbox'])
    ctx = browser.new_context(viewport={'width':393,'height':852}, is_mobile=True,has_touch=True,permissions=['clipboard-read','clipboard-write'])
    page = ctx.new_page()
    issues, remote = [], []
    page.on('pageerror', lambda error: issues.append(str(error)))
    page.on('request', lambda req: remote.append(req.url) if not req.url.startswith((local,'blob:','data:')) else None)
    page.goto(local)
    expect(page.locator('#storage-status')).to_have_text('Sauvegarde locale active')
    assert page.evaluate('document.documentElement.scrollWidth <= innerWidth')
    page.locator('#name').fill('Test Xiaomi')
    page.locator('#prompt').fill('Le personnage danse et garde sa tenue.')
    page.locator('#plan').click()
    expect(page.locator('#status')).to_have_text('Ajoute 1 photo pour ce mode.')
    page.locator('#media').set_input_files([args.reference,args.video])
    page.locator('#plan').click()
    expect(page.locator('#prepared')).to_contain_text('5 secondes')
    page.locator('#copy').click()
    assert 'garde sa tenue' in page.evaluate('navigator.clipboard.readText()')
    page.get_by_role('button',name='Bibliothèque').click()
    video = page.locator('#gallery video')
    video.evaluate('(v) => v.play()')
    page.wait_for_function("document.querySelector('#gallery video').currentTime > 0.1")
    assert video.evaluate('(v) => [v.duration,v.videoWidth,v.videoHeight]') == [5,256,448]
    with page.expect_download() as downloading:
        video.locator('..').get_by_role('link', name='Enregistrer').click()
    assert Path(downloading.value.path()).read_bytes() == args.video.read_bytes()
    page.get_by_role('button',name='Créer').click()
    page.locator('#mode').select_option('Storyboard')
    page.locator('#prompt').fill('Danse.\nSourit.')
    page.locator('#plan').click()
    expect(page.locator('#scenes textarea')).to_have_count(2)
    page.locator('#scene-1').fill('Sourit et tourne.')
    page.get_by_role('button',name='Projets').click()
    expect(page.locator('#saved')).to_contain_text('Test Xiaomi')
    page.get_by_role('button',name='Test Xiaomi',exact=False).click()
    expect(page.locator('#scene-1')).to_have_value('Sourit et tourne.')
    with page.expect_download() as scenario:
        page.locator('#export').click()
    exported = json.loads(Path(scenario.value.path()).read_text())
    assert len(exported['assets']) == 2 and exported['scenes'][1]['start'] == 5
    page.wait_for_function('navigator.serviceWorker.controller !== null')
    ctx.set_offline(True)
    page.reload()
    expect(page.locator('#name')).to_have_value('Test Xiaomi')
    expect(page.locator('#scene-1')).to_have_value('Sourit et tourne.')
    assert not issues and not remote, (issues,remote)
    print('Chrome 393 px : import, lecture H.264, téléchargement bit à bit, prompt, storyboard, export JSON, restauration hors ligne. Aucun appel externe.')
