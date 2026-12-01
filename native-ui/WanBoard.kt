package com.tiggy.qwenimage.engine

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.abs

internal data class WanBoard(
    val reference: Uri,
    val endReference: Uri?,
    val prompt: String,
    val poses: List<File>,
    val isLtx: Boolean = false,
    val parentProjectId: String? = null,
    val sceneNumber: Int = 1
) {
    val directory: File get() = requireNotNull(poses.first().parentFile)

    val projectId: String get() = parentProjectId ?: directory.name

    private val nextDraft: AtomicFile get() = AtomicFile(File(directory, "next-scene.txt"))

    fun loadNextDraft(): String = runCatching { nextDraft.readFully().decodeToString() }.getOrDefault("")

    fun saveNextDraft(prompt: String) {
        val file = nextDraft
        val output = file.startWrite()
        try {
            output.write(prompt.toByteArray())
            file.finishWrite(output)
        } catch (error: Exception) {
            file.failWrite(output)
            throw error
        }
    }

    val pendingLtxClip: File?
        get() = File(directory, "ltx-draft.mp4").takeIf { isLtx && it.isFile }

    fun save() {
        val record = JSONObject().apply {
            put("reference", reference.toString())
            put("endReference", endReference?.toString())
            put("prompt", prompt)
            put("poses", JSONArray(poses.map { it.name }))
            put("ltx", isLtx)
            put("project", parentProjectId)
            put("scene", sceneNumber)
        }
        val manifest = AtomicFile(File(directory, "board.json"))
        val output = manifest.startWrite()
        try {
            output.write(record.toString().toByteArray())
            manifest.finishWrite(output)
        } catch (error: Exception) {
            manifest.failWrite(output)
            throw error
        }
    }

    companion object {
        const val POSE_COUNT = 4
        const val PREVIEW_FRAMES = 17
        const val PREVIEW_FPS = 16
        const val FINAL_FPS = 24

        fun loadProjects(root: File): List<WanBoard> =
            root.listFiles { file -> file.isDirectory }.orEmpty()
                .sortedByDescending { File(it, "board.json").lastModified() }
                .mapNotNull { directory ->
                    runCatching {
                        val record = JSONObject(AtomicFile(File(directory, "board.json")).readFully().decodeToString())
                        val filenames = record.getJSONArray("poses")
                        check(filenames.length() == POSE_COUNT)
                        val poses = List(POSE_COUNT) { index ->
                            val name = filenames.getString(index)
                            check(name.startsWith("pose-") && name.endsWith(".png") && name == File(name).name)
                            File(directory, name).also { check(it.isFile) }
                        }
                        WanBoard(
                            Uri.parse(record.getString("reference")),
                            record.optString("endReference").takeIf { it.isNotBlank() }?.let(Uri::parse),
                            record.getString("prompt"),
                            poses,
                            record.optBoolean("ltx"),
                            record.optString("project").takeIf { it.isNotBlank() },
                            record.optInt("scene", 1)
                        )
                    }.getOrNull()
                }

        fun extract(
            preview: File, directory: File, frames: Int = PREVIEW_FRAMES, fps: Int = PREVIEW_FPS,
            requireVisibleMotion: Boolean = false, checkActive: () -> Unit
        ): List<File> {
            check(directory.isDirectory || directory.mkdirs()) { "Impossible de créer la planche." }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(preview.absolutePath)
                val edges = mutableListOf<IntArray>()
                val poses = List(POSE_COUNT) { index ->
                    checkActive()
                    val frame = index * (frames - 1) / (POSE_COUNT - 1)
                    val bitmap = retriever.getFrameAtTime(
                        frame * 1_000_000L / fps, MediaMetadataRetriever.OPTION_CLOSEST
                    ) ?: error("Impossible de lire la pose ${index + 1}.")
                    try {
                        if (requireVisibleMotion) edges += motionEdges(bitmap)
                        File(directory, "pose-$index.png").apply {
                            outputStream().use { output ->
                                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                                    "Impossible d’enregistrer la pose."
                                }
                            }
                        }
                    } finally {
                        bitmap.recycle()
                    }
                }
                if (requireVisibleMotion) {
                    check(edges.zipWithNext().count { (before, after) ->
                        before.indices.count { abs(before[it] - after[it]) >= 40 } >= before.size * 0.105
                    } >= 2) {
                        "LTX a produit trop peu de mouvement. Décris un geste plus visible, puis relance l’aperçu."
                    }
                } else {
                    val middle = poses.subList(1, poses.lastIndex)
                    check(!middle[0].readBytes().contentEquals(middle[1].readBytes())) {
                        "Deux poses intermédiaires sont identiques. Précise le mouvement et réessaie."
                    }
                }
                return poses
            } finally {
                retriever.release()
            }
        }

        private fun motionEdges(bitmap: Bitmap): IntArray {
            val width = 96
            val height = 144
            val reduced = Bitmap.createScaledBitmap(bitmap, width, height, true)
            val luminance = IntArray(width * height)
            try {
                reduced.getPixels(luminance, 0, width, 0, 0, width, height)
            } finally {
                if (reduced !== bitmap) reduced.recycle()
            }
            for (index in luminance.indices) {
                val rgb = luminance[index]
                val red = (rgb ushr 16) and 255
                val green = (rgb ushr 8) and 255
                val blue = rgb and 255
                luminance[index] = (54 * red + 183 * green + 19 * blue) ushr 8
            }
            // Compare edge changes in the interior to ignore small brightness and border shifts.
            val interiorWidth = 84
            return IntArray(interiorWidth * 128) { index ->
                val location = (8 + index / interiorWidth) * width + 6 + index % interiorWidth
                abs(luminance[location + 1] - luminance[location - 1]) +
                    abs(luminance[location + width] - luminance[location - width])
            }
        }
    }
}
