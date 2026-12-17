"""Apply experimental worker binding to a prepared Bako Android checkout."""
import pathlib
import shutil
import sys

app = pathlib.Path(sys.argv[1]).resolve()
backend = sys.argv[2]
if backend not in ("cpu", "vulkan"):
    raise SystemExit("Expected artifact backend cpu or vulkan")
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
# The UI can only select the backend actually packaged into this experimental APK.
assets = app / "src/main/assets"
assets.mkdir(parents=True, exist_ok=True)
(assets / "karma_unified_backend.txt").write_text(backend + "\n")
shutil.copy2(repo / "native-ui/UnifiedVideoRouting.kt", engine / "UnifiedVideoRouting.kt")
for source, location in [
    ("UnifiedVideoRoutingTest.kt", "test"),
    ("UnifiedWorkerAndroidTest.kt", "androidTest"),
]:
    dest = app / f"src/{location}/java/com/tiggy/qwenimage/engine" / source
    dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(repo / "native-ui" / source, dest)

def edit(path, old, new):
    path.write_text(replace_once(path.read_text(), old, new))

root = engine.parent
models = root / "data/VideoModels.kt"
vm = root / "QwenViewModel.kt"
studio = root / "ui/KarmaStudio.kt"
video = engine / "VideoEngine.kt"
cli = engine / "SdCliCommand.kt"

# Capture the explicit experimental choice per job, never in a global mutable backend.
edit(models, '    val wanDurationSeconds: Int = 5,',
    '    val wanDurationSeconds: Int = 5,\n    val unifiedBackend: String = "",')
edit(vm, 'fun startVideoGeneration(fiveSeconds: Boolean, durationSeconds: Int = 5)',
    'fun startVideoGeneration(fiveSeconds: Boolean, durationSeconds: Int = 5, unifiedBackend: String = "")')
edit(vm, '            wanDurationSeconds = durationSeconds.coerceIn(1, 180),',
    '            wanDurationSeconds = durationSeconds.coerceIn(1, 180),\n            unifiedBackend = unifiedBackend,')

# Only short previews are exposed until real output and device parity are verified.
edit(studio, 'import com.tiggy.qwenimage.engine.MediaExportBridge',
    'import com.tiggy.qwenimage.engine.MediaExportBridge\nimport com.tiggy.qwenimage.engine.UnifiedVideoRouting')
edit(studio, '''    val ready = state.wanModelStatus?.ready == true
    when {''', '''    val ready = state.wanModelStatus?.ready == true
    val packagedBackend = remember(context) { UnifiedVideoRouting.installedBackend(context) }
    val supportsUnified = remember(context, packagedBackend) { UnifiedVideoRouting.supported(context, packagedBackend) }
    val previewEligible = !fiveSeconds && profile != KarmaVideoProfile.Detail
    var useUnified by rememberSaveable { mutableStateOf(false) }
    if (packagedBackend.isNotEmpty() && !task.running) {
        if (supportsUnified && previewEligible) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = useUnified, onCheckedChange = { useUnified = it },
                    enabled = state.activeTask == null)
                Text("Moteur expérimental ${packagedBackend.uppercase()}")
            }
            Text("Essai court uniquement. Décoche pour utiliser le moteur historique.",
                style = MaterialTheme.typography.bodySmall)
        } else {
            Text(if (!supportsUnified) "Moteur expérimental indisponible sur cet appareil."
                else "Choisis Court et Aperçu ou Standard pour essayer le nouveau moteur.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
    when {''')
edit(studio, 'viewModel.startVideoGeneration(fiveSeconds, durationSeconds)',
    '''viewModel.startVideoGeneration(fiveSeconds, durationSeconds,
                        if (supportsUnified && previewEligible && useUnified) packagedBackend else "")''')
edit(cli, '    val extraSampleArgs: String? = null\n)',
    '    val extraSampleArgs: String? = null,\n    val unifiedBackend: String = ""\n)')

edit(video, '        settings.validateOnDevice(isMiniMaxH3)', '''        settings.validateOnDevice(isMiniMaxH3)
        if (job.unifiedBackend.isNotEmpty()) {
            require(!job.wanFiveSeconds && settings.modelId.isBlank() && !isMiniMaxH3) {
                "Le moteur expérimental est réservé aux aperçus du pack WAN intégré."
            }
            require(UnifiedVideoRouting.supported(context, job.unifiedBackend)) {
                "Ce moteur expérimental n’est pas disponible sur cet appareil."
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val thermal = context.getSystemService(PowerManager::class.java)?.currentThermalStatus
                check(thermal == null || thermal < PowerManager.THERMAL_STATUS_SEVERE) {
                    "Le téléphone est trop chaud pour le moteur expérimental."
                }
            }
        }''')
edit(video, '                renderNativeVideo(options, videoId, onUpdate)',
    '                renderNativeVideo(options.copy(unifiedBackend = job.unifiedBackend), videoId, onUpdate)')
edit(video, '        val command = buildSdCliVideoCommand(options)', '''        val experimental = options.unifiedBackend.isNotEmpty()
        val command = if (experimental) UnifiedVideoRouting.command(options, options.unifiedBackend)
            else buildSdCliVideoCommand(options)
        if (experimental) onUpdate(EngineUpdate(null, "Moteur expérimental ${options.unifiedBackend.uppercase()}",
            "Essai JNI isolé · ${options.unifiedBackend} · paramètres sur disque"))''')
edit(video, '            engine = InferenceWorkerProtocol.ENGINE_SD,',
    '            engine = if (experimental) InferenceWorkerProtocol.ENGINE_UNIFIED else InferenceWorkerProtocol.ENGINE_SD,')
edit(video, '        if (exitCode != 0 || options.output.length() < 1024L) {',
    '''        if (experimental && exitCode != 0) {
            throw IOException("Échec du moteur expérimental (code $exitCode). Relance avec le moteur historique si nécessaire.")
        }
        if (experimental && !WanSequence.isComplete(options.output, options.frames, needsOverlap = false)) {
            throw IOException("Le moteur expérimental n’a pas produit le nombre attendu d’images VP8.")
        }
        if (exitCode != 0 || options.output.length() < 1024L) {''')
# Record the chosen backend accurately in worker and app measurement data.
edit(video, '.put("job_id", job.id).put("steps", job.settings.steps)',
    '.put("job_id", job.id).put("steps", job.settings.steps)\n            .put("unified_backend", job.unifiedBackend.ifBlank { "historical" })')
edit(video, '                    useOpenCl -> "OpenCL DiT / CPU VAE"',
    '                    job.unifiedBackend.isNotEmpty() -> "JNI expérimental ${job.unifiedBackend}"\n                    useOpenCl -> "OpenCL DiT / CPU VAE"')
edit(service, 'backend == "vulkan" -> metrics.put("backend", "vulkan")',
    'backend == "vulkan" || backend?.contains("diffusion=vulkan0") == true -> metrics.put("backend", "vulkan")')

print("Experimental worker and opt-in short-preview routing installed; historical routing unchanged.")

