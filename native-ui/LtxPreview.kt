package com.tiggy.qwenimage.engine

import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.SystemClock
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/** Public Gradio Space. This integration uses only its included anonymous ZeroGPU quota. */
internal object LtxPreview {
    private const val HOST = "lightricks-ltx-2-3.hf.space"
    private const val BASE = "https://$HOST/gradio_api"
    private const val MAX_CLIP_BYTES = 64L * 1024 * 1024
    private val jobId = Regex("[a-f0-9]{32}")

    suspend fun render(photo: File, prompt: String, clip: File, status: (String) -> Unit): Int {
        val operation = currentCoroutineContext()
        status("Envoi de la photo")
        val boundary = UUID.randomUUID().toString()
        val header = ("--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"files\"; filename=\"photo.png\"\r\n" +
            "Content-Type: image/png\r\n\r\n").toByteArray()
        val footer = "\r\n--$boundary--\r\n".toByteArray()
        val path = response("upload", "multipart/form-data; boundary=$boundary") { connection ->
            connection.setFixedLengthStreamingMode(header.size + photo.length() + footer.size)
            connection.outputStream.use { stream ->
                stream.write(header)
                photo.inputStream().use { it.copyTo(stream) }
                stream.write(footer)
            }
            verifyStatus(connection)
            JSONArray(connection.inputStream.bufferedReader().use { it.readText() }).getString(0)
        }
        check(path.startsWith("/tmp/gradio/")) { "LTX a renvoyé un reçu de photo invalide." }
        operation.ensureActive()
        val image = JSONObject().put("path", path).put("meta", JSONObject().put("_type", "gradio.FileData"))
        val data = JSONArray().put(image).put(prompt).put(3).put(false).put(42).put(false).put(768).put(512)
        val payload = JSONObject().put("data", data).toString().toByteArray()
        val id = response("call/generate_video", "application/json") { connection ->
            connection.setFixedLengthStreamingMode(payload.size)
            connection.outputStream.use { it.write(payload) }
            verifyStatus(connection)
            JSONObject(connection.inputStream.bufferedReader().use { it.readText() }).getString("event_id")
        }
        check(jobId.matches(id)) { "LTX a renvoyé un reçu de génération invalide." }
        status("Dans la file LTX")
        val url = response("call/generate_video/$id") { connection ->
            val deadline = SystemClock.elapsedRealtime() + 180_000
            connection.inputStream.bufferedReader().use { reader ->
                var event = ""
                var output: String? = null
                while (output == null) {
                    operation.ensureActive()
                    if (SystemClock.elapsedRealtime() >= deadline) error("La file LTX a dépassé trois minutes.")
                    val line = reader.readLine() ?: error("La connexion à la file LTX a été interrompue.")
                    when {
                        line.startsWith("event:") -> event = line.substringAfter(':').trim()
                        line.startsWith("data:") && event == "error" ->
                            error("LTX n’a pas terminé le rendu. Le quota gratuit ou la file peuvent être saturés.")
                        line.startsWith("data:") && event == "complete" ->
                            output = JSONArray(line.substringAfter(':').trim()).getJSONObject(0).getString("url")
                    }
                }
                checkNotNull(output)
            }
        }
        operation.ensureActive()
        val video = URL(url)
        check(video.protocol == "https" && video.host == HOST && video.userInfo == null &&
            video.port == -1 && video.path.startsWith("/gradio_api/file=/tmp/gradio/") &&
            video.path.endsWith(".mp4")) { "LTX a renvoyé un lien vidéo invalide." }
        status("Téléchargement de l’aperçu")
        request(video) { connection ->
            verifyStatus(connection)
            connection.inputStream.use { input ->
                clip.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var size = 0L
                    while (true) {
                        operation.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        size += count
                        check(size <= MAX_CLIP_BYTES) { "La vidéo dépasse la taille maximale." }
                        output.write(buffer, 0, count)
                    }
                }
            }
        }
        return countFrames(clip) { operation.ensureActive() }
    }

    private fun <T> response(
        path: String, contentType: String? = null, read: (HttpURLConnection) -> T
    ): T = request(URL("$BASE/$path")) { connection ->
        if (contentType != null) {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", contentType)
            read(connection)
        } else {
            verifyStatus(connection)
            read(connection)
        }
    }

    private fun <T> request(url: URL, action: (HttpURLConnection) -> T): T {
        val connection = url.openConnection() as HttpURLConnection
        connection.instanceFollowRedirects = false
        connection.connectTimeout = 12_000
        connection.readTimeout = 35_000
        try {
            return action(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun verifyStatus(connection: HttpURLConnection) {
        val code = connection.responseCode
        if (code !in 200..299) {
            throw IOException(when (code) {
                429 -> "Le quota gratuit de LTX est épuisé. Réessaie plus tard."
                503 -> "La file gratuite de LTX est indisponible."
                else -> "LTX a répondu HTTP $code."
            })
        }
    }

    private fun countFrames(file: File, checkActive: () -> Unit): Int {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.absolutePath)
            val track = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME) == MediaFormat.MIMETYPE_VIDEO_AVC
            } ?: error("LTX a renvoyé une vidéo illisible.")
            val format = extractor.getTrackFormat(track)
            check(format.getInteger(MediaFormat.KEY_WIDTH) == 512 &&
                format.getInteger(MediaFormat.KEY_HEIGHT) == 768) { "Format vidéo LTX inattendu." }
            extractor.selectTrack(track)
            var count = 0
            while (extractor.sampleTrackIndex >= 0) {
                checkActive()
                count++
                extractor.advance()
            }
            check(count == 73) { "Le clip LTX de trois secondes est incomplet." }
            return count
        } finally {
            extractor.release()
        }
    }
}
