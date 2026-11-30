"""One real Agnes Flash photo-to-video test, with a resumable local job record."""
import argparse
from getpass import getpass
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode, urlsplit
from urllib.request import HTTPRedirectHandler, Request, build_opener

ORIGIN = "https://apihub.agnes-ai.com"
MODEL = "agnes-video-2.5-flash"


class HTTPSOnly(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, url):
        if req.has_header("Authorization"):
            raise ValueError("Redirection inattendue de l’API Agnès.")
        https_url(url)
        return super().redirect_request(req, fp, code, msg, headers, url)


def https_url(value):
    if not isinstance(value, str):
        raise ValueError("Une URL HTTPS accessible à Agnès est requise.")
    parsed = urlsplit(value)
    if parsed.scheme != "https" or not parsed.hostname or parsed.username or parsed.password:
        raise ValueError("Une URL HTTPS accessible à Agnès est requise.")
    return value


def request(path, key, payload=None):
    headers = {"Authorization": f"Bearer {key}", "Accept": "application/json"}
    data = None
    if payload is not None:
        data = json.dumps(payload).encode()
        headers["Content-Type"] = "application/json"
    req = Request(ORIGIN + path, headers=headers, data=data)
    with build_opener(HTTPSOnly()).open(req, timeout=50) as result:
        response = json.load(result)
    if not isinstance(response, dict) or response.get("error"):
        raise ValueError("Réponse d’erreur ou format inattendu renvoyé par Agnès.")
    return response


def save_job(path, state):
    pending = path.with_suffix(path.suffix + ".tmp")
    with pending.open("w", encoding="utf-8") as file:
        json.dump(state, file, ensure_ascii=False)
        file.write("\n")
        file.flush()
        os.fsync(file.fileno())
    pending.replace(path)


def submit(path, key, first_frame, prompt):
    # Reserve the job before POST. An ambiguous timeout never causes a second POST.
    job = {"model": MODEL, "state": "submitting"}
    with path.open("x", encoding="utf-8") as lock:
        json.dump(job, lock)
        lock.flush()
        os.fsync(lock.fileno())
    result = request("/v1/videos", key, {
        "model": MODEL, "mode": "keyframe", "seconds": "5", "size": "720P",
        "n": 1, "first_frame": first_frame, "prompt": prompt,
    })
    video_id = result.get("video_id")
    if not isinstance(video_id, str) or not video_id.strip():
        raise ValueError("Agnès n’a pas renvoyé video_id. Vérifie le tableau de bord avant tout nouvel envoi.")
    job.update(state="accepted", video_id=video_id)
    save_job(path, job)
    return job


def retrieve(job, key):
    video_id = job.get("video_id")
    if job.get("model") != MODEL or not isinstance(video_id, str) or not video_id.strip():
        raise ValueError("Aucun video_id vérifié dans ce fichier. Vérifie le tableau de bord Agnès.")
    path = "/agnesapi?" + urlencode({"video_id": video_id, "model_name": MODEL})
    for attempt in range(120):
        try:
            result = request(path, key)
        except HTTPError as exc:
            if exc.code not in {429, 503}:
                raise
            retry = exc.headers.get("Retry-After", "")
            time.sleep(min(60, max(5, int(retry))) if retry.isdecimal() else 15)
            continue
        status = result.get("status")
        if status == "completed":
            return https_url(result.get("url"))
        if status in {"failed", "cancelled", "canceled", "expired"}:
            raise ValueError(f"Tâche Agnès terminée avec l’état {status}.")
        if status not in {"queued", "pending", "in_progress", "processing", "running"}:
            raise ValueError("État Agnès absent ou inattendu. L’identifiant est sauvegardé.")
        if attempt % 10 == 0:
            print(f"Tâche Agnès en cours ({status}).", flush=True)
        time.sleep(5)
    raise ValueError("Délai de suivi atteint. Relance uniquement --resume avec le même fichier de tâche.")


def verify_mp4(path):
    probe = subprocess.check_output([
        "ffprobe", "-v", "error", "-select_streams", "v:0", "-count_frames",
        "-show_entries", "stream=codec_name,width,height,r_frame_rate,nb_read_frames:format=format_name,duration",
        "-of", "json", str(path),
    ])
    report = json.loads(probe)
    streams = report.get("streams", [])
    metadata = report.get("format", {})
    if not streams or "mp4" not in metadata.get("format_name", "").split(","):
        raise ValueError("Le résultat n’est pas un MP4 contenant une piste vidéo.")
    duration = float(metadata.get("duration") or 0)
    if not 4.8 <= duration <= 5.2:
        raise ValueError(f"Durée hors cible pour le test de 5 secondes ({duration} s).")
    hashes = subprocess.check_output([
        "ffmpeg", "-v", "error", "-i", str(path), "-map", "0:v:0", "-f", "framehash", "-",
    ], text=True)
    unique = {line.rsplit(",", 1)[-1].strip() for line in hashes.splitlines() if not line.startswith("#")}
    if len(unique) < 2:
        raise ValueError("La piste vidéo ne contient pas d’images distinctes.")
    print(json.dumps({"duration": duration, "video": streams[0], "distinct_frames": len(unique)}, ensure_ascii=False))
    print("Vérification visuelle requise pour le mouvement du sujet et la conservation du visage.")


def download(url, output):
    partial = output.with_suffix(output.suffix + ".part")
    limit = 100 * 1024 * 1024
    with build_opener(HTTPSOnly()).open(url, timeout=50) as response, partial.open("xb") as file:
        try:
            size = 0
            while chunk := response.read(1024 * 1024):
                size += len(chunk)
                if size > limit:
                    raise ValueError("Le résultat dépasse 100 Mio pour ce test de cinq secondes.")
                file.write(chunk)
            file.flush()
            verify_mp4(partial)
            os.link(partial, output)
        finally:
            partial.unlink(missing_ok=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    action = parser.add_mutually_exclusive_group(required=True)
    action.add_argument("--check-access", action="store_true", help="GET /v1/models, sans génération")
    action.add_argument("--submit", action="store_true")
    action.add_argument("--resume", action="store_true", help="Suivre la tâche existante sans nouvel envoi")
    parser.add_argument("--confirmed-zero-cost", action="store_true",
                        help="Confirme que ce compte est éligible et qu’Agnès bloquera toute facturation")
    parser.add_argument("--first-frame", help="URL HTTPS de la photo autorisée pour ce test")
    parser.add_argument("--prompt", help="Description du mouvement")
    parser.add_argument("--job", type=Path, default=Path("agnes-flash-test.json"))
    parser.add_argument("--output", type=Path, default=Path("agnes-flash-test.mp4"))
    args = parser.parse_args()
    if args.submit and not args.confirmed_zero_cost:
        parser.error("L’envoi exige le tarif à 0 € confirmé sur ce compte et le blocage de tout débit.")
    if args.submit and (not args.first_frame or not (args.prompt or "").strip()):
        parser.error("--first-frame et --prompt sont nécessaires pour créer une tâche.")
    if args.submit:
        https_url(args.first_frame)
        if args.job.exists():
            parser.error("Une tâche existe déjà. Utilise --resume ou vérifie le tableau de bord.")
    if not args.check_access:
        if not (shutil.which("ffmpeg") and shutil.which("ffprobe")):
            parser.error("FFmpeg et FFprobe sont nécessaires pour contrôler le résultat.")
        if args.output.exists() or args.output.with_suffix(args.output.suffix + ".part").exists():
            parser.error("Choisis un nouveau chemin --output pour éviter un écrasement.")
    key = (os.environ.get("AGNES_API_KEY") or
           (getpass("Clé API Agnès : ") if sys.stdin.isatty() else "")).strip()
    if not key:
        parser.error("Clé manquante. Utilise la variable d’environnement AGNES_API_KEY ou l’invite locale.")
    if args.check_access:
        result = request("/v1/models", key)
        available = any(isinstance(item, dict) and item.get("id") == MODEL for item in (result.get("data") or []))
        print(f"{MODEL} présent dans le catalogue de cette clé : {'oui' if available else 'non'}.")
        print("Le catalogue ne confirme pas le prix applicable au compte.")
        return 0 if available else 1
    job = submit(args.job, key, args.first_frame, args.prompt) if args.submit else json.loads(args.job.read_text())
    download(retrieve(job, key), args.output)
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except HTTPError as error:
        sys.exit(f"Agnès a renvoyé HTTP {error.code}. Aucun renvoi automatique de génération.")
    except (OSError, ValueError, subprocess.SubprocessError, URLError) as error:
        sys.exit(str(error))
