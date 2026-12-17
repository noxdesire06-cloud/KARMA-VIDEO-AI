#!/usr/bin/env python3
"""Merge the pinned Omni source into a single KARMA APK build tree."""
from pathlib import Path
import shutil, sys
karma, omni = map(Path, sys.argv[1:3])
app = omni / "app"
def edit(path, old, new):
    s = path.read_text()
    if old not in s: raise RuntimeError(f"Missing integration anchor: {path}: {old}")
    path.write_text(s.replace(old, new, 1))
src = karma / "app/src/main/java/ai/karma/video/MainActivity.java"
dst = app / "src/main/java/ai/karma/video/MainActivity.java"
dst.parent.mkdir(parents=True, exist_ok=True)
shutil.copy2(src, dst)
shutil.copy2(src.with_name("KarmaTiming.java"), dst.with_name("KarmaTiming.java"))
shutil.copy2(src.with_name("KarmaMeasurements.java"), dst.with_name("KarmaMeasurements.java"))
s = dst.read_text()
start = s.index('local.setOnClickListener(')
end = s.index('edit.setOnClickListener', start)
s = s[:start] + 'local.setOnClickListener(v->{Intent i=new Intent();i.setClassName(this,"com.tiggy.qwenimage.MainActivity");startActivity(i);});' + s[end:]
listener = 'edit.setOnClickListener(v->{if(exporting)return;'
edit_launcher = s.index("open.setOnClickListener", s.index(listener))
s = s[:edit_launcher] + 'if(getIntent().getBooleanExtra("karma_montage",false))edit.post(edit::performClick);' + s[edit_launcher:]
dst.write_text(s)
shutil.copytree(karma / "app/src/main/assets", app / "src/main/assets", dirs_exist_ok=True)
g = app / "build.gradle"
edit(g, "applicationId 'com.tiggy.omnipocket'", "applicationId (System.getenv('KARMA_APPLICATION_ID') ?: 'ai.karma.video')")
edit(g, "versionCode 6", "versionCode ((System.getenv('KARMA_VERSION_BASE') ?: '200000').toInteger() + (System.getenv('GITHUB_RUN_NUMBER') ?: '0').toInteger() * 100 + (System.getenv('GITHUB_RUN_ATTEMPT') ?: '1').toInteger())")
edit(g, "versionName '0.2.4'", """versionName "${System.getenv('KARMA_VERSION_SERIES') ?: '2.0'}.${System.getenv('GITHUB_RUN_NUMBER') ?: '0'}.${System.getenv('GITHUB_RUN_ATTEMPT') ?: '1'}" """.rstrip())
edit(g, "dependencies {", "dependencies {\n    implementation 'androidx.media3:media3-transformer:1.5.1'")
m = app / "src/main/AndroidManifest.xml"
edit(m, 'android:label="@string/app_name"', 'android:label="KARMA VIDEO AI"')
edit(m, '        <service', '        <activity android:name="ai.karma.video.MainActivity" android:exported="false" android:theme="@android:style/Theme.Material.NoActionBar" />\n        <service')
k = app / "src/main/java/com/tiggy/qwenimage/MainActivity.kt"
edit(k, 'import com.tiggy.qwenimage.ui.QwenApp', 'import com.tiggy.qwenimage.ui.KarmaStudio\nimport com.tiggy.qwenimage.ui.QwenApp')
edit(k, '        enableEdgeToEdge()', '        viewModel.setDomain(com.tiggy.qwenimage.data.AppDomain.VideoStudio)\n        enableEdgeToEdge()')
edit(k, '                        QwenApp(viewModel, llmViewModel, decisionViewModel, hubViewModel, kbViewModel)',
     """                        KarmaStudio(appState, viewModel) {
                            QwenApp(viewModel, llmViewModel, decisionViewModel, hubViewModel, kbViewModel)
                        }""")
for name, package in [("KarmaStudio", "ui"), ("KarmaSongPanel", "ui"), ("KarmaBoardPanel", "ui"), ("KarmaClipPlan", "data"), ("KarmaRhythm", "data"), ("KarmaAudioAnalysis", "data"), ("KarmaVideoProfile", "data")]:
    shutil.copy2(karma / f"native-ui/{name}.kt", app / f"src/main/java/com/tiggy/qwenimage/{package}/{name}.kt")
# Disable upstream self-update entry point at the manifest level: this APK uses KARMA releases.
edit(m, '    <uses-permission android:name="android.permission.REQUEST_INSTALL_PACKAGES" />', '')
print("KARMA native source merge prepared")

# Conservative defaults for 12 GB-class devices; keep user controls available.
v = app / "src/main/java/com/tiggy/qwenimage/data/VideoModels.kt"
for old, new in [
    ("val numFrames: Int = 25,", "val numFrames: Int = 5,"),
    ("val width: Int = 480,", "val width: Int = 256,"),
    ("val height: Int = 832,", "val height: Int = 448,"),
    ('o.optInt("numFrames", 25)', 'o.optInt("numFrames", 5)'),
    ('o.optInt("width", 480)', 'o.optInt("width", 256)'),
    ('o.optInt("height", 832)', 'o.optInt("height", 448)'),
]:
    edit(v, old, new)
vm = app / "src/main/java/com/tiggy/qwenimage/QwenViewModel.kt"
edit(vm, ".getOrDefault(AppDomain.Conversation),", ".getOrDefault(AppDomain.VideoStudio),")
# Reuse the existing serial image queue, without altering the manual image editor's draft.
source = vm.read_text()
start = source.index("    fun enqueue() {")
end = source.index("    fun clearError()", start)
enqueue = source[start:end]
enqueue = enqueue.replace("    fun enqueue() {\n        val current = _state.value", """    fun enqueue() { enqueueImage(null) }

    fun storyboardReferenceSupported(): Boolean {
        val state = _state.value
        return state.imageBackend == ImageGenerationBackend.QwenLocal &&
            state.modelStatus?.let { it.ready && "image-edit" in it.manifest.features } == true
    }

    fun enqueueStoryboardImage(prompt: String, referencePath: String?): String? {
        require(prompt.isNotBlank())
        val reference = referencePath?.let(::File)
        if (referencePath != null && (reference?.isFile != true || !storyboardReferenceSupported())) {
            showTaskError(TaskDomain.Image, "Le modèle actuel ne permet pas de reprendre cette image de référence.")
            return null
        }
        return enqueueImage(prompt, reference?.let(Uri::fromFile))
    }

    private fun enqueueImage(storyboardPrompt: String?, reference: Uri? = null): String? {
        val state = _state.value
        val current = if (storyboardPrompt == null) state else state.copy(
            settings = state.settings.copy(prompt = storyboardPrompt,
                mode = if (reference != null) GenerationMode.ImageEdit else GenerationMode.TextToImage,
                transparent = false, inputUri = reference, inputUri2 = null),
            mossSettings = state.mossSettings.copy(prompt = storyboardPrompt),
            customSdSettings = state.customSdSettings.copy(prompt = storyboardPrompt, inputImageUri = null)
        )""")
enqueue = enqueue.replace("                    return\n", "                    return null\n")
for field in ("settings", "mossSettings", "customSdSettings"):
    enqueue = enqueue.replace(f"{field} = if (current.imageBackend", f"{field} = if (storyboardPrompt == null && current.imageBackend")
enqueue = enqueue.replace("        if (accepted) queue.trySend(job)", """        if (!accepted) return null
        if (queue.trySend(job).isFailure) {
            updateJob(job.id) { it.copy(state = "failed", error = "File de génération fermée") }
            return null
        }
        return job.id""")
assert "private fun enqueueImage" in enqueue and "return job.id" in enqueue
vm.write_text(source[:start] + enqueue + source[end:])


# Omni's pinned OpenCL backend supports Adreno and Intel. Route WAN on
# MT6989 (Dimensity 9300/9300+, Immortalis-G720) through its existing CPU path.
cli = app / "src/main/java/com/tiggy/qwenimage/engine/SdCliCommand.kt"
edit(cli, "internal fun buildSdCliVideoCommand(", '''internal fun useWanOpenCl(requested: Boolean, socModel: String, hardware: String): Boolean =
    requested && listOf(socModel, hardware).none {
        it.startsWith("mt6989", ignoreCase = true) ||
            it.contains("dimensity 9300", ignoreCase = true)
    }

internal fun buildSdCliVideoCommand(''')
e = app / "src/main/java/com/tiggy/qwenimage/engine/VideoEngine.kt"
edit(e, 'import android.net.Uri', 'import android.net.Uri\nimport android.os.Build')
edit(e, '            val useDiskStreaming = isMiniMaxH3 && settings.diskStreaming', '''            val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL.orEmpty() else ""
            val wanOpenClSupported = useWanOpenCl(true, socModel, Build.HARDWARE.orEmpty())
            val useOpenCl = settings.useOpenCl && (isMiniMaxH3 || wanOpenClSupported)
            val diskBackedWan = !isMiniMaxH3 && settings.modelId.isBlank() && !wanOpenClSupported
            val useDiskStreaming = (isMiniMaxH3 && settings.diskStreaming) || diskBackedWan''')
edit(e, '            val maxVramGb = if (useDiskStreaming)', '            val maxVramGb = if (isMiniMaxH3 && useDiskStreaming)')
edit(e, '            val effectiveVaeTiling = if (isMiniMaxH3) false else settings.vaeTiling',
     '            val effectiveVaeTiling = !isMiniMaxH3 && (settings.vaeTiling || diskBackedWan)')
edit(e, 'useOpenCl = settings.useOpenCl,', 'useOpenCl = useOpenCl,')
edit(e, 'add(if (settings.useOpenCl) "OpenCL DiT / CPU VAE" else "CPU")', '''add(when {
                    useOpenCl -> "OpenCL DiT / CPU VAE"
                    settings.useOpenCl -> "CPU (OpenCL incompatible avec ce GPU)"
                    else -> "CPU"
                })''')
edit(e, 'throw IOException(MemoryGuardrails.diagnoseNativeFailure(exitCode, detail, context))', '''throw IOException("Échec du moteur vidéo (code $exitCode).\\nMode : ${if (useOpenCl) "OpenCL" else "CPU"}\\n" +
                    MemoryGuardrails.diagnoseNativeFailure(exitCode, detail, context) +
                    "\\nJournal natif :\\n" + detail.takeLast(3500))''')
guard = app / "src/main/java/com/tiggy/qwenimage/engine/MemoryGuardrails.kt"
edit(guard, '            lower.contains("opencl") &&', '''            lower.contains("unsupported gpu") ->
                "Le moteur OpenCL embarqué ne prend pas en charge ce GPU. Utilisez le mode CPU."
            lower.contains("opencl") &&''')

test = app / "src/test/java/com/tiggy/qwenimage/engine/SdCliCommandTest.kt"
edit(test, '    @Test\n    fun addsFirstFrameOnlyWhenProvided()', '''    @Test
    fun runsWanOnCpuOnDimensity9300EvenWithOpenClEnabledInSettings() {
        assertFalse(useWanOpenCl(true, "MT6989Z", "unknown"))
        assertFalse(useWanOpenCl(true, "unknown", "mt6989"))
        assertFalse(useWanOpenCl(true, "Dimensity 9300+", "unknown"))
        assertTrue(useWanOpenCl(true, "SM8650", "qcom"))
        assertFalse(useWanOpenCl(false, "SM8650", "qcom"))

        val command = buildSdCliVideoCommand(
            options(frames = 5).copy(
                width = 256, height = 448, steps = 1,
                initImage = File("/cache/first.png"),
                useOpenCl = useWanOpenCl(true, "MT6989", "mt6989"),
                vaeTiling = true
            )
        )
        assertEquals("cpu", command.valueAfter("--backend"))
        assertEquals("5", command.valueAfter("--video-frames"))
        assertEquals("/cache/first.png", command.valueAfter("-i"))
        assertTrue(command.contains("--offload-to-cpu"))
        assertFalse(command.contains("--diffusion-fa"))
    }

    @Test
    fun buildsDiskBackedWanArgumentsWithoutTheGpuMemoryBudget() {
        val command = buildSdCliVideoCommand(
            options(frames = 5).copy(
                width = 256, height = 448, steps = 1,
                initImage = File("/cache/first.png"),
                useOpenCl = false, vaeTiling = true, diskStreaming = true
            )
        )
        assertEquals("disk", command.valueAfter("--params-backend"))
        assertEquals("cpu", command.valueAfter("--backend"))
        assertTrue(command.contains("--vae-tiling"))
        assertFalse(command.contains("--max-vram"))
        assertFalse(command.contains("--offload-to-cpu"))
    }

    @Test
    fun addsFirstFrameOnlyWhenProvided()''')

# Keep the reference and prompt available for retries and profile changes.
edit(vm, "                videoJobs = it.videoJobs + job,\n                videoSettings = it.videoSettings.copy(prompt = \"\", inputImageUri = null)",
     "                videoJobs = it.videoJobs + job")
edit(vm, "    fun setVideoPrompt(prompt: String)",
     """    fun applyKarmaVideoProfile(profile: com.tiggy.qwenimage.data.KarmaVideoProfile, warm: Boolean, fiveSeconds: Boolean = false) =
        updateVideoSettings { profile.applyTo(it, warm, fiveSeconds) }

    fun setVideoPrompt(prompt: String)""")

# Android decodes HEIC and applies the image orientation before handing a bounded PNG to WAN.
edit(e, "import android.graphics.Bitmap", "import android.graphics.Bitmap\nimport android.graphics.ImageDecoder")
edit(e, "copyReferenceImage(it, videoId)", "copyReferenceImage(it, videoId, maxOf(settings.width, settings.height))")
source = e.read_text()
start = source.index("    private fun copyReferenceImage(")
end = source.index("    private fun ensureThumbnail(", start)
e.write_text(source[:start] + """    private fun copyReferenceImage(uri: Uri, videoId: String, outputSide: Int): File {
        val target = File(context.cacheDir, "video-init-$videoId.png")
        val maxSide = (outputSide * 2).coerceIn(512, 2048)
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = maxOf(info.size.width, info.size.height)
            if (longest > maxSide) {
                decoder.setTargetSize(
                    (info.size.width * maxSide.toLong() / longest).toInt().coerceAtLeast(1),
                    (info.size.height * maxSide.toLong() / longest).toInt().coerceAtLeast(1)
                )
            }
        }
        try {
            FileOutputStream(target).use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                    "Impossible de préparer la photo pour WAN."
                }
            }
            return target
        } catch (error: Throwable) {
            target.delete()
            throw error
        } finally {
            bitmap.recycle()
        }
    }

""" + source[end:])

upstream_ui = app / "src/main/java/com/tiggy/qwenimage/ui/QwenApp.kt"
edit(upstream_ui, """    LaunchedEffect(Unit) {
        AppUpdateManager.autoCheckOnce(context)
    }

""", "")
profile_test = app / "src/test/java/com/tiggy/qwenimage/data/KarmaVideoProfileTest.kt"
profile_test.parent.mkdir(parents=True, exist_ok=True)
shutil.copy2(karma / "native-ui/KarmaVideoProfileTest.kt", profile_test)

worker = app / "src/main/java/com/tiggy/qwenimage/engine/InferenceWorkerClient.kt"
edit(worker, 'import android.content.ComponentName', 'import android.app.ActivityManager\nimport android.app.ApplicationExitInfo\nimport android.content.ComponentName')
edit(worker, 'import android.os.Bundle', 'import android.os.Build\nimport android.os.Bundle')
edit(worker, '        val completion = CompletableDeferred<Int>()', '        val startedAt = System.currentTimeMillis()\n        val completion = CompletableDeferred<Int>()')
edit(worker, 'else IOException("推理进程异常中止（可能因内存不足被系统回收）")',
     'else IOException(workerExitMessage(startedAt))')
edit(worker, 'else IOException("推理进程已退出")', 'else IOException(workerExitMessage(startedAt))')
edit(worker, '    private fun sendCancel(remote: Messenger)', '''    private fun workerExitMessage(startedAt: Long): String {
        val exit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val manager = appContext.getSystemService(ActivityManager::class.java)
                manager?.getHistoricalProcessExitReasons(appContext.packageName, 0, 8)?.firstOrNull {
                    it.processName == appContext.packageName + ":engine" && it.timestamp >= startedAt
                }
            }.getOrNull()
        } else null
        return when (exit?.reason) {
            ApplicationExitInfo.REASON_LOW_MEMORY -> "Android a arrêté le moteur local par manque de mémoire."
            ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE ->
                "Le moteur local s’est arrêté à la suite d’une erreur interne."
            else -> "Le processus du moteur local s’est arrêté. Android ne précise pas la cause."
        }
    }

    private fun sendCancel(remote: Messenger)''')

# Keep the sequence option on a single job. Advanced single-clip controls keep their existing flow.
shutil.copy2(karma / "native-ui/WanSequence.kt", e.parent / "WanSequence.kt")
shutil.copy2(karma / "native-ui/WanDurationPlan.kt", e.parent / "WanDurationPlan.kt")
edit(v, '''data class VideoJob(
    val id: String = UUID.randomUUID().toString(),''', '''data class VideoJob(
    val id: String = UUID.randomUUID().toString(),
    val wanFiveSeconds: Boolean = false,
    val wanDurationSeconds: Int = 5,''')
edit(vm, '''    fun startVideoGeneration() {
        if (rejectIfBusy(TaskDomain.Video)) return''', '''    fun startVideoGeneration() = startVideoGeneration(false)

    fun startVideoGeneration(fiveSeconds: Boolean, durationSeconds: Int = 5) {
        if (rejectIfBusy(TaskDomain.Video)) return''')
edit(vm, '''        val job = VideoJob(
            id = UUID.randomUUID().toString(),''', '''        val job = VideoJob(
            id = UUID.randomUUID().toString(),
            wanFiveSeconds = fiveSeconds,
            wanDurationSeconds = durationSeconds.coerceIn(1, 180),''')

edit(e, 'import android.os.Build', 'import android.os.Build\nimport android.os.PowerManager')
edit(e, 'import android.graphics.ImageDecoder', 'import android.graphics.ImageDecoder\nimport com.tiggy.qwenimage.data.ResumableHttpDownloader\nimport java.security.MessageDigest')
edit(e, '        val worker = InferenceWorkerClient(context)\n', '')
edit(e, '''                fallbackDuration = settings.numFrames.toFloat() / effectiveFps,''', '''                fallbackDuration = if (job.wanFiveSeconds) job.wanDurationSeconds.toFloat() else settings.numFrames.toFloat() / effectiveFps,''')
edit(e, '''            val command = buildSdCliVideoCommand(options)
''', '')
video_source = e.read_text()
render_start = video_source.index('            activeWorker = worker')
render_end = video_source.index('            if (outputFile.exists()', render_start)
render_body = video_source[render_start:render_end]
render_body = '\n'.join(line[4:] if line.startswith('    ') else line for line in render_body.splitlines())
render_body = (render_body.replace('jobId = videoId,', 'jobId = jobId,')
                          .replace('partialFile.length()', 'options.output.length()')
                          .replace('if (useOpenCl)', 'if (options.useOpenCl)'))
video_source = video_source[:render_start] + """            if (job.wanFiveSeconds) {
                renderWanSequence(settings, options, videoId, job.wanDurationSeconds, onUpdate)
            } else {
                renderNativeVideo(options, videoId, onUpdate)
            }
""" + video_source[render_end:]
insertion = video_source.index('    private data class ResolvedVideoWeights(')
e.write_text(video_source[:insertion] + """    private suspend fun renderNativeVideo(
        options: SdCliVideoOptions,
        jobId: String,
        onUpdate: (EngineUpdate) -> Unit
    ) {
        val worker = InferenceWorkerClient(context)
        val command = buildSdCliVideoCommand(options)
""" + render_body + """
    }

    private suspend fun renderWanSequence(
        settings: VideoSettings,
        options: SdCliVideoOptions,
        videoId: String,
        durationSeconds: Int,
        onUpdate: (EngineUpdate) -> Unit
    ) {
        require(settings.modelId.isBlank() && options.arch == VideoModelArch.WAN)
        require(settings.fps == WanSequence.FPS && settings.numFrames == WanSequence.SEGMENT_FRAMES)
        val op = currentCoroutineContext()
        val reference = requireNotNull(options.initImage) { "Choisis une photo pour démarrer la séquence." }
        val recipe = settings.copy(inputImageUri = null, threads = 4).toJson().toString()
        val referenceHash = ResumableHttpDownloader.sha256(reference, op)
        val key = MessageDigest.getInstance("SHA-256")
            .digest(("wan-sequence-v3:" + durationSeconds + ":" + referenceHash + ":" + recipe).toByteArray())
            .joinToString("") { "%02x".format(it) }
        val work = File(context.filesDir, "wan_sequence_pending/$key")
        check(work.isDirectory || work.mkdirs()) { "Impossible de créer le dossier de reprise WAN." }
        val plan = WanDurationPlan.plan(durationSeconds)
        val segments = plan.map { File(work, "segment-${it.index}.webm") }
        val bridge = File(work, "dernier.png")
        try {
            for ((index, segment) in segments.withIndex()) {
                op.ensureActive()
                if (cancelRequested) throw CancellationException("Génération arrêtée.")
                val label = "Segment ${index + 1}/${plan.size}"
                val span = 0.94f / plan.size
                onUpdate(EngineUpdate(index * span, label))
                val frames = plan[index].renderFrames
                if (WanSequence.isComplete(segment, frames, needsOverlap = index > 0)) continue
                // Later clips depend on this frame. Discard them now in case rendering is interrupted again.
                for (stale in segments.subList(index + 1, segments.size)) {
                    if (stale.exists()) check(stale.delete()) { "Impossible de nettoyer un raccord WAN obsolète." }
                }
                if (segment.exists()) check(segment.delete()) { "Impossible de nettoyer le segment incomplet." }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val thermal = context.getSystemService(PowerManager::class.java)?.currentThermalStatus
                    check(thermal == null || thermal < PowerManager.THERMAL_STATUS_SEVERE) {
                        "Le téléphone est trop chaud. Les segments terminés seront réutilisés au prochain essai avec les mêmes réglages."
                    }
                }
                val firstFrame = if (index == 0) reference else bridge.also {
                    WanSequence.saveLastFrame(segments[index - 1], it)
                }
                val pending = File(work, "segment-$index.part.webm")
                pending.delete()
                try {
                    // Each segment starts from the last generated image. Keep the same shot and motion prompt.
                    renderNativeVideo(
                        options.copy(
                            output = pending,
                            initImage = firstFrame,
                            frames = frames,
                            seed = settings.seed xor index.toLong()
                        ),
                        "$videoId-$index"
                    ) { update ->
                        onUpdate(update.copy(progress = update.progress?.let { (index + it) * span }, stage = label))
                    }
                    check(WanSequence.isComplete(pending, frames, needsOverlap = index > 0)) {
                        "WAN n’a pas produit un segment complet. Réessaie avec les mêmes réglages pour reprendre."
                    }
                    check(!segment.exists() && pending.renameTo(segment)) { "Impossible de garder le segment terminé." }
                    // The bound native service shuts down 250 ms after releasing its client.
                    // Let it reclaim the memory-mapped weights before binding the next worker.
                    if (index < segments.lastIndex) kotlinx.coroutines.delay(750)
                } finally {
                    pending.delete()
                }
            }
            onUpdate(EngineUpdate(0.96f, "Assemblage des segments"))
            WanSequence.join(segments, options.output, plan) {
                op.ensureActive()
                if (cancelRequested) throw CancellationException("Assemblage arrêté.")
            }
            work.deleteRecursively()
        } finally {
            bridge.delete()
        }
    }

""" + video_source[insertion:])

edit(g, "        minSdk 28", "        minSdk 28\n        testInstrumentationRunner 'androidx.test.runner.AndroidJUnitRunner'")
edit(g, "    testImplementation 'junit:junit:4.13.2'",
     """    testImplementation 'junit:junit:4.13.2'
    androidTestImplementation 'androidx.test:runner:1.6.2'
    androidTestImplementation 'androidx.test.ext:junit:1.2.1'""")
sequence_test = app / "src/androidTest/java/com/tiggy/qwenimage/engine/WanSequenceAndroidTest.kt"
sequence_test.parent.mkdir(parents=True, exist_ok=True)
shutil.copy2(karma / "native-ui/WanSequenceAndroidTest.kt", sequence_test)

# Device measurements use public Android APIs and contain numbers and run identifiers only.
edit(e, 'import android.net.Uri', 'import android.net.Uri\nimport ai.karma.video.KarmaMeasurements')
edit(e, """        cancelRequested = false
        try {
            currentCoroutineContext().ensureActive()""", """        cancelRequested = false
        val measure = KarmaMeasurements.start(context, "video_generation", org.json.JSONObject()
            .put("job_id", job.id).put("steps", job.settings.steps)
            .put("requested_width", job.settings.width).put("requested_height", job.settings.height)
            .put("requested_seconds", if (job.wanFiveSeconds) job.wanDurationSeconds else org.json.JSONObject.NULL))
        var outcome = "error"
        var metricsOutput: org.json.JSONObject? = null
        try {
            currentCoroutineContext().ensureActive()""")
edit(e, """            executeOnDevice(job, onUpdate)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            if (cancelRequested) throw CancellationException("已取消视频生成") else throw error
        } finally {
            cancelRequested = false""", """            executeOnDevice(job, onUpdate).also { item ->
                metricsOutput = KarmaMeasurements.video(context, Uri.fromFile(File(item.videoPath)))
                    .put("render_id", item.id).put("engine_fps", item.fps)
                outcome = "ok"
            }
        } catch (error: CancellationException) {
            outcome = "cancelled"
            throw error
        } catch (error: Throwable) {
            if (cancelRequested) {
                outcome = "cancelled"
                throw CancellationException("已取消视频生成")
            }
            throw error
        } finally {
            measure.finish(outcome, metricsOutput)
            cancelRequested = false""")
service = e.parent / "InferenceWorkerService.kt"
edit(service, "import android.app.Service", "import android.app.Service\nimport ai.karma.video.KarmaMeasurements")
edit(service, "    private fun handleRun(msg: Message)", """    @Volatile private var activeMeasurement: KarmaMeasurements.Span? = null

    private fun handleRun(msg: Message)""")
edit(service, 'Log.i(TAG, "Cancel requested;', 'activeMeasurement?.finish("cancelled", null)\n                        Log.i(TAG, "Cancel requested;')
edit(service, """        Thread({
            try {""", """        Thread({
            fun argument(flag: String): String? =
                args.indexOf(flag).takeIf { it >= 0 }?.let { args.getOrNull(it + 1) }
            val kind = when {
                engine == InferenceWorkerProtocol.ENGINE_YUE2 -> "music"
                argument("-M") == "vid_gen" -> "video"
                else -> "image"
            }
            val metrics = org.json.JSONObject().put("render_id", jobId).put("engine", engine).put("kind", kind)
            val backend = argument("--backend")
            when {
                backend == "cpu" -> metrics.put("backend", "cpu")
                backend == "opencl" || backend?.contains("GPUOpenCL") == true -> metrics.put("backend", "opencl")
                backend == "vulkan" -> metrics.put("backend", "vulkan")
            }
            mapOf("-W" to "width", "-H" to "height", "-t" to "threads", "--steps" to "steps",
                "--video-frames" to "requested_frames").forEach { (flag, field) ->
                argument(flag)?.toIntOrNull()?.let { metrics.put(field, it) }
            }
            val measurement = KarmaMeasurements.start(this, "native_inference", metrics)
            activeMeasurement = measurement
            try {""")
edit(service, """                val doneMsg = Message.obtain(null, InferenceWorkerProtocol.MSG_COMPLETED)""", """                measurement.finish(if (exitCode == 0) "ok" else "error", org.json.JSONObject().put("exit_code", exitCode))
                val doneMsg = Message.obtain(null, InferenceWorkerProtocol.MSG_COMPLETED)""")
edit(service, """                jobRunning.set(false)
            }
        }, "omni-engine-""", """                measurement.finish("error", null)
                activeMeasurement = null
                jobRunning.set(false)
            }
        }, "omni-engine-""")

edit(k, "import com.tiggy.qwenimage.ui.KarmaStudio", "import com.tiggy.qwenimage.ui.KarmaStudio\nimport androidx.core.view.doOnPreDraw\nimport ai.karma.video.KarmaMeasurements")
edit(k, """    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)""", """    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val startup = if (savedInstanceState == null)
            KarmaMeasurements.start(this, "activity_create_to_pre_draw", null) else null
        window.decorView.doOnPreDraw { startup?.finish("ok", null) }""")
