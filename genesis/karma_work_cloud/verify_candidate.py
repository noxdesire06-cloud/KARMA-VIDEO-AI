"""Validate the synthetic add function without executing generated code."""
import ast
import sys
from pathlib import Path

EXPECTED = ast.dump(ast.parse('def add(a, b):\n    return a + b\n'), include_attributes=False)

def verify(path):
    p = Path(path)
    if p.is_symlink() or not p.is_file() or p.stat().st_size > 4096:
        return False
    try:
        return ast.dump(ast.parse(p.read_text(encoding='utf-8')), include_attributes=False) == EXPECTED
    except (OSError, UnicodeError, SyntaxError):
        return False

if __name__ == '__main__':
    if len(sys.argv) != 2 or not verify(sys.argv[1]):
        print('REJECTED')
        sys.exit(1)
    print('PASS: exact synthetic addition AST; no generated code executed')
