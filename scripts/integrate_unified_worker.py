"""Apply experimental worker binding to a prepared Bako Android checkout."""
import pathlib
import shutil
import sys

app = pathlib.Path(sys.argv[1]).resolve()
repo = pathlib.Path(__file__).resolve().parents[1]
engine = app / "src/main/java/com/tiggy/qwenimage/engine"
protocol = engine / "InferenceWorkerProtocol.kt"
service = engine / "InferenceWorkerService.kt"

def replace_once(text, old, new):
    if text.count(old) != 1:
        raise RuntimeError("Unexpected upstream source: " + old)
    return text.replace(old, new, 1)

p = replace_once(protocol.read_text(), 'const val ENGINE_SD = "sd"',
    'const val ENGINE_SD = "sd"\n    const val ENGINE_UNIFIED = "unified_experimental"')
s = replace_once(service.read_text(), 'InferenceWorkerProtocol.ENGINE_SD ->',
    'InferenceWorkerProtocol.ENGINE_UNIFIED ->\n                        UnifiedNativeBridge.run(args)\n                    InferenceWorkerProtocol.ENGINE_SD ->')
shutil.copy2(repo / "native-ui/UnifiedNativeBridge.kt", engine / "UnifiedNativeBridge.kt")
protocol.write_text(p)
service.write_text(s)
print("Experimental worker binding installed; default routing unchanged.")
