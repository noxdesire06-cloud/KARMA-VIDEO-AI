package com.tiggy.qwenimage.engine

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal data class WanBoard(
    val reference: Uri,
    val endReference: Uri?,
    val prompt: String,
    val poses: List<File>,
    val isLtx: Boolean = false
) {
    val directory: File get() = requireNotNull(poses.first().parentFile)

    val pendingLtxClip: File?
        get() = File(directory, "ltx-draft.mp4").takeIf { isLtx && it.isFile }

    fun save() {
        val record = JSONObject().apply {
            put("reference", reference.toString())
            put("endReference", endReference?.toString())
            put("prompt", prompt)
            put("poses", JSONArray(poses.map { it.name }))
            put("ltx", isLtx)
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
                            record.optBoolean("ltx")
                        )
                    }.getOrNull()
                }

        fun extract(
            preview: File, directory: File, frames: Int = PREVIEW_FRAMES, fps: Int = PREVIEW_FPS,
            checkActive: () -> Unit
        ): List<File> {
            check(directory.isDirectory || directory.mkdirs()) { "Impossible de créer la planche." }
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(preview.absolutePath)
                val poses = List(POSE_COUNT) { index ->
                    checkActive()
                    val frame = index * (frames - 1) / (POSE_COUNT - 1)
                    val bitmap = retriever.getFrameAtTime(
                        frame * 1_000_000L / fps, MediaMetadataRetriever.OPTION_CLOSEST
                    ) ?: error("Impossible de lire la pose ${index + 1}.")
                    try {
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
                val middle = poses.subList(1, poses.lastIndex)
                check(!middle[0].readBytes().contentEquals(middle[1].readBytes())) {
                    "Deux poses intermédiaires sont identiques. Précise le mouvement et réessaie."
                }
                return poses
            } finally {
                retriever.release()
            }
        }
    }
}
