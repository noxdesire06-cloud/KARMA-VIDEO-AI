from pathlib import Path
from tempfile import mkdtemp
from verify_candidate import verify

def run(generate, directory, attempts=3):
    if not 1 <= attempts <= 3:
        raise ValueError('attempts must be between 1 and 3')
    root = Path(directory).resolve(strict=True)
    # Atomic unique allocation prevents concurrent runs overwriting evidence.
    session = Path(mkdtemp(prefix='karma-run-', dir=str(root)))
    for i in range(1, attempts + 1):
        attempt = session / ('attempt-%03d' % i)
        attempt.mkdir()
        candidate = attempt / 'calc.py'
        prompt = 'Create only calc.py: def add(a, b): return a + b'
        if i > 1:
            prompt += '. Previous candidate rejected; correct it without extra code.'
        try:
            ok = generate(prompt, attempt)
            if ok and verify(candidate):
                return {'status': 'verified', 'attempts': i, 'session': str(session)}
        except Exception as exc:
            return {'status': 'blocked', 'attempts': i, 'error_type': type(exc).__name__, 'session': str(session)}
    return {'status': 'rejected', 'attempts': attempts, 'session': str(session)}
