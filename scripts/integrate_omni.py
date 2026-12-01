#!/usr/bin/env python3
"""Merge the pinned Omni source into a single KARMA APK build tree."""
from pathlib import Path
import os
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
s = dst.read_text()
start = s.index('local.setOnClickListener(')
end = s.index('edit.setOnClickListener', start)
s = s[:start] + 'local.setOnClickListener(v->{Intent i=new Intent();i.setClassName(this,"com.tiggy.qwenimage.MainActivity");startActivity(i);});' + s[end:]
listener = 'edit.setOnClickListener(v->{if(exporting)return;'
edit_launcher = s.index("open.setOnClickListener", s.index(listener))
s = s[:edit_launcher] + 'if(getIntent().getBooleanExtra("karma_montage",false))edit.post(edit::performClick);' + s[edit_launcher:]
dst.write_text(s)
shutil.copytree(karma / "app/src/main/assets", app / "src/main/assets", dirs_exist_ok=True)
shutil.copytree(karma / "docs/web", app / "src/main/assets", dirs_exist_ok=True)
for name in ("LocalImageEngine.java", "Sd15AutoProvision.java"):
    shutil.copy2(src.parent / name, dst.parent / name)
shutil.copytree(karma / "recovered/mobilei2v/native/mnnarm64/src", app / "src/main/java", dirs_exist_ok=True, ignore=shutil.ignore_patterns("*.cpp", "*.hpp"))
# Preserve recovered binaries in the source staging tree. Omni already imports
# its own MNN runtime through CMake; do not overwrite or duplicate that ABI.
# The recovered JNI bridge is retained but not packaged until ABI parity is tested.
shutil.copytree(karma / "app/src/main/jniLibs", omni / "karma-recovered-native", dirs_exist_ok=True)
g = app / "build.gradle"
scenes_edition = os.getenv("KARMA_STUDIO_SCENES") == "true"
studio_package = "ai.karma.video.ltx.studio.scenes" if scenes_edition else "ai.karma.video.ltx.studio"
edit(g, "applicationId 'com.tiggy.omnipocket'", f"applicationId '{studio_package}'")
edit(g, "versionCode 6", "versionCode (200000 + (System.getenv('GITHUB_RUN_NUMBER') ?: '0').toInteger() * 100 + (System.getenv('GITHUB_RUN_ATTEMPT') ?: '1').toInteger())")
edit(g, "versionName '0.2.4'", 'versionName "2.0.' + '${System.getenv(\'GITHUB_RUN_NUMBER\') ?: \'0\'}.${System.getenv(\'GITHUB_RUN_ATTEMPT\') ?: \'1\'}"')
edit(g, "dependencies {", "dependencies {\n    implementation 'androidx.media3:media3-transformer:1.5.1'")
m = app / "src/main/AndroidManifest.xml"
studio_label = "KARMA Studio Scènes" if scenes_edition else "KARMA VIDEO AI Studio"
edit(m, 'android:label="@string/app_name"', f'android:label="{studio_label}"')
edit(m, '        <service', '        <activity android:name="ai.karma.video.MainActivity" android:exported="false" android:theme="@android:style/Theme.Material.NoActionBar" />\n        <service')
k = app / "src/main/java/com/tiggy/qwenimage/MainActivity.kt"
edit(k, 'import com.tiggy.qwenimage.ui.QwenApp', 'import com.tiggy.qwenimage.ui.KarmaStudio\nimport com.tiggy.qwenimage.ui.QwenApp')
edit(k, '        enableEdgeToEdge()', '        viewModel.setDomain(com.tiggy.qwenimage.data.AppDomain.VideoStudio)\n        enableEdgeToEdge()')
edit(k, '                        QwenApp(viewModel, llmViewModel, decisionViewModel, hubViewModel, kbViewModel)',
     """                        KarmaStudio(appState, viewModel) {
                            QwenApp(viewModel, llmViewModel, decisionViewModel, hubViewModel, kbViewModel)
                        }""")
for name, package in [("KarmaStudio", "ui"), ("KarmaVideoProfile", "data"), ("LtxPreview", "engine"), ("KarmaSceneExport", "engine")]:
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
edit(v, '''data class VideoJob(
    val id: String = UUID.randomUUID().toString(),''', '''data class VideoJob(
    val id: String = UUID.randomUUID().toString(),
    val wanFiveSeconds: Boolean = false,''')
edit(vm, '''    fun startVideoGeneration() {
        if (rejectIfBusy(TaskDomain.Video)) return''', '''    fun startVideoGeneration() = startVideoGeneration(false)

    fun startVideoGeneration(fiveSeconds: Boolean) {
        if (rejectIfBusy(TaskDomain.Video)) return''')
edit(vm, '''        val job = VideoJob(
            id = UUID.randomUUID().toString(),''', '''        val job = VideoJob(
            id = UUID.randomUUID().toString(),
            wanFiveSeconds = fiveSeconds,''')

edit(e, 'import android.os.Build', 'import android.os.Build\nimport android.os.PowerManager')
edit(e, 'import android.graphics.ImageDecoder', 'import android.graphics.ImageDecoder\nimport com.tiggy.qwenimage.data.ResumableHttpDownloader\nimport java.security.MessageDigest')
edit(e, '        val worker = InferenceWorkerClient(context)\n', '')
edit(e, '''                fallbackDuration = settings.numFrames.toFloat() / effectiveFps,''', '''                fallbackDuration = if (job.wanFiveSeconds) 5f else settings.numFrames.toFloat() / effectiveFps,''')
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
                renderWanSequence(settings, options, videoId, onUpdate)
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
        onUpdate: (EngineUpdate) -> Unit
    ) {
        require(settings.modelId.isBlank() && options.arch == VideoModelArch.WAN)
        require(settings.fps == WanSequence.FPS && settings.numFrames == WanSequence.SEGMENT_FRAMES)
        val op = currentCoroutineContext()
        val reference = requireNotNull(options.initImage) { "Choisis une photo pour démarrer la séquence." }
        val recipe = settings.copy(inputImageUri = null, threads = 4).toJson().toString()
        val referenceHash = ResumableHttpDownloader.sha256(reference, op)
        val key = MessageDigest.getInstance("SHA-256")
            .digest(("wan-sequence-v1:" + referenceHash + ":" + recipe).toByteArray())
            .joinToString("") { "%02x".format(it) }
        val work = File(context.filesDir, "wan_sequence_pending/$key")
        check(work.isDirectory || work.mkdirs()) { "Impossible de créer le dossier de reprise WAN." }
        val segments = (0 until WanSequence.SEGMENTS).map { File(work, "segment-$it.webm") }
        val bridge = File(work, "dernier.png")
        try {
            for ((index, segment) in segments.withIndex()) {
                op.ensureActive()
                if (cancelRequested) throw CancellationException("Génération arrêtée.")
                val label = "Segment ${index + 1}/${WanSequence.SEGMENTS}"
                val span = 0.94f / WanSequence.SEGMENTS
                onUpdate(EngineUpdate(index * span, label))
                val frames = if (index == segments.lastIndex) WanSequence.FINAL_SEGMENT_FRAMES else WanSequence.SEGMENT_FRAMES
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
            WanSequence.join(segments, options.output) {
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

# Draft and final jobs reuse the same native worker, model pack and cancellation path.
shutil.copy2(karma / "native-ui/WanBoard.kt", e.parent / "WanBoard.kt")
edit(v, "    val wanFiveSeconds: Boolean = false,", """    val wanFiveSeconds: Boolean = false,
    val karmaDraft: Boolean = false,
    val karmaEndPhoto: Uri? = null,
    val karmaAnchors: List<File> = emptyList(),
    val karmaDuration: Int = 0,""")
edit(e, '        val outputFile = File(videoDir, "$videoId.webm")\n        val partialFile = File(videoDir, "$videoId.part.webm")', '''        val outputDir = if (job.karmaDraft) context.cacheDir else videoDir
        val outputFile = File(outputDir, "$videoId.webm")
        val partialFile = File(outputDir, "$videoId.part.webm")
        var endImageFile: File? = null''')
edit(e, '            val effectiveFps = if (isMiniMaxH3) 24 else settings.fps', '''            endImageFile = job.karmaEndPhoto?.let {
                copyReferenceImage(it, "$videoId-end", maxOf(settings.width, settings.height))
            }
            val effectiveFps = if (isMiniMaxH3) 24 else settings.fps''')
edit(e, '                initImage = initImageFile,', '''                initImage = initImageFile,
                endImage = endImageFile,''')
edit(e, '            if (job.wanFiveSeconds) {\n                renderWanSequence', '''            if (job.karmaAnchors.isNotEmpty()) {
                renderApprovedBoard(job, options, videoId, onUpdate)
            } else if (job.wanFiveSeconds) {
                renderWanSequence''')
edit(e, '            val item = createItem(', '''            if (job.karmaDraft) {
                return VideoItem(id = videoId, prompt = settings.prompt, videoPath = outputFile.absolutePath)
            }

            val item = createItem(''')
edit(e, 'fallbackDuration = if (job.wanFiveSeconds) 5f else settings.numFrames.toFloat() / effectiveFps,', '''fallbackDuration = when {
                    job.karmaDuration > 0 -> job.karmaDuration.toFloat()
                    job.wanFiveSeconds -> 5f
                    else -> settings.numFrames.toFloat() / effectiveFps
                },''')
edit(e, '            initImageFile?.delete()', '            initImageFile?.delete()\n            endImageFile?.delete()')
edit(e, '    private data class ResolvedVideoWeights(', '''    private suspend fun renderApprovedBoard(
        job: VideoJob,
        options: SdCliVideoOptions,
        videoId: String,
        onUpdate: (EngineUpdate) -> Unit
    ) {
        require(options.arch == VideoModelArch.WAN && options.fps == WanBoard.FINAL_FPS)
        require(job.karmaAnchors.size == WanBoard.POSE_COUNT && job.karmaDuration in listOf(2, 4))
        val operation = currentCoroutineContext()
        val segmentCount = job.karmaAnchors.size - 1
        val framesPerSegment = job.karmaDuration * WanBoard.FINAL_FPS / segmentCount
        val work = File(context.cacheDir, "$videoId-segments")
        check(work.mkdirs()) { "Impossible de préparer les séquences." }
        try {
            val segments = job.karmaAnchors.zipWithNext().mapIndexed { index, (first, last) ->
                operation.ensureActive()
                if (cancelRequested) throw CancellationException("Génération arrêtée.")
                check(context.getSystemService(PowerManager::class.java)?.currentThermalStatus
                    ?.let { it < PowerManager.THERMAL_STATUS_SEVERE } != false) {
                    "Le téléphone est trop chaud. Laisse-le refroidir avant de relancer."
                }
                val segment = File(work, "segment-$index.webm")
                val stage = "Segment ${index + 1}/$segmentCount"
                val span = 0.94f / segmentCount
                onUpdate(EngineUpdate(index * span, stage))
                renderNativeVideo(
                    options.copy(
                        output = segment, initImage = first, endImage = last,
                        frames = framesPerSegment + 1, seed = options.seed xor index.toLong()
                    ),
                    "$videoId-$index"
                ) { update ->
                    onUpdate(update.copy(progress = update.progress?.let { (index + it) * span }, stage = stage))
                }
                check(WanSequence.isComplete(segment, framesPerSegment + 1, needsOverlap = true)) {
                    "Le moteur a produit un segment incomplet."
                }
                if (index + 1 < segmentCount) kotlinx.coroutines.delay(750)
                segment
            }
            onUpdate(EngineUpdate(0.96f, "Assemblage des segments"))
            WanSequence.join(
                segments, options.output, options.fps,
                List(segmentCount) { framesPerSegment }, skipFirst = true
            ) {
                operation.ensureActive()
                if (cancelRequested) throw CancellationException("Génération arrêtée.")
            }
        } finally {
            work.deleteRecursively()
        }
    }

    private data class ResolvedVideoWeights(''')
# Board work participates in the existing task arbitration and notification lifecycle.
edit(vm, '    fun startVideoGeneration() = startVideoGeneration(false)', '''    internal val karmaBoard = MutableStateFlow<com.tiggy.qwenimage.engine.WanBoard?>(null)
    internal val karmaProjects = MutableStateFlow<List<WanBoard>>(emptyList())
    private var karmaDraftJob: kotlinx.coroutines.Job? = null
    private val karmaBoardRoot: File
        get() = File(getApplication<Application>().filesDir, "wan-boards")

    internal fun refreshKarmaProjects() {
        viewModelScope.launch(Dispatchers.IO) {
            karmaProjects.value = WanBoard.loadProjects(karmaBoardRoot)
        }
    }

    internal fun openKarmaProject(board: WanBoard) {
        if (_state.value.activeTask != null) return
        setVideoInputImage(board.reference)
        setVideoPrompt(board.prompt)
        karmaBoard.value = board
    }

    internal fun retainKarmaPhoto(uri: Uri) {
        runCatching {
            getApplication<Application>().contentResolver.takePersistableUriPermission(
                uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    internal fun prepareKarmaLtxBoard(previous: WanBoard? = null, nextPrompt: String = "") {
        if (rejectIfBusy(TaskDomain.Video)) return
        val current = _state.value.videoSettings
        if (previous != null && !previous.isLtx) return
        val reference = previous?.let { Uri.fromFile(it.poses.last()) } ?: current.inputImageUri ?: return
        val prompt = if (previous == null) current.prompt else nextPrompt
        if (prompt.isBlank()) return
        val id = UUID.randomUUID().toString()
        if (!beginTask(TaskDomain.Video, id, VideoBackend.CloudLtx, "Préparation de la photo")) return
        karmaDraftJob = viewModelScope.launch(Dispatchers.IO) {
            val directory = File(karmaBoardRoot, id)
            val photo = File(directory, "source.tmp.png")
            val clip = File(directory, "ltx-draft.mp4")
            var saved = false
            try {
                check(directory.mkdirs()) { "Impossible de préparer le projet." }
                if (previous == null) {
                    videoEngine.saveBoardPose(reference, photo, 512)
                } else {
                    previous.saveNextDraft(prompt)
                    previous.poses.last().copyTo(photo)
                }
                val frames = LtxPreview.render(photo, prompt.trim(), clip) { stage ->
                    updateTask(TaskDomain.Video, id) { it.copy(status = stage) }
                }
                val operation = currentCoroutineContext()
                val poses = WanBoard.extract(clip, directory, frames, 24, requireVisibleMotion = true) {
                    operation.ensureActive()
                }
                operation.ensureActive()
                val board = WanBoard(
                    reference, null, prompt, poses, isLtx = true,
                    parentProjectId = previous?.projectId,
                    sceneNumber = (previous?.sceneNumber ?: 0) + 1
                )
                board.save()
                saved = true
                if (previous != null) {
                    setVideoInputImage(reference)
                    setVideoPrompt(prompt)
                }
                karmaBoard.value = board
                refreshKarmaProjects()
                finishTask(TaskDomain.Video, id) {
                    it.copy(progress = 100, status = "Planche prête", error = null, resultPath = null)
                }
            } catch (error: Exception) {
                val cancelled = error is CancellationException || !currentCoroutineContext().isActive
                finishTask(TaskDomain.Video, id) {
                    it.copy(
                        status = if (cancelled) "Aperçu arrêté" else "Aperçu indisponible",
                        error = if (cancelled) null else error.localizedMessage,
                        resultPath = null
                    )
                }
            } finally {
                photo.delete()
                if (!saved) directory.deleteRecursively()
            }
        }
    }

    internal fun keepKarmaLtxBoard() {
        val board = karmaBoard.value ?: return
        val current = _state.value.videoSettings
        if (board.reference != current.inputImageUri || board.prompt != current.prompt) return
        val pending = board.pendingLtxClip ?: return
        val id = UUID.randomUUID().toString()
        if (!beginTask(TaskDomain.Video, id, VideoBackend.CloudLtx, "Enregistrement de la création")) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val item = videoEngine.keepLtxPreview(pending, board.directory.name, current)
                _state.update { state ->
                    state.copy(videoGallery = listOf(item) + state.videoGallery.filter { it.id != item.id })
                }
                finishTask(TaskDomain.Video, id) {
                    it.copy(status = "Création prête", error = null, resultPath = item.videoPath)
                }
            } catch (error: Exception) {
                finishTask(TaskDomain.Video, id) {
                    it.copy(status = "Enregistrement impossible", error = error.localizedMessage, resultPath = null)
                }
            }
        }
    }

    internal fun prepareKarmaBoard(lastPhoto: Uri?) {
        if (rejectIfBusy(TaskDomain.Video)) return
        val current = _state.value.videoSettings
        val reference = current.inputImageUri ?: return
        val settings = current.copy(
            modelId = "", width = 256, height = 448, numFrames = WanBoard.PREVIEW_FRAMES,
            fps = WanBoard.PREVIEW_FPS, steps = 4, threads = 4, cfgScale = 1f, shift = 5f
        )
        val id = UUID.randomUUID().toString()
        val stage = "Calcul des poses"
        if (!beginTask(TaskDomain.Video, id, VideoBackend.LocalWan, stage)) return
        karmaDraftJob = viewModelScope.launch(Dispatchers.IO) {
            val directory = File(karmaBoardRoot, id)
            var preview: File? = null
            var saved = false
            try {
                inferenceCoordinator.evictOthers("qwen")
                invalidateEngine()
                val job = VideoJob(id = id, settings = settings, karmaDraft = true, karmaEndPhoto = lastPhoto)
                preview = File(videoEngine.executeGeneration(job) { update ->
                    updateTask(TaskDomain.Video, id) {
                        it.copy(progress = update.progress?.let { progress -> (progress * 90).toInt() }, status = stage)
                    }
                }.videoPath)
                val operation = currentCoroutineContext()
                val poses = WanBoard.extract(preview, directory) { operation.ensureActive() }
                videoEngine.saveBoardPose(reference, poses.first())
                if (lastPhoto != null) videoEngine.saveBoardPose(lastPhoto, poses.last())
                operation.ensureActive()
                val board = WanBoard(reference, lastPhoto, current.prompt, poses)
                board.save()
                saved = true
                karmaBoard.value = board
                finishTask(TaskDomain.Video, id) {
                    it.copy(progress = 100, status = "Planche prête", error = null, resultPath = null)
                }
            } catch (error: Exception) {
                finishTask(TaskDomain.Video, id) {
                    it.copy(
                        status = if (error is CancellationException) "Planche arrêtée" else "Échec de la planche",
                        error = if (error is CancellationException) null else error.localizedMessage,
                        resultPath = null
                    )
                }
            } finally {
                preview?.delete()
                if (!saved) directory.deleteRecursively()
            }
        }
    }

    internal fun replaceKarmaPose(index: Int, uri: Uri) {
        val board = karmaBoard.value ?: return
        if (index !in board.poses.indices || _state.value.activeTask != null) return
        val target = File(board.poses[index].parentFile, "pose-$index-${UUID.randomUUID()}.png")
        val id = UUID.randomUUID().toString()
        if (!beginTask(TaskDomain.Video, id, VideoBackend.LocalWan, "Import de la pose")) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                videoEngine.saveBoardPose(uri, target)
                val updated = board.copy(poses = board.poses.toMutableList().apply { set(index, target) })
                updated.save()
                karmaBoard.value = updated
                board.poses[index].delete()
            } catch (error: Exception) {
                target.delete()
                if (error is CancellationException) throw error
                showTaskError(TaskDomain.Video, error.localizedMessage ?: "Impossible de remplacer la pose.")
            } finally {
                finishTask(TaskDomain.Video, id) { it.copy(progress = null, resultPath = null) }
            }
        }
    }

    internal fun renderKarmaBoard(duration: Int, warm: Boolean) {
        val board = karmaBoard.value ?: return
        val current = _state.value.videoSettings
        if (board.reference != current.inputImageUri || board.prompt != current.prompt) return
        if (duration != 2 && duration != 4) return
        val settings = current.copy(
            modelId = "", width = 256, height = 448, steps = 4, cfgScale = 1f, shift = 5f,
            fps = WanBoard.FINAL_FPS, numFrames = duration * 8 + 1, threads = if (warm) 3 else 4
        )
        startVideoGeneration(false, settings, board.poses, duration)
    }

    fun startVideoGeneration() = startVideoGeneration(false)''')
edit(vm, 'import kotlinx.coroutines.isActive', 'import kotlinx.coroutines.isActive\nimport kotlinx.coroutines.ensureActive\nimport com.tiggy.qwenimage.engine.WanBoard\nimport com.tiggy.qwenimage.engine.LtxPreview')
edit(vm, '''    fun startVideoGeneration(fiveSeconds: Boolean) {
        if (rejectIfBusy(TaskDomain.Video)) return
        val settings = _state.value.videoSettings''', '''    fun startVideoGeneration(fiveSeconds: Boolean) =
        startVideoGeneration(fiveSeconds, _state.value.videoSettings)

    private fun startVideoGeneration(
        fiveSeconds: Boolean, settings: VideoSettings,
        anchors: List<File> = emptyList(), duration: Int = 0
    ) {
        if (rejectIfBusy(TaskDomain.Video)) return''')
edit(vm, '        val isMiniMaxH3 = isActiveVideoMiniMaxH3()\n        runCatching { settings.validateOnDevice', '        val isMiniMaxH3 = isMiniMaxH3Model(settings.modelId)\n        runCatching { settings.validateOnDevice')
edit(vm, '            wanFiveSeconds = fiveSeconds,', '            wanFiveSeconds = fiveSeconds,\n            karmaAnchors = anchors,\n            karmaDuration = duration,')
edit(vm, '    fun cancelVideoGeneration() {\n        videoEngine.cancelGeneration()', '''    fun cancelVideoGeneration() {
        karmaDraftJob?.cancel()
        videoEngine.cancelGeneration()''')
edit(e, '''        val target = File(context.cacheDir, "video-init-$videoId.png")
        val maxSide''', '''        val target = File(context.cacheDir, "video-init-$videoId.png")
        saveBoardPose(uri, target, outputSide)
        return target
    }

    internal fun saveBoardPose(uri: Uri, target: File, outputSide: Int = 448) {
        val maxSide''')
edit(e, '            return target\n        } catch (error: Throwable)', '        } catch (error: Throwable)')

edit(e, '            initImageFile = settings.inputImageUri?.let { copyReferenceImage(it, videoId, maxOf(settings.width, settings.height)) }',
     '            if (job.karmaAnchors.isEmpty()) initImageFile = settings.inputImageUri?.let { copyReferenceImage(it, videoId, maxOf(settings.width, settings.height)) }')

edit(e, '    internal fun saveBoardPose(', """    internal fun keepLtxPreview(source: File, projectId: String, settings: VideoSettings): VideoItem {
        val target = File(videoDir, "ltx-$projectId.mp4")
        check(!target.exists() && source.renameTo(target)) { "Impossible de garder le MP4." }
        try {
            return createItem(
                file = target, settings = settings, backend = VideoBackend.CloudLtx,
                fallbackDuration = 73f / 24f, fallbackFps = 24
            ).also(::saveMetadata)
        } catch (error: Exception) {
            target.renameTo(source)
            throw error
        }
    }

    internal fun saveBoardPose(""")

edit(v.parent / "TaskUiState.kt", "LocalWan, LocalYue2 }", "LocalWan, LocalYue2, CloudLtx }")
