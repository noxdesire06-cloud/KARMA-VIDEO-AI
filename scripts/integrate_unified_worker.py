"""Apply experimental worker binding to a prepared Bako Android checkout."""
import pathlib
import shutil
import sys

app = pathlib.Path(sys.argv[1]).resolve()
if len(sys.argv) != 2:
    raise SystemExit("Usage: integrate_unified_worker.py APP")
repo = pathlib.Path(__file__).resolve().parents[1]
engine = app / "src/main/java/com/tiggy/qwenimage/engine"
protocol = engine / "InferenceWorkerProtocol.kt"
service = engine / "InferenceWorkerService.kt"

def replace_once(text, old, new):
    if text.count(old) != 1:
        raise RuntimeError("Unexpected upstream source: " + old)
    return text.replace(old, new, 1)

p = replace_once(protocol.read_text(), 'const val ENGINE_SD = "sd"',
    'const val ENGINE_SD = "sd"\n    const val ENGINE_UNIFIED_CPU = "unified_cpu"\n    const val ENGINE_UNIFIED_VULKAN = "unified_vulkan"')
s = replace_once(service.read_text(), 'InferenceWorkerProtocol.ENGINE_SD ->',
    'InferenceWorkerProtocol.ENGINE_UNIFIED_CPU ->\n                        UnifiedNativeBridge.run("cpu", args, callback)\n                    InferenceWorkerProtocol.ENGINE_UNIFIED_VULKAN ->\n                        UnifiedNativeBridge.run("vulkan", args, callback)\n                    InferenceWorkerProtocol.ENGINE_SD ->')
shutil.copy2(repo / "native-ui/UnifiedNativeBridge.kt", engine / "UnifiedNativeBridge.kt")
protocol.write_text(p)
service.write_text(s)
# The two original libraries have identical JNI exports; never load them in the same process.
# Each experimental service has its own Linux process and the existing Messenger lifecycle.
assets = app / "src/main/assets"
assets.mkdir(parents=True, exist_ok=True)
(assets / "karma_unified_backend.txt").write_text("cpu\nvulkan\n")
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
client = engine / "InferenceWorkerClient.kt"
manifest = app / "src/main/AndroidManifest.xml"

edit(service, "class InferenceWorkerService : Service()", "open class InferenceWorkerService : Service()")
edit(service, '        val engine = data.getString(InferenceWorkerProtocol.KEY_ENGINE).orEmpty()',
    '''        val engine = data.getString(InferenceWorkerProtocol.KEY_ENGINE).orEmpty()
        val suffix = android.app.Application.getProcessName().substringAfterLast(':')
        val expected = when (suffix) {
            "engine_unified_cpu" -> setOf(InferenceWorkerProtocol.ENGINE_UNIFIED_CPU)
            "engine_unified_vulkan" -> setOf(InferenceWorkerProtocol.ENGINE_UNIFIED_VULKAN)
            "engine" -> setOf(InferenceWorkerProtocol.ENGINE_SD, InferenceWorkerProtocol.ENGINE_YUE2)
            else -> emptySet()
        }
        if (engine !in expected) {
            sendFailure(replyTo, "Le moteur demandé ne correspond pas au processus dédié.")
            return
        }''')
with service.open("a") as out:
    out.write("\n// Independent processes also keep identically named ELF symbols apart.\n"
              "class UnifiedCpuWorkerService : InferenceWorkerService()\n"
              "class UnifiedVulkanWorkerService : InferenceWorkerService()\n")

edit(manifest, '            android:process=":engine" />',
    '''            android:process=":engine" />

        <service
            android:name=".engine.UnifiedCpuWorkerService"
            android:exported="false"
            android:process=":engine_unified_cpu" />

        <service
            android:name=".engine.UnifiedVulkanWorkerService"
            android:exported="false"
            android:process=":engine_unified_vulkan" />''')
edit(client, '        val startedAt = System.currentTimeMillis()',
    '''        val (workerClass, processSuffix) = when (engine) {
            InferenceWorkerProtocol.ENGINE_UNIFIED_CPU ->
                UnifiedCpuWorkerService::class.java to ":engine_unified_cpu"
            InferenceWorkerProtocol.ENGINE_UNIFIED_VULKAN ->
                UnifiedVulkanWorkerService::class.java to ":engine_unified_vulkan"
            else -> InferenceWorkerService::class.java to ":engine"
        }
        val startedAt = System.currentTimeMillis()''')
edit(client, 'val intent = Intent(appContext, InferenceWorkerService::class.java)',
    'val intent = Intent(appContext, workerClass)')
client_source = client.read_text()
if client_source.count("workerExitMessage(startedAt)") != 2:
    raise RuntimeError("Unexpected worker exit reporting source")
client.write_text(client_source.replace("workerExitMessage(startedAt)", "workerExitMessage(startedAt, processSuffix)"))
edit(client, "private fun workerExitMessage(startedAt: Long): String",
    "private fun workerExitMessage(startedAt: Long, processSuffix: String): String")
edit(client, 'it.processName == appContext.packageName + ":engine"',
    'it.processName == appContext.packageName + processSuffix')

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
    val installed = remember(context) { UnifiedVideoRouting.installedBackends(context) }
    val vulkan = remember(context) { UnifiedVideoRouting.hasVulkan(context) }
    val previewEligible = !fiveSeconds && profile != KarmaVideoProfile.Detail
    var requestedBackend by rememberSaveable { mutableStateOf("") }
    val resolvedBackend = UnifiedVideoRouting.resolve(requestedBackend, installed, vulkan)
    if (installed.isNotEmpty() && !task.running) {
        if (previewEligible) {
            val choices = listOf("" to "Historique", "auto" to "Auto", "cpu" to "CPU", "vulkan" to "Vulkan")
            for (pair in choices.chunked(2)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((key, label) in pair) {
                        FilterChip(
                            selected = requestedBackend == key,
                            enabled = state.activeTask == null && UnifiedVideoRouting.resolve(key, installed, vulkan) != null,
                            onClick = { requestedBackend = key },
                            label = { Text(label) }
                        )
                    }
                }
            }
            Text(if (requestedBackend == "auto") "Auto expérimental : CPU tant que Vulkan n’est pas validé."
                else "Moteurs expérimentaux : essais courts uniquement.",
                style = MaterialTheme.typography.bodySmall)
        } else {
            Text("Choisis Court et Aperçu ou Standard pour essayer les nouveaux moteurs.",
                style = MaterialTheme.typography.bodySmall)
        }
    }
    when {''')
edit(studio, 'viewModel.startVideoGeneration(fiveSeconds, durationSeconds)',
    '''viewModel.startVideoGeneration(fiveSeconds, durationSeconds,
                        if (previewEligible) resolvedBackend.orEmpty() else "")''')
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
    '''            engine = when (options.unifiedBackend) {
                "cpu" -> InferenceWorkerProtocol.ENGINE_UNIFIED_CPU
                "vulkan" -> InferenceWorkerProtocol.ENGINE_UNIFIED_VULKAN
                else -> InferenceWorkerProtocol.ENGINE_SD
            },''')
edit(video, '        if (exitCode != 0 || options.output.length() < 1024L) {',
    '''        if (experimental && exitCode != 0) {
            val detail = synchronized(tailLock) { outputTail.replace(ANSI, "").trim().takeLast(3500) }
            throw IOException("Échec du moteur expérimental (code $exitCode). Relance avec le moteur historique si nécessaire.\\n$detail")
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
edit(service, '                engine == InferenceWorkerProtocol.ENGINE_YUE2 -> "music"',
    '''                args.getOrNull(1) in listOf("--version", "--karma-probe-devices") -> "probe"
                engine == InferenceWorkerProtocol.ENGINE_YUE2 -> "music"''')
edit(service, '            val backend = argument("--backend")',
    '''            val backend = argument("--backend") ?: when (engine) {
                InferenceWorkerProtocol.ENGINE_UNIFIED_CPU -> "cpu"
                InferenceWorkerProtocol.ENGINE_UNIFIED_VULKAN -> "vulkan"
                else -> null
            }''')
edit(service, '                "--video-frames" to "requested_frames")',
    '                "--video-frames" to "requested_frames", "--fps" to "fps")')
edit(service, '            val measurement = KarmaMeasurements.start(this, "native_inference", metrics)',
    '''            argument("--seed")?.toLongOrNull()?.let { metrics.put("seed", it) }
            argument("--flow-shift")?.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { metrics.put("flow_shift", it) }
            val measurement = KarmaMeasurements.start(this, "native_inference", metrics)''')
edit(service, '            activeMeasurement = measurement\n            try {',
    '''            activeMeasurement = measurement
            val thermalActive = AtomicBoolean(
                android.os.Build.VERSION.SDK_INT >= 29 &&
                    engine in setOf(InferenceWorkerProtocol.ENGINE_UNIFIED_CPU, InferenceWorkerProtocol.ENGINE_UNIFIED_VULKAN) &&
                    kind == "video"
            )
            val thermalWatch = object : Runnable {
                override fun run() {
                    if (!thermalActive.get() || !jobRunning.get()) return
                    val manager = getSystemService(android.os.PowerManager::class.java)
                    val status = runCatching { manager?.currentThermalStatus }.getOrNull()
                    if (status != null && status >= android.os.PowerManager.THERMAL_STATUS_SEVERE &&
                        thermalActive.compareAndSet(true, false)) {
                        measurement.finish("thermal_stop", null)
                        sendFailure(replyTo, "Le téléphone chauffe trop. Génération expérimentale interrompue ; laisse-le refroidir.")
                        Process.killProcess(Process.myPid())
                        return
                    }
                    if (thermalActive.get()) mainHandler.postDelayed(this, 2000L)
                }
            }
            if (thermalActive.get()) mainHandler.postDelayed(thermalWatch, 2000L)
            try {''')
edit(service, '                measurement.finish(if (exitCode == 0) "ok" else "error",',
    '''                thermalActive.set(false)
                mainHandler.removeCallbacks(thermalWatch)
                measurement.finish(if (exitCode == 0) "ok" else "error",''')
edit(service, '                measurement.finish("error", null)\n                activeMeasurement = null',
    '''                thermalActive.set(false)
                mainHandler.removeCallbacks(thermalWatch)
                measurement.finish("error", null)
                activeMeasurement = null''')

print("Combined CPU/Vulkan worker routing installed in distinct processes; historical routing unchanged.")

