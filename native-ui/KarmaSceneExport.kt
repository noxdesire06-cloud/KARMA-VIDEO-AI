package com.tiggy.qwenimage.engine

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal suspend fun exportKarmaScenes(context: Context, clips: List<File>, destination: File) =
    withContext(Dispatchers.Main.immediate) {
        check(clips.size > 1 && clips.all { it.isFile && it.length() > 0 }) {
            "Un fichier vidéo du projet est introuvable."
        }
        val items = clips.map { clip ->
            EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(clip))).setRemoveAudio(true).build()
        }
        val composition = Composition.Builder(EditedMediaItemSequence(items)).build()
        suspendCancellableCoroutine { result ->
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (result.isActive) result.resume(Unit)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException
                    ) {
                        if (result.isActive) result.resumeWithException(exportException)
                    }
                }).build()
            check(!destination.exists() || destination.delete()) { "Le fichier temporaire est indisponible." }
            transformer.start(composition, destination.absolutePath)
            result.invokeOnCancellation {
                android.os.Handler(context.mainLooper).post { transformer.cancel() }
            }
        }
    }
