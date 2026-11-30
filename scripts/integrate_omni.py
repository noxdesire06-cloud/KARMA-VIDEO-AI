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
edit(g, "applicationId 'com.tiggy.omnipocket'", "applicationId 'ai.karma.video'")
edit(g, "versionCode 6", "versionCode (200000 + (System.getenv('GITHUB_RUN_NUMBER') ?: '0').toInteger() * 100 + (System.getenv('GITHUB_RUN_ATTEMPT') ?: '1').toInteger())")
edit(g, "versionName '0.2.4'", 'versionName "2.0.' + '${System.getenv(\'GITHUB_RUN_NUMBER\') ?: \'0\'}.${System.getenv(\'GITHUB_RUN_ATTEMPT\') ?: \'1\'}"')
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
for name, package in [("KarmaStudio", "ui"), ("KarmaVideoProfile", "data")]:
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
edit(e, '            val options = SdCliVideoOptions(', '''            val socModel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Build.SOC_MODEL.orEmpty() else ""
            val useOpenCl = if (weights.arch == VideoModelArch.WAN) {
                useWanOpenCl(settings.useOpenCl, socModel, Build.HARDWARE.orEmpty())
            } else {
                settings.useOpenCl
            }
            val options = SdCliVideoOptions(''')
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
    fun addsFirstFrameOnlyWhenProvided()''')

# Keep the reference and prompt available for retries and profile changes.
edit(vm, "                videoJobs = it.videoJobs + job,\n                videoSettings = it.videoSettings.copy(prompt = \"\", inputImageUri = null)",
     "                videoJobs = it.videoJobs + job")
edit(vm, "    fun setVideoPrompt(prompt: String)",
     """    fun applyKarmaVideoProfile(profile: com.tiggy.qwenimage.data.KarmaVideoProfile, warm: Boolean) =
        updateVideoSettings { profile.applyTo(it, warm) }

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
