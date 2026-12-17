"""Test actual C device-discovery adapter against controlled mock ELF libraries."""
import os
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

SOURCE = Path(__file__).resolve().parents[1] / "native" / "unified_runtime_probe.c"
CALL = """
import ctypes, sys
lib = ctypes.CDLL(sys.argv[1])
query = lib.karma_query_devices
query.argtypes = [ctypes.c_char_p, ctypes.POINTER(ctypes.c_void_p),
    ctypes.POINTER(ctypes.c_size_t), ctypes.c_void_p, ctypes.c_size_t]
query.restype = ctypes.c_int
out = ctypes.c_void_p()
n = ctypes.c_size_t()
err = ctypes.create_string_buffer(512)
if query(sys.argv[2].encode(), ctypes.byref(out), ctypes.byref(n), err, len(err)):
    assert n.value > 0 and out.value
    sys.stdout.buffer.write(ctypes.string_at(out, n.value))
    free = ctypes.CDLL(None).free
    free.argtypes = [ctypes.c_void_p]
    free(out)
else:
    assert not out.value and n.value == 0
    sys.stderr.write(err.value.decode())
    sys.exit(1)
"""


class ProbeTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.helper = self.root / "probe.so"
        self.compile(self.helper, SOURCE, "-DKARMA_HOST_TEST", "-ldl")

    def compile(self, target, source, *extra):
        subprocess.run(["cc", "-std=c11", "-Wall", "-Wextra", "-Werror",
                        "-fPIC", "-shared", str(source), *extra, "-o", str(target)], check=True)

    def engine(self, backend, source):
        path = self.root / "mock.c"
        path.write_text("#include <stddef.h>\n#include <string.h>\n" + source)
        self.compile(self.root / f"libkarma_unified_{backend}.so", path)

    def query(self, backend="cpu"):
        return subprocess.run([sys.executable, "-c", CALL, str(self.helper), backend],
                              env={**os.environ, "LD_LIBRARY_PATH": str(self.root)},
                              capture_output=True, timeout=5)

    def test_device_lists(self):
        for backend, value in (("cpu", r"CPU\tARM CPU\n"), ("vulkan", r"CPU\tARM CPU\nVulkan0\tMock GPU\n")):
            with self.subTest(backend=backend):
                self.engine(backend, f"""
size_t sd_list_devices(char *out, size_t cap) {{
    const char *s = "{value}";
    size_t n = strlen(s);
    if (out && cap > n) memcpy(out, s, n + 1);
    return n;
}}""")
                result = self.query(backend)
                self.assertEqual(result.returncode, 0, result.stderr)
                self.assertEqual(result.stdout, value.encode().decode("unicode_escape").encode())

    def test_missing_symbol(self):
        self.engine("cpu", "void some_function(void) {}")
        result = self.query()
        self.assertEqual(result.returncode, 1)
        self.assertIn(b"does not export", result.stderr)

    def test_missing_library(self):
        result = self.query()
        self.assertEqual(result.returncode, 1)
        self.assertIn(b"Cannot open", result.stderr)

    def test_reject_empty_and_excessive(self):
        for size in (0, 65537):
            with self.subTest(size=size):
                self.engine("cpu", f"size_t sd_list_devices(char *out, size_t cap) {{ (void)out; (void)cap; return {size}; }}")
                result = self.query()
                self.assertEqual(result.returncode, 1)
                self.assertIn(b"exceeds limit", result.stderr)

    def test_changed_length(self):
        self.engine("cpu", "size_t sd_list_devices(char *out, size_t cap) { (void)cap; return out ? 20 : 10; }")
        result = self.query()
        self.assertEqual(result.returncode, 1)
        self.assertIn(b"changed", result.stderr)

    def test_unknown_backend(self):
        result = self.query("unknown")
        self.assertEqual(result.returncode, 1)
        self.assertIn(b"Unknown experimental backend", result.stderr)


if __name__ == "__main__":
    unittest.main()
