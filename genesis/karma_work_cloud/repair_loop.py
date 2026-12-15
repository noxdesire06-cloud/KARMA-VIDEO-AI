from pathlib import Path
from verify_candidate import verify

def run(generate, directory, attempts=3):
    if not 1 <= attempts <= 3:
        raise ValueError('attempts must be between 1 and 3')
    root = Path(directory).resolve(strict=True)
    candidate = root / 'calc.py'
    for i in range(1, attempts + 1):
        if candidate.exists() or candidate.is_symlink():
            candidate.unlink()
        prompt = 'Create only calc.py: def add(a, b): return a + b'
        if i > 1:
            prompt += '. Previous candidate rejected; correct it without extra code.'
        try:
            ok = generate(prompt, root)
            if ok and verify(candidate):
                return {'status': 'verified', 'attempts': i}
        except Exception as exc:
            return {'status': 'blocked', 'attempts': i, 'error_type': type(exc).__name__}
    return {'status': 'rejected', 'attempts': attempts}
